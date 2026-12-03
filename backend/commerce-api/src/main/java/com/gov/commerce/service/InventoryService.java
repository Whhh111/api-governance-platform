package com.gov.commerce.service;

import com.gov.cache.InventoryLocks;
import com.gov.commerce.mapper.InventoryMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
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

    private final InventoryMapper mapper;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final InventoryLocks inventoryLocks;

    public InventoryService(InventoryMapper mapper, TransactionTemplate tx, Ids ids, InventoryLocks inventoryLocks) {
        this.mapper = mapper;
        this.tx = tx;
        this.ids = ids;
        this.inventoryLocks = inventoryLocks;
    }

    /** 下单预扣（同步边界内完成）。CAS + version 乐观锁，重试 3 次，任一条失败整体回滚。 */
    public void lock(String orderNo, List<Map<String, Object>> items) {
        tx.executeWithoutResult(st -> {
            lockSkus(items, "skuId");
            for (Map<String, Object> it : items) {
                long skuId = ((Number) it.get("skuId")).longValue();
                int qty = ((Number) it.get("quantity")).intValue();
                if (qty <= 0) throw new BizException("PARAM", "购买数量必须大于 0");
                long whId = reserveAtWarehouse(skuId, qty);
                // 锁定记录（超时释放依据）
                mapper.insertInventoryLock(ids.nextId(), ids.lockNo(), orderNo, skuId, whId, qty, Timestamp.valueOf(LocalDateTime.now().plusMinutes(30)));
                // 流水（幂等唯一键兜底）
                insertFlow(orderNo, 1, skuId, whId, -qty);
            }
        });
    }

    /** 支付成功后确认扣减：CAS 抢占 lock（防与超时释放并发），total/locked 同减。整个循环同一事务，任一条失败全回滚。 */
    public void confirm(String orderNo) {
        tx.executeWithoutResult(st -> {
            List<Map<String, Object>> locks = mapper.selectPendingLocks(orderNo);
            lockSkus(locks, "sku_id");
            for (Map<String, Object> lk : locks) {
                long id = ((Number) lk.get("id")).longValue();
                long skuId = ((Number) lk.get("sku_id")).longValue();
                long whId = ((Number) lk.get("warehouse_id")).longValue();
                int qty = ((Number) lk.get("quantity")).intValue();
                int updated = mapper.confirmLock(id);
                if (updated == 0) continue; // 已被确认或释放
                int n = mapper.confirmInventory(qty, skuId, whId);
                if (n == 0) throw new BizException("INVENTORY_CONFLICT", "库存确认扣减冲突 SKU " + skuId);
                insertFlow(orderNo, 2, skuId, whId, -qty);
            }
            boolean released = Boolean.TRUE.equals(mapper.hasReleasedLock(orderNo));
            if (released) {
                throw new BizException("INVENTORY_CONFLICT", "已付款订单的库存预扣曾被释放，暂停履约：" + orderNo);
            }
        });
    }

    /** 取消/超时释放：CAS lock 0→20，locked-qty / available+qty。整个循环同一事务。 */
    public void release(String orderNo) {
        tx.executeWithoutResult(st -> {
            List<Map<String, Object>> locks = mapper.selectPendingLocks(orderNo);
            lockSkus(locks, "sku_id");
            for (Map<String, Object> lk : locks) {
                long id = ((Number) lk.get("id")).longValue();
                long skuId = ((Number) lk.get("sku_id")).longValue();
                long whId = ((Number) lk.get("warehouse_id")).longValue();
                int qty = ((Number) lk.get("quantity")).intValue();
                int updated = mapper.releaseLock(id);
                if (updated == 0) continue;
                int n = mapper.releaseInventory(qty, skuId, whId);
                if (n == 0) throw new BizException("INVENTORY_CONFLICT", "库存释放冲突 SKU " + skuId);
                insertFlow(orderNo, 3, skuId, whId, qty);
            }
        });
    }

    /** 退货质检合格回补（链路三）：total+qty / available+qty，flow biz_type=7 幂等。 */
    public void restock(String returnNo, long skuId, long warehouseId, int qty) {
        tx.executeWithoutResult(st -> {
            if (qty <= 0) throw new BizException("PARAM", "回补数量必须大于 0");
            inventoryLocks.acquire("commerce:sku", List.of(skuId));
            if (mapper.findRestockFlow(returnNo, skuId, warehouseId) != null) return;
            // 退货仓可能无库存记录：upsert
            int n = mapper.restockInventory(qty, skuId, warehouseId);
            if (n == 0) {
                mapper.insertInventory(ids.nextId(), skuId, warehouseId, qty);
            }
            insertFlow(returnNo, 7, skuId, warehouseId, qty);
        });
    }

    private long reserveAtWarehouse(long skuId, int qty) {
        for (int i = 0; i < 3; i++) {
            Map<String, Object> inv = pickInventory(skuId);
            if (inv == null) throw new BizException("OUT_OF_STOCK", "SKU " + skuId + " 暂无库存记录");
            int available = ((Number) inv.get("available_qty")).intValue();
            if (available < qty) {
                throw new BizException("OUT_OF_STOCK", "SKU " + skuId + " 可售库存不足，当前可售 " + available + " 件");
            }
            long ver = ((Number) inv.get("version")).longValue();
            long whId = ((Number) inv.get("warehouse_id")).longValue();
            int n = mapper.reserveInventory(qty, skuId, whId, ver);
            if (n == 1) return whId;
        }
        throw new BizException("INVENTORY_CONFLICT", "SKU " + skuId + " 库存锁定失败，请重试");
    }

    private void lockSkus(List<Map<String, Object>> rows, String field) {
        inventoryLocks.acquire("commerce:sku", rows.stream().map(row -> ((Number) row.get(field)).longValue()).toList());
    }

    /** 取可售最多的仓（演示：每 SKU 一仓；生产环境为分仓路由服务） */
    private Map<String, Object> pickInventory(long skuId) {
        List<Map<String, Object>> rows = mapper.selectPreferredWarehouse(skuId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** append-only 流水，唯一键 (biz_no, biz_type, sku_id, warehouse_id) 幂等，重复直接忽略。 */
    private void insertFlow(String bizNo, int bizType, long skuId, long whId, int changeQty) {
        try {
            // 修改后的当前值即 after，before = after - changeQty
            Map<String, Object> cur = mapper.selectQuantities(skuId, whId);
            int after = switch (bizType) {
                case 1 -> ((Number) cur.get("locked_qty")).intValue();       // 锁定后 locked
                case 2 -> ((Number) cur.get("total_qty")).intValue();        // 确认后 total
                case 3 -> ((Number) cur.get("available_qty")).intValue();    // 释放后 available
                default -> ((Number) cur.get("total_qty")).intValue();       // 回补后 total
            };
            mapper.insertInventoryFlow(ids.nextId(), ids.flowNo(), skuId, whId, bizType, bizNo, changeQty, after - changeQty, after);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 重复订单行仍按各自的预扣记录处理；质检回补冲突则回滚整笔库存变更。
            if (bizType == 7) throw e;
        }
    }

    public List<Map<String, Object>> listInventory() {
        return mapper.listInventory();
    }

    public List<Map<String, Object>> listFlows(Long skuId, int limit) {
        return mapper.listFlows(skuId, Math.max(1, Math.min(limit, 200)));
    }
}
