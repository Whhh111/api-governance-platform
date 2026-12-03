package com.gov.reconcile.service;

import com.gov.biz.api.EcommerceRpcService;
import com.gov.biz.api.LogisticsRpcService;
import com.gov.biz.api.dto.EcOrderDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import org.apache.dubbo.config.annotation.DubboReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对账中心：数量对账 / 明细对账 / 状态对账，差异进入异常队列。
 * <p>
 * 通过 Dubbo 分别拉取电商域与物流域数据，比对后把差异写入 reconcile_demo.rc_diff
 * （同单同类型已有 open 差异不重复入队），执行记录写 rc_run_log。
 */
@Service
public class ReconcileService {

    private static final Logger log = LoggerFactory.getLogger(ReconcileService.class);

    @DubboReference(version = EcommerceRpcService.VERSION, check = false)
    private EcommerceRpcService ecommerceRpcService;

    @DubboReference(version = LogisticsRpcService.VERSION, check = false)
    private LogisticsRpcService logisticsRpcService;

    private final JdbcTemplate jdbc;

    public ReconcileService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 执行一轮全量对账，返回执行摘要 */
    public Map<String, Object> runOnce(String runType) {
        Timestamp start = Timestamp.valueOf(LocalDateTime.now());
        int diffCount = 0;

        List<EcOrderDTO> orders = ecommerceRpcService.listOrders(null);
        List<ShipmentDTO> shipments = logisticsRpcService.listShipments(null, null);

        // ===== 状态对账：电商订单 vs 物流运单 =====
        Map<String, ShipmentDTO> byOrder = new LinkedHashMap<>();
        for (ShipmentDTO s : shipments) {
            if (s.getOrderNo() != null) byOrder.put(s.getOrderNo(), s);
        }
        for (EcOrderDTO o : orders) {
            String st = o.getStatus();
            ShipmentDTO s = byOrder.get(o.getOrderNo());
            if (("shipped".equals(st) || "completed".equals(st))) {
                if (s == null) {
                    diffCount += addDiff("status", o.getOrderNo(), "ecommerce_demo", "logistics_demo",
                            "订单" + st, "无运单", "error", "订单已" + ("shipped".equals(st) ? "发货" : "完成") + "但物流域无运单");
                } else if (o.getTrackingNo() != null && !o.getTrackingNo().isBlank()
                        && !o.getTrackingNo().equals(s.getTrackingNo())) {
                    diffCount += addDiff("status", o.getOrderNo(), "ecommerce_demo", "logistics_demo",
                            "tracking=" + o.getTrackingNo(), "tracking=" + s.getTrackingNo(), "error", "两侧物流单号不一致");
                }
            }
            if ("paid".equals(st) && s != null) {
                diffCount += addDiff("status", o.getOrderNo(), "ecommerce_demo", "logistics_demo",
                        "订单paid", "运单" + s.getStatus(), "warn", "订单未发货但已有运单");
            }
        }
        // 已签收运单但订单未完成
        for (ShipmentDTO s : shipments) {
            if ("signed".equals(s.getStatus())) {
                EcOrderDTO o = findOrder(orders, s.getOrderNo());
                if (o != null && !"completed".equals(o.getStatus())) {
                    diffCount += addDiff("status", s.getOrderNo(), "logistics_demo", "ecommerce_demo",
                            "运单signed", "订单" + o.getStatus(), "warn", "已签收但订单未完成");
                }
            }
        }

        // ===== 数量对账：订单/运单/库存流水总量 =====
        long shippedOrders = orders.stream().filter(o -> "shipped".equals(o.getStatus()) || "completed".equals(o.getStatus())).count();
        if (shippedOrders != byOrder.size()) {
            addDiff("count", "order_vs_shipment", "ecommerce_demo", "logistics_demo",
                    "已发货订单 " + shippedOrders, "运单 " + byOrder.size(), "warn", "已发货订单数与运单总数不一致");
        }
        Long reserveCnt = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT biz_no) FROM ecommerce_demo.ec_stock_flow WHERE op_type='RESERVE'", Long.class);
        Long confirmCnt = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT biz_no) FROM ecommerce_demo.ec_stock_flow WHERE op_type='CONFIRM'", Long.class);
        Long paidOrders = orders.stream().filter(o -> "paid".equals(o.getStatus()) || "shipped".equals(o.getStatus()) || "completed".equals(o.getStatus())).count();
        if (reserveCnt == null) reserveCnt = 0L;
        if (confirmCnt == null) confirmCnt = 0L;
        // 预扣订单数应 >= 已支付订单数（预扣后支付或取消/超时）
        if (reserveCnt < paidOrders) {
            addDiff("count", "stock_flow_vs_order", "ecommerce_demo.stock_flow", "ecommerce_demo.order",
                    "预扣单数 " + reserveCnt, "已支付单数 " + paidOrders, "error", "预扣流水少于已支付订单，疑似漏流水");
        }

        // ===== 明细对账：订单金额 vs 支付流水金额（读电商库只读副本语义，直接查库）=====
        List<Map<String, Object>> amountDiffs = jdbc.queryForList(
                "SELECT o.order_no, o.pay_amount, p.total_paid FROM ecommerce_demo.ec_order o " +
                "LEFT JOIN (SELECT order_no, SUM(amount) AS total_paid FROM ecommerce_demo.ec_payment WHERE status='success' GROUP BY order_no) p " +
                "ON p.order_no=o.order_no " +
                "WHERE o.status IN ('paid','shipped','completed') AND (p.total_paid IS NULL OR p.total_paid<>o.pay_amount) LIMIT 20");
        for (Map<String, Object> d : amountDiffs) {
            diffCount += addDiff("detail", String.valueOf(d.get("order_no")), "ecommerce_demo.order", "ecommerce_demo.payment",
                    "应收 " + d.get("pay_amount"), "实收 " + d.get("total_paid"), "error", "订单金额与支付流水不平");
        }

        Timestamp end = Timestamp.valueOf(LocalDateTime.now());
        String summary = "订单" + orders.size() + " 运单" + shipments.size() + " 差异" + diffCount;
        jdbc.update("INSERT INTO rc_run_log(run_type,started_at,finished_at,checked_orders,checked_shipments,diff_count,result_summary) " +
                        "VALUES(?,?,?,?,?,?,?)",
                runType, start, end, orders.size(), shipments.size(), diffCount, summary);
        log.info("[对账] {} 完成：{}", runType, summary);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("orders", orders.size());
        r.put("shipments", shipments.size());
        r.put("diffCount", diffCount);
        r.put("summary", summary);
        return r;
    }

    private EcOrderDTO findOrder(List<EcOrderDTO> orders, String orderNo) {
        for (EcOrderDTO o : orders) {
            if (o.getOrderNo() != null && o.getOrderNo().equals(orderNo)) return o;
        }
        return null;
    }

    /** 差异入队：同单同类型已有 open 差异不重复 */
    private int addDiff(String checkType, String bizNo, String source, String target,
                        String sourceValue, String targetValue, String severity, String detail) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rc_diff WHERE check_type=? AND biz_no=? AND status='open'",
                Integer.class, checkType, bizNo);
        if (exists != null && exists > 0) return 0;
        jdbc.update("INSERT INTO rc_diff(check_type,biz_no,source_system,target_system,source_value,target_value,severity,status,detail) " +
                        "VALUES(?,?,?,?,?,?,?,'open',?)",
                checkType, bizNo, source, target, sourceValue, targetValue, severity, detail);
        return 1;
    }
}
