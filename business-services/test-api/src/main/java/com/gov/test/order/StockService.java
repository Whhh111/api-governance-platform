package com.gov.test.order;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 库存中心：预扣(RESERVE) -> 确认(CONFIRM) -> 释放(RELEASE) 两道闸门。
 * <p>
 * 可售库存 = stock - locked_stock。
 * 所有操作以「业务单号 + 操作类型 + 商品」做联合唯一约束（ec_stock_flow），
 * 重复请求（如支付回调重试）直接幂等返回，不重复变更。
 */
@Service
public class StockService {

    private final JdbcTemplate jdbc;

    public StockService(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 下单预扣：锁定库存。任一商品可售不足抛 IllegalStateException（事务回滚） */
    public void reserve(String orderNo, List<Map<String, Object>> items) {
        for (Map<String, Object> it : items) {
            Long productId = ((Number) it.get("product_id")).longValue();
            int qty = ((Number) it.get("quantity")).intValue();
            // 幂等：流水已存在视为已预扣，直接跳过
            int inserted = jdbc.update(
                    "INSERT IGNORE INTO ec_stock_flow(biz_no,op_type,product_id,quantity,operator) VALUES(?,'RESERVE',?,?,?)",
                    orderNo, productId, qty, "checkout");
            if (inserted == 0) continue;
            // 闸门一：可售库存不足则失败，事务整体回滚
            int n = jdbc.update(
                    "UPDATE ec_product SET locked_stock=locked_stock+? WHERE id=? AND stock-locked_stock>=?",
                    qty, productId, qty);
            if (n == 0) {
                throw new IllegalStateException("商品「" + it.get("name") + "」可售库存不足");
            }
        }
    }

    /** 支付成功确认扣减：正式扣库存。幂等（CONFIRM 流水唯一） */
    public void confirm(String orderNo) {
        List<Map<String, Object>> nets = netQuantities(orderNo);
        for (Map<String, Object> r : nets) {
            long productId = ((Number) r.get("product_id")).longValue();
            int net = ((Number) r.get("net")).intValue();
            if (net <= 0) continue;
            int inserted = jdbc.update(
                    "INSERT IGNORE INTO ec_stock_flow(biz_no,op_type,product_id,quantity,operator) VALUES(?,'CONFIRM',?,?,?)",
                    orderNo, productId, net, "pay");
            if (inserted == 0) continue; // 已确认过，回调重试直接返回
            jdbc.update("UPDATE ec_product SET stock=stock-?, locked_stock=locked_stock-?, sales=sales+? WHERE id=?",
                    net, net, net, productId);
        }
    }

    /** 取消/超时释放：归还锁定库存。幂等（RELEASE 流水唯一） */
    public void release(String orderNo) {
        List<Map<String, Object>> nets = netQuantities(orderNo);
        for (Map<String, Object> r : nets) {
            long productId = ((Number) r.get("product_id")).longValue();
            int net = ((Number) r.get("net")).intValue();
            if (net <= 0) continue;
            int inserted = jdbc.update(
                    "INSERT IGNORE INTO ec_stock_flow(biz_no,op_type,product_id,quantity,operator) VALUES(?,'RELEASE',?,?,?)",
                    orderNo, productId, net, "cancel");
            if (inserted == 0) continue;
            jdbc.update("UPDATE ec_product SET locked_stock=locked_stock-? WHERE id=?", net, productId);
        }
    }

    /** 净预扣量 = RESERVE - CONFIRM - RELEASE */
    private List<Map<String, Object>> netQuantities(String orderNo) {
        return jdbc.queryForList(
                "SELECT product_id, SUM(CASE op_type WHEN 'RESERVE' THEN quantity " +
                "WHEN 'CONFIRM' THEN -quantity WHEN 'RELEASE' THEN -quantity ELSE 0 END) AS net " +
                "FROM ec_stock_flow WHERE biz_no=? GROUP BY product_id HAVING net>0", orderNo);
    }
}
