package com.gov.test.order;

import com.gov.cache.InventoryLocks;
import com.gov.test.mapper.ecommerce.StockServiceMapper;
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

    private final StockServiceMapper mapper;
    private final InventoryLocks locks;

    public StockService(StockServiceMapper mapper, InventoryLocks locks) {
        this.mapper = mapper;
        this.locks = locks;
    }

    public void lockCheckout(long userId) {
        locks.acquire("shop:checkout", List.of(userId));
    }

    /** 下单预扣：锁定库存。任一商品可售不足抛 IllegalStateException（事务回滚） */
    public void reserve(String orderNo, List<Map<String, Object>> items) {
        lockProducts(items);
        for (Map<String, Object> it : items) {
            Long productId = ((Number) it.get("product_id")).longValue();
            int qty = ((Number) it.get("quantity")).intValue();
            if (qty <= 0) throw new IllegalStateException("商品数量必须大于 0");
            // 幂等：流水已存在视为已预扣，直接跳过
            int inserted = mapper.insertStockFlow(orderNo, productId, qty, "checkout");
            if (inserted == 0) continue;
            // 闸门一：可售库存不足则失败，事务整体回滚
            int n = mapper.updateProductLockedStock(qty, productId);
            if (n == 0) {
                throw new IllegalStateException("商品「" + it.get("name") + "」可售库存不足");
            }
        }
    }

    /** 支付成功确认扣减：正式扣库存。幂等（CONFIRM 流水唯一） */
    public void confirm(String orderNo) {
        List<Map<String, Object>> nets = netQuantities(orderNo);
        lockProducts(nets);
        for (Map<String, Object> r : nets) {
            long productId = ((Number) r.get("product_id")).longValue();
            int net = ((Number) r.get("net")).intValue();
            if (net <= 0) continue;
            int inserted = mapper.insertStockFlow2(orderNo, productId, net, "pay");
            if (inserted == 0) continue; // 已确认过，回调重试直接返回
            if (mapper.updateProductStock(net, productId) != 1) {
                throw new IllegalStateException("锁定库存不足，无法确认扣减");
            }
        }
    }

    /** 取消/超时释放：归还锁定库存。幂等（RELEASE 流水唯一） */
    public void release(String orderNo) {
        List<Map<String, Object>> nets = netQuantities(orderNo);
        lockProducts(nets);
        for (Map<String, Object> r : nets) {
            long productId = ((Number) r.get("product_id")).longValue();
            int net = ((Number) r.get("net")).intValue();
            if (net <= 0) continue;
            int inserted = mapper.insertStockFlow3(orderNo, productId, net, "cancel");
            if (inserted == 0) continue;
            if (mapper.updateProductLockedStock2(net, productId) != 1) {
                throw new IllegalStateException("锁定库存不足，无法释放");
            }
        }
    }

    /** 调用方持有订单行锁，库存回补与已支付订单状态变更在同一事务。 */
    public void refund(List<Map<String, Object>> items) {
        lockProducts(items);
        for (Map<String, Object> item : items) {
            long productId = ((Number) item.get("product_id")).longValue();
            int quantity = ((Number) item.get("quantity")).intValue();
            if (quantity <= 0 || mapper.refundStock(quantity, productId) != 1) {
                throw new IllegalStateException("商品库存回补失败");
            }
        }
    }

    public void lockProducts(List<Map<String, Object>> rows) {
        locks.acquire("shop:product", rows.stream().map(row -> ((Number) row.get("product_id")).longValue()).toList());
    }

    /** 净预扣量 = RESERVE - CONFIRM - RELEASE */
    private List<Map<String, Object>> netQuantities(String orderNo) {
        return mapper.selectStockFlowNetQuantities(orderNo);
    }
}
