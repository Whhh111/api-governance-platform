package com.gov.commerce.service;

import com.gov.commerce.mapper.OrderServiceMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 订单域（shop_center）：状态机唯一真相源。
 * order_status:  0待支付 10已支付 20待分配 30已分配 40拣货中 50已出库 60运输中 70已签收 80已完成 90已取消
 * pay_status:    0未支付 10支付中 20已支付 30已退款 40部分退款
 * ship_status:   0未发货 10部分发货 20已发货 30已签收
 * after_sale_status: 0无 10售后中 20售后完成
 * 所有转移：合法表校验 + CAS（UPDATE ... WHERE status=旧值）+ t_order_status_log 流水。
 */
@Service
public class OrderService {

    public static final Map<Integer, Set<Integer>> ORDER_TRANSITIONS = Map.of(
            0, Set.of(10, 90),
            10, Set.of(20, 90),
            20, Set.of(30, 90),
            30, Set.of(40),
            40, Set.of(50),
            50, Set.of(60),
            60, Set.of(70),
            70, Set.of(80)
    );

    public static String statusText(int st) {
        return switch (st) {
            case 0 -> "待支付"; case 10 -> "已支付"; case 20 -> "待分配"; case 30 -> "已分配";
            case 40 -> "拣货中"; case 50 -> "已出库"; case 60 -> "运输中"; case 70 -> "已签收";
            case 80 -> "已完成"; case 90 -> "已取消"; default -> "未知";
        };
    }

    private final OrderServiceMapper mapper;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final ObjectMapper om = new ObjectMapper();
    private final InventoryService inventory;
    @Value("${app.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes = 15;

    public OrderService(OrderServiceMapper mapper, TransactionTemplate tx, Ids ids, InventoryService inventory) {
        this.mapper = mapper;
        this.tx = tx;
        this.ids = ids;
        this.inventory = inventory;
    }

    /** 下单（链路一）：本地事务 = 订单落库 + 明细快照 + 同步预扣库存，任一失败整体回滚。 */
    public Map<String, Object> checkout(long userId, long addressId, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) throw new BizException("PARAM", "商品清单不能为空");
        String orderNo = ids.orderNo();
        return tx.execute(st -> {
            Map<String, Object> addr = mapper.selectAddr(addressId, userId);
            String receiverJson = json(addr);
            long total = 0;
            List<Map<String, Object>> enriched = new ArrayList<>();
            for (Map<String, Object> it : items) {
                long skuId = ((Number) it.get("skuId")).longValue();
                int qty = ((Number) it.get("quantity")).intValue();
                if (qty <= 0) throw new BizException("PARAM", "购买数量必须大于 0");
                Map<String, Object> sku = mapper.selectSku(skuId);
                if (sku.get("title") == null) throw new BizException("SKU_OFF_SHELF", "SKU " + skuId + " 已下架");
                long price = ((Number) sku.get("sale_price")).longValue();
                total += price * qty;
                Map<String, Object> snap = new HashMap<>(sku);
                snap.put("quantity", qty);
                enriched.add(snap);
            }
            mapper.insertOrder(ids.nextId(), orderNo, userId, total, receiverJson);
            for (Map<String, Object> snap : enriched) {
                long skuId = ((Number) snap.get("id")).longValue();
                long price = ((Number) snap.get("sale_price")).longValue();
                int qty = ((Number) snap.get("quantity")).intValue();
                Map<String, Object> snapOnly = new HashMap<>(snap);
                snapOnly.remove("quantity");
                mapper.insertOrderItem(ids.nextId(), orderId(orderNo), orderNo, 0, spuIdOf(skuId), skuId, json(snapOnly), price, qty, price * qty);
            }
            mapper.insertOrderOperateLog(ids.nextId(), orderNo, "CREATE_ORDER", 1, userId, "{\"channel\":\"web\"}");
            // 同步边界：下单只做订单落库 + 库存锁定（任一失败整体回滚）
            List<Map<String, Object>> lockItems = items.stream()
                    .map(i -> Map.<String, Object>of("skuId", ((Number) i.get("skuId")).longValue(),
                            "quantity", ((Number) i.get("quantity")).intValue()))
                    .toList();
            inventory.lock(orderNo, lockItems);
            Map<String, Object> result = new HashMap<>();
            result.put("orderNo", orderNo);
            result.put("totalAmount", total);
            result.put("orderStatus", 0);
            result.put("orderStatusText", "待支付");
            return result;
        });
    }

