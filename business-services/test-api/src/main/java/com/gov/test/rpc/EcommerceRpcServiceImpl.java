package com.gov.test.rpc;

import com.gov.biz.api.EcommerceRpcService;
import com.gov.biz.api.dto.EcOrderDTO;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 电商域 RPC 提供方，供物流服务 / 商户服务通过 Dubbo 调用。
 * 数据来源：ecommerce_demo 库。
 */
@DubboService(version = EcommerceRpcService.VERSION)
public class EcommerceRpcServiceImpl implements EcommerceRpcService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String BASE_COLUMNS =
            "SELECT o.id,o.order_no,o.user_id,u.nickname AS buyer_name,o.total_amount,o.pay_amount,o.status," +
            "o.receiver,o.address,o.pay_method,o.shipment_no,o.tracking_no,o.created_at,o.shipped_at,o.confirmed_at " +
            "FROM ec_order o LEFT JOIN ec_user u ON o.user_id=u.id ";

    private final JdbcTemplate jdbc;

    public EcommerceRpcServiceImpl(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public EcOrderDTO findOrder(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(BASE_COLUMNS + "WHERE o.order_no=?", orderNo);
        return rows.isEmpty() ? null : toDTO(rows.get(0));
    }

    @Override
    public List<EcOrderDTO> listOrders(String status) {
        StringBuilder sql = new StringBuilder(BASE_COLUMNS).append("WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append("AND o.status=? ");
            args.add(status);
        }
        sql.append("ORDER BY o.created_at DESC LIMIT 200");
        return jdbc.queryForList(sql.toString(), args.toArray()).stream().map(this::toDTO).toList();
    }

    @Override
    public boolean updateOrderLogistics(String orderNo, String shipmentNo, String trackingNo) {
        // 幂等：同单同运单号重复回调直接成功
        List<Map<String, Object>> cur = jdbc.queryForList("SELECT status, tracking_no FROM ec_order WHERE order_no=?", orderNo);
        if (cur.isEmpty()) return false;
        String st = String.valueOf(cur.get(0).get("status"));
        String curTracking = String.valueOf(cur.get(0).get("tracking_no"));
        if ("shipped".equals(st) && trackingNo != null && trackingNo.equals(curTracking)) return true;
        // 状态机守卫：只允许 paid -> shipped，延迟回调不能把已完成的订单拉回
        int n = jdbc.update(
                "UPDATE ec_order SET shipment_no=?, tracking_no=?, status='shipped', shipped_at=? WHERE order_no=? AND status='paid'",
                shipmentNo, trackingNo, Timestamp.valueOf(LocalDateTime.now()), orderNo);
        if (n == 0) return false;
        logTransition(orderNo, "paid", "shipped", "logistics-rpc", "运单回写 " + trackingNo);
        return true;
    }

    @Override
    public boolean confirmOrder(String orderNo) {
        // 幂等：已completed直接成功；状态机守卫：只允许 shipped -> completed
        List<Map<String, Object>> cur = jdbc.queryForList("SELECT status FROM ec_order WHERE order_no=?", orderNo);
        if (cur.isEmpty()) return false;
        if ("completed".equals(String.valueOf(cur.get(0).get("status")))) return true;
        int n = jdbc.update(
                "UPDATE ec_order SET status='completed', confirmed_at=? WHERE order_no=? AND status='shipped'",
                Timestamp.valueOf(LocalDateTime.now()), orderNo);
        if (n == 0) return false;
        logTransition(orderNo, "shipped", "completed", "logistics-rpc", "用户确认收货");
        return true;
    }

    private void logTransition(String orderNo, String from, String to, String operator, String remark) {
        jdbc.update("INSERT INTO ec_order_state_log(order_no,from_status,to_status,operator,remark) VALUES(?,?,?,?,?)",
                orderNo, from, to, operator, remark);
    }

    private EcOrderDTO toDTO(Map<String, Object> r) {
        EcOrderDTO d = new EcOrderDTO();
        d.setId(longOf(r.get("id")));
        d.setOrderNo(str(r.get("order_no")));
        d.setUserId(longOf(r.get("user_id")));
        d.setBuyerName(str(r.get("buyer_name")));
        d.setTotalAmount(decOf(r.get("total_amount")));
        d.setPayAmount(decOf(r.get("pay_amount")));
        d.setStatus(str(r.get("status")));
        d.setReceiver(str(r.get("receiver")));
        d.setAddress(str(r.get("address")));
        d.setPayMethod(str(r.get("pay_method")));
        d.setShipmentNo(str(r.get("shipment_no")));
        d.setTrackingNo(str(r.get("tracking_no")));
        d.setCreatedAt(timeOf(r.get("created_at")));
        d.setShippedAt(timeOf(r.get("shipped_at")));
        d.setConfirmedAt(timeOf(r.get("confirmed_at")));
        return d;
    }

    private static String str(Object o) { return o == null ? null : String.valueOf(o); }

    private static Long longOf(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private static BigDecimal decOf(Object o) {
        if (o == null) return null;
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try { return new BigDecimal(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private static String timeOf(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(TS);
        if (o instanceof LocalDateTime l) return l.format(TS);
        String s = String.valueOf(o);
        return s.length() > 19 ? s.substring(0, 19) : s;
    }
}
