package com.gov.commerce.service;

import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 库存中心（inventory_center）：两道闸门 + append-only 流水。
 * 口径：available_qty = total_qty - locked_qty - safety_qty
 *   锁定     locked+qty / available-qty          biz_type=1
 *   确认扣减 total-qty  / locked-qty            biz_type=2
 *   释放     locked-qty / available+qty          biz_type=3
 *   质检回补 total+qty  / available+qty         biz_type=7
 * 幂等：t_inventory_flow 唯一键 (biz_no, biz_type, sku_id, warehouse_id)，唯一索引兜底，不靠先查再插。
 */
@Service
public class InventoryService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Ids ids;

    public InventoryService(JdbcTemplate jdbc, TransactionTemplate tx, Ids ids) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ids = ids;
    }

    /** 下单预扣（同步边界内完成）。CAS + version 乐观锁，重试 3 次，任一条失败整体回滚。 */
    public void lock(String orderNo, List<Map<String, Object>> items) {
        for (Map<String, Object> it : items) {
            long skuId = ((Number) it.get("skuId")).longValue();
            int qty = ((Number) it.get("quantity")).intValue();
            Map<String, Object> inv = pickInventory(skuId);
            if (inv == null) throw new BizException("OUT_OF_STOCK", "SKU " + skuId + " 暂无库存记录");
            int available = ((Number) inv.get("available_qty")).intValue();
            if (available < qty) {
                throw new BizException("OUT_OF_STOCK", "SKU " + skuId + " 可售库存不足，当前可售 " + available + " 件，请调整数量");
            }
        }
        tx.executeWithoutResult(st -> {
            for (Map<String, Object> it : items) {
                long skuId = ((Number) it.get("skuId")).longValue();
                int qty = ((Number) it.get("quantity")).intValue();
                if (!casLock(skuId, qty, 3)) {
                    throw new BizException("OUT_OF_STOCK", "SKU " + skuId + " 库存锁定失败（并发冲突），请重试");
                }
                Map<String, Object> inv = pickInventory(skuId);
                long whId = ((Number) inv.get("warehouse_id")).longValue();
                // 锁定记录（超时释放依据）
                jdbc.update("INSERT INTO inventory_center.t_inventory_lock (id, lock_no, order_no, sku_id, warehouse_id, quantity, status, expire_time) VALUES (?,?,?,?,?,?,0,?)",
                        ids.nextId(), ids.lockNo(), orderNo, skuId, whId, qty,
                        Timestamp.valueOf(LocalDateTime.now().plusMinutes(30)));
                // 流水（幂等唯一键兜底）
                insertFlow(orderNo, 1, skuId, whId, -qty);
            }
        });
    }

    /** 支付成功后确认扣减：CAS 抢占 lock（防与超时释放并发），total/locked 同减。整个循环同一事务，任一条失败全回滚。 */
    public void confirm(String orderNo) {
        tx.executeWithoutResult(st -> {
            List<Map<String, Object>> locks = jdbc.queryForList(
                    "SELECT id, sku_id, warehouse_id, quantity, status FROM inventory_center.t_inventory_lock WHERE order_no=? AND status=0", orderNo);
            for (Map<String, Object> lk : locks) {
                long id = ((Number) lk.get("id")).longValue();
                long skuId = ((Number) lk.get("sku_id")).longValue();
                long whId = ((Number) lk.get("warehouse_id")).longValue();
                int qty = ((Number) lk.get("quantity")).intValue();
                int updated = jdbc.update(
                        "UPDATE inventory_center.t_inventory_lock SET status=10 WHERE id=? AND status=0", id);
                if (updated == 0) continue; // 已被确认或释放
                int n = jdbc.update(
                        "UPDATE inventory_center.t_inventory SET total_qty=total_qty-?, locked_qty=locked_qty-?, version=version+1 " +
                        "WHERE sku_id=? AND warehouse_id=? AND locked_qty>=?", qty, qty, skuId, whId, qty);
                if (n == 0) throw new BizException("INVENTORY_CONFLICT", "库存确认扣减冲突 SKU " + skuId);
                insertFlow(orderNo, 2, skuId, whId, -qty);
            }
            // 释放先成功、支付后到 → 差异单（链路二补偿路径）
            List<Map<String, Object>> released = jdbc.queryForList(
                    "SELECT DISTINCT sku_id FROM inventory_center.t_inventory_lock WHERE order_no=? AND status=20", orderNo);
            if (!released.isEmpty() && locks.isEmpty()) {
                ReconcileService.recordDiffStatic(jdbc, "INVENTORY", orderNo, "LOCK_RELEASED_BUT_PAID",
                        "库存锁定已释放", "支付成功待退款/人工核实");
            }
        });
    }

    /** 取消/超时释放：CAS lock 0→20，locked-qty / available+qty。整个循环同一事务。 */
    public void release(String orderNo) {
        tx.executeWithoutResult(st -> {
            List<Map<String, Object>> locks = jdbc.queryForList(
                    "SELECT id, sku_id, warehouse_id, quantity FROM inventory_center.t_inventory_lock WHERE order_no=? AND status=0", orderNo);
            for (Map<String, Object> lk : locks) {
                long id = ((Number) lk.get("id")).longValue();
                long skuId = ((Number) lk.get("sku_id")).longValue();
                long whId = ((Number) lk.get("warehouse_id")).longValue();
                int qty = ((Number) lk.get("quantity")).intValue();
                int updated = jdbc.update("UPDATE inventory_center.t_inventory_lock SET status=20 WHERE id=? AND status=0", id);
                if (updated == 0) continue;
                int n = jdbc.update("UPDATE inventory_center.t_inventory SET locked_qty=locked_qty-?, available_qty=available_qty+?, version=version+1 " +
                        "WHERE sku_id=? AND warehouse_id=? AND locked_qty>=?", qty, qty, skuId, whId, qty);
                if (n == 0) throw new BizException("INVENTORY_CONFLICT", "库存释放冲突 SKU " + skuId);
                insertFlow(orderNo, 3, skuId, whId, qty);
            }
        });
    }

    /** 退货质检合格回补（链路三）：total+qty / available+qty，flow biz_type=7 幂等。 */
    public void restock(String returnNo, long skuId, long warehouseId, int qty) {
        tx.executeWithoutResult(st -> {
            // 退货仓可能无库存记录：upsert
            int n = jdbc.update(
                    "UPDATE inventory_center.t_inventory SET total_qty=total_qty+?, available_qty=available_qty+?, version=version+1 " +
                    "WHERE sku_id=? AND warehouse_id=?", qty, qty, skuId, warehouseId);
            if (n == 0) {
                jdbc.update("INSERT INTO inventory_center.t_inventory (id, sku_id, warehouse_id, total_qty, locked_qty, safety_qty, available_qty, version) " +
                        "VALUES (?,?,?,?,0,0,?,0)", ids.nextId(), skuId, warehouseId, qty, qty);
            }
            insertFlow(returnNo, 7, skuId, warehouseId, qty);
        });
    }

    private boolean casLock(long skuId, int qty, int retries) {
        for (int i = 0; i < retries; i++) {
            Map<String, Object> inv = pickInventory(skuId);
            if (inv == null) return false;
            long ver = ((Number) inv.get("version")).longValue();
            long whId = ((Number) inv.get("warehouse_id")).longValue();
            int n = jdbc.update(
                    "UPDATE inventory_center.t_inventory SET locked_qty=locked_qty+?, available_qty=available_qty-?, version=version+1 " +
                    "WHERE sku_id=? AND warehouse_id=? AND available_qty>=? AND version=?", qty, qty, skuId, whId, qty, ver);
            if (n == 1) return true;
        }
        return false;
    }

    /** 取可售最多的仓（演示：每 SKU 一仓；生产环境为分仓路由服务） */
    private Map<String, Object> pickInventory(long skuId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT warehouse_id, available_qty, version FROM inventory_center.t_inventory WHERE sku_id=? ORDER BY available_qty DESC LIMIT 1", skuId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** append-only 流水，唯一键 (biz_no, biz_type, sku_id, warehouse_id) 幂等，重复直接忽略。 */
    private void insertFlow(String bizNo, int bizType, long skuId, long whId, int changeQty) {
        try {
            // 修改后的当前值即 after，before = after - changeQty
            Map<String, Object> cur = jdbc.queryForMap(
                    "SELECT total_qty, locked_qty, available_qty FROM inventory_center.t_inventory WHERE sku_id=? AND warehouse_id=?", skuId, whId);
            int after = switch (bizType) {
                case 1 -> ((Number) cur.get("locked_qty")).intValue();       // 锁定后 locked
                case 2 -> ((Number) cur.get("total_qty")).intValue();        // 确认后 total
                case 3 -> ((Number) cur.get("available_qty")).intValue();    // 释放后 available
                default -> ((Number) cur.get("total_qty")).intValue();       // 回补后 total
            };
            jdbc.update("INSERT INTO inventory_center.t_inventory_flow (id, flow_no, sku_id, warehouse_id, biz_type, biz_no, change_qty, before_qty, after_qty) " +
                            "VALUES (?,?,?,?,?,?,?,?,?)", ids.nextId(), ids.flowNo(), skuId, whId, bizType, bizNo, changeQty,
                    after - changeQty, after);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 幂等：重复请求不再变更库存
        }
    }

    public List<Map<String, Object>> listInventory() {
        return jdbc.queryForList(
                "SELECT i.sku_id, s.sku_code, sp.title, i.warehouse_id, w.name AS warehouse_name, " +
                "i.total_qty, i.locked_qty, i.safety_qty, i.available_qty, i.version, i.update_time " +
                "FROM inventory_center.t_inventory i " +
                "LEFT JOIN shop_center.t_sku s ON s.id=i.sku_id " +
                "LEFT JOIN shop_center.t_spu sp ON sp.id=s.spu_id " +
                "LEFT JOIN logistics_center.t_warehouse w ON w.id=i.warehouse_id " +
                "ORDER BY i.sku_id, i.warehouse_id");
    }

    public List<Map<String, Object>> listFlows(Long skuId, int limit) {
        String sql = "SELECT f.*, s.sku_code FROM inventory_center.t_inventory_flow f LEFT JOIN shop_center.t_sku s ON s.id=f.sku_id " +
                (skuId != null ? "WHERE f.sku_id=" + skuId + " " : "") +
                "ORDER BY f.id DESC LIMIT " + Math.max(1, Math.min(limit, 200));
        return jdbc.queryForList(sql);
    }
}