    private String json(Object o) {
        try {
            return om.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private Long orderId(String orderNo) {
        return mapper.selectOrderId(orderNo);
    }

    private Long spuIdOf(long skuId) {
        Long spu = mapper.selectSpu(skuId);
        return spu == null ? 0 : spu;
    }

    /** 状态机 CAS 转移 + 流水。返回 false 表示重复或非法转移（调用方按幂等处理）。 */
    public boolean transition(String orderNo, int from, int to, String operator, String remark) {
        Set<Integer> allowed = ORDER_TRANSITIONS.get(from);
        if (allowed == null || !allowed.contains(to)) return false;
        int n = mapper.updateOrderStatus(to, orderNo, from);
        if (n == 0) return false;
        mapper.insertOrderStatusLog(ids.nextId(), orderNo, from, to, operator, remark == null ? "" : remark);
        return true;
    }

    public void setPayStatus(String orderNo, int from, int to, String operator) {
        int n = mapper.updateOrderPayStatus(to, orderNo, from);
        if (n == 1) {
            mapper.insertOrderStatusLog2(ids.nextId(), orderNo, from, to, operator);
        }
    }

    public void setShipStatus(String orderNo, int from, int to, String operator) {
        int n = mapper.updateOrderShipStatus(to, Timestamp.valueOf(LocalDateTime.now()), orderNo, from);
        if (n == 1) {
            mapper.insertOrderStatusLog3(ids.nextId(), orderNo, from, to, operator);
        }
    }

    public Map<String, Object> get(String orderNo) {
        List<Map<String, Object>> rows = mapper.selectOrderGet(orderNo);
        if (rows.isEmpty()) throw new BizException("NOT_FOUND", "订单不存在：" + orderNo);
        Map<String, Object> o = rows.get(0);
        o.put("orderStatusText", statusText(((Number) o.get("order_status")).intValue()));
        return o;
    }

    /** 支付回调、取消和支付事件消费统一先锁订单行。 */
    Map<String, Object> lockForPayment(String orderNo) {
        List<Map<String, Object>> rows = mapper.selectOrderGet2(payTimeoutMinutes, orderNo);
        if (rows.isEmpty()) throw new BizException("NOT_FOUND", "订单不存在：" + orderNo);
        return rows.get(0);
    }

    boolean hasSuccessfulPayment(String orderNo) {
        return Boolean.TRUE.equals(mapper.hasPayment(orderNo));
    }

    boolean paymentExpired(Map<String, Object> order) {
        Object expired = order.get("payment_expired");
        return expired instanceof Boolean flag ? flag : ((Number) expired).intValue() != 0;
    }

    /** 待支付订单取消：状态转移、释放库存和关闭支付单在同一事务。 */
    public Map<String, Object> cancel(String orderNo, String reason, String operator) {
        return tx.execute(s -> {
            Map<String, Object> order = lockForPayment(orderNo);
            int st = ((Number) order.get("order_status")).intValue();
            int payStatus = ((Number) order.get("pay_status")).intValue();
            if (st != 0 || payStatus >= 20 || hasSuccessfulPayment(orderNo)) {
                throw new BizException("STATE", "仅待支付且尚未收款的订单可取消，请刷新后查看");
            }
            if (!transition(orderNo, 0, 90, operator, reason)) {
                throw new BizException("STATE", "取消失败：订单状态已变化（重复取消或竞争），请刷新后查看");
            }
            mapper.updateOrderCancelTime(Timestamp.valueOf(LocalDateTime.now()), orderNo);
            inventory.release(orderNo);
            mapper.updatePaymentStatus(orderNo);
            mapper.insertOrderOperateLog2(ids.nextId(), orderNo, "CANCEL", 1, 0, "{\"reason\":\"" + reason + "\"}");
            return Map.of("orderNo", orderNo, "orderStatus", 90, "orderStatusText", "已取消", "stockReleased", true);
        });
    }

    /** 确认收货：70 已签收 → 80 已完成。 */
    public Map<String, Object> confirmReceipt(String orderNo) {
        if (!transition(orderNo, 70, 80, "user", "确认收货")) {
            throw new BizException("STATE", "仅已签收（70）订单可确认收货");
        }
        mapper.updateOrderFinishTime(Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return Map.of("orderNo", orderNo, "orderStatus", 80, "orderStatusText", "已完成");
    }

    /** 标记售后中/完成 */
    public void setAfterSaleStatus(String orderNo, int to) {
        mapper.updateOrderAfterSaleStatus(to, orderNo);
    }

    public List<Map<String, Object>> list(Long userId, String orderNo, Integer orderStatus, Integer payStatus, Integer shipStatus,
                                          Integer afterSaleStatus, String abnormal, int page, int size) {
        int pageSize = Math.max(1, Math.min(size, 100));
        long offset = (long) (Math.max(page, 1) - 1) * pageSize;
        return mapper.listOrders(userId, orderNo, orderStatus, payStatus, shipStatus, afterSaleStatus, abnormal, pageSize, offset);
    }

    /** 订单详情（下钻式）：概览/支付/履约/物流/售后/日志 六个 Tab 的全部数据。 */
    public Map<String, Object> detail(String orderNo) {
        Map<String, Object> order = get(orderNo);
        Map<String, Object> result = new HashMap<>();
        result.put("order", order);
        result.put("items", mapper.selectOrderItemDetail(orderNo));
        result.put("payments", mapper.selectPaymentDetail(orderNo));
        result.put("callbackLogs", mapper.selectPaymentCallbackLogDetail(orderNo));
        result.put("refunds", mapper.selectRefundDetail(orderNo));
        result.put("fulfillments", mapper.selectOutboundOrderDetail(orderNo));
        List<Map<String, Object>> fulfils = (List<Map<String, Object>>) result.get("fulfillments");
        for (Map<String, Object> f : fulfils) {
            String fno = (String) f.get("fulfill_no");
            f.put("items", mapper.selectFulfillmentItemDetail(fno));
            f.put("outbounds", mapper.selectOutboundOrderDetail2(fno));
        }
        List<Map<String, Object>> waybills = mapper.selectWaybills(orderNo);
        for (Map<String, Object> wb : waybills) {
            String wno = (String) wb.get("waybill_no");
            wb.put("tracks", mapper.selectWaybillTrackDetail(wno));
            Map<String, Object> offset = null;
            try { offset = mapper.selectOffset(wno); }
            catch (Exception ignored) { }
            wb.put("trackOffset", offset); // 区分"承运商未回传"（显示最后同步时间）
        }
        result.put("waybills", waybills);
        List<Map<String, Object>> afterSales = mapper.selectAfterSales(orderNo);
        for (Map<String, Object> as : afterSales) {
            String ano = (String) as.get("after_sale_no");
            as.put("logs", mapper.selectAfterSaleLogDetail(ano));
            as.put("returnOrder", mapper.selectReturnOrderDetail(ano));
        }
        result.put("afterSales", afterSales);
        result.put("stateLogs", mapper.selectOrderStatusLogDetail(orderNo));
        result.put("operateLogs", mapper.selectOrderOperateLogDetail(orderNo));
        return result;
    }
}
