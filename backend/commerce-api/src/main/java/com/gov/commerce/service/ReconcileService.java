package com.gov.commerce.service;

import com.gov.commerce.mapper.ReconcileServiceMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 对账（billing_center）：订单vs支付、已出库履约vs运单、已取消订单vs仍锁定库存。
 * 差异入 t_reconcile_diff（biz_type+biz_no 去重），任务记录 t_reconcile_task。
 * 闭环：resolve/autoHeal 按差异类型执行真实补偿（补释放/补运单/自动退款），成功后 handle_status=30。
 */
@Service
public class ReconcileService {

    private static final Logger log = LoggerFactory.getLogger(ReconcileService.class);

    private final ReconcileServiceMapper mapper;
    private final Ids ids;
    private final InventoryService inventory;
    private final FulfillmentService fulfillment;

    public ReconcileService(ReconcileServiceMapper mapper, Ids ids, InventoryService inventory, FulfillmentService fulfillment) {
        this.mapper = mapper;
        this.ids = ids;
        this.inventory = inventory;
        this.fulfillment = fulfillment;
    }

    /** 供其他服务静态记录差异（演示便利；生产走消息）。 */
    public static void recordDiffStatic(ReconcileServiceMapper mapper, String bizType, String bizNo, String diffType, String localValue, String remoteValue) {
        Integer exists = mapper.countReconcileDiff(bizType, bizNo, diffType);
        if (exists != null && exists > 0) return;
        mapper.insertReconcileDiff(Ids.staticId(), "MANUAL", bizType, bizNo, diffType, localValue, remoteValue);
    }

    public Map<String, Object> run() {
        String taskNo = ids.rcTaskNo();
        int total = 0, diffs = 0;
        long taskId = ids.nextId();

        // 一：已支付订单 vs 支付单成功记录（双向）
        List<Map<String, Object>> paidOrders = mapper.selectPaidOrders();
        for (Map<String, Object> o : paidOrders) {
            total++;
            String no = (String) o.get("order_no");
            Integer pays = mapper.countPays(no);
            if (pays == null || pays == 0) { record(taskNo, "ORDER", no, "MISSING_REMOTE", "订单已支付", "无支付成功记录"); diffs++; }
        }
        List<Map<String, Object>> payments = mapper.selectPayments();
        for (Map<String, Object> p : payments) {
            total++;
            String no = (String) p.get("order_no");
            Integer st = mapper.selectOrderRun(no);
            if (st != null && st == 90) {
                record(taskNo, "ORDER", no, "STATUS", "支付成功", "订单已取消（需退款/人工核实）"); diffs++;
            }
        }

        // 二：已出库履约单 vs 运单
        List<Map<String, Object>> outbound = mapper.selectOutbound();
        for (Map<String, Object> f : outbound) {
            total++;
            Integer wbs = mapper.countWbs(f.get("fulfill_no"));
            if (wbs == null || wbs == 0) { record(taskNo, "WAYBILL", (String) f.get("fulfill_no"), "MISSING_REMOTE", "已出库", "无运单"); diffs++; }
        }

        // 三：已取消订单 vs 仍锁定的库存预扣
        List<Map<String, Object>> staleLocks = mapper.selectStaleLocks();
        for (Map<String, Object> l : staleLocks) {
            total++;
            record(taskNo, "INVENTORY", (String) l.get("order_no"), "STATUS", "订单已取消", "库存仍处于锁定状态（应补释放）"); diffs++;
        }

        mapper.insertReconcileTask(taskId, taskNo, "ORDER_WAYBILL", LocalDate.now(), total, diffs, new Timestamp(System.currentTimeMillis()));
        return Map.of("taskNo", taskNo, "checked", total, "diffs", diffs);
    }

    private void record(String taskNo, String bizType, String bizNo, String diffType, String localV, String remoteV) {
        Integer exists = mapper.countReconcileDiff(bizType, bizNo, diffType);
        if (exists != null && exists > 0) return;
        mapper.insertReconcileDiff2(ids.nextId(), taskNo, bizType, bizNo, diffType, localV, remoteV);
    }

    public Map<String, Object> summary() {
        Long tasks = mapper.countTasks();
        Long diffTotal = mapper.countDiffTotal();
        Long open = mapper.countOpen();
        Long closed = mapper.countClosed();
        List<Map<String, Object>> byType = mapper.selectByType();
        return Map.of("tasks", tasks, "diffTotal", diffTotal, "open", open, "closed", closed, "byType", byType);
    }

    public List<Map<String, Object>> diffs(Integer status, int limit) {
        return mapper.listDiffs(status, Math.max(1, Math.min(limit, 200)));
    }

    /** 单条差异闭环：先按类型补偿，成功 → 30 已闭环；补偿失败 → 20 人工处理。 */
    public Map<String, Object> resolve(long id, String remark) {
        Map<String, Object> diff = mapper.selectDiff(id);
        if (diff == null) {
            throw new BizException("NOT_FOUND", "差异单不存在：" + id);
        }
        Integer cur = ((Number) diff.get("handle_status")).intValue();
        if (cur == 30) return Map.of("id", id, "handleStatus", 30, "message", "差异已闭环（幂等返回）");
        if (cur == 20) {
            // 人工处理态：不再自动补偿，由运营确认后闭环（必须填原因）
            if (remark == null || remark.trim().isEmpty())
                throw new BizException("STATE", "人工闭环必须填写处理说明");
            mapper.updateReconcileDiffHandleStatus("人工确认闭环：" + remark, id);
            return Map.of("id", id, "handleStatus", 30, "action", "人工确认", "message", "人工确认闭环");
        }
        try {
            String action = compensate(diff);
            mapper.updateReconcileDiffHandleStatus2((remark == null || remark.isEmpty() ? "系统自动补偿：" : remark + "｜") + action, id);
            return Map.of("id", id, "handleStatus", 30, "action", action, "message", "已补偿并闭环");
        } catch (Exception e) {
            log.warn("[reconcile] 差异 {} 自动补偿失败: {}", id, e.getMessage());
            mapper.updateReconcileDiffHandleStatus3("自动补偿失败：" + (e.getMessage() == null ? "未知" : e.getMessage()), id);
            return Map.of("id", id, "handleStatus", 20, "message", "自动补偿失败，已转人工处理：" + e.getMessage());
        }
    }

    /** 批量自动补偿：扫描 0 待处理 / 10 自动重试 的差异。 */
    public Map<String, Object> autoHeal() {
        List<Map<String, Object>> list = mapper.selectReconcileDiffAutoHeal();
        int healed = 0, failed = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        for (Map<String, Object> d : list) {
            long id = ((Number) d.get("id")).longValue();
            Map<String, Object> r = resolve(id, "定时任务自动补偿");
            int st = ((Number) r.get("handleStatus")).intValue();
            if (st == 30) healed++; else failed++;
            details.add(Map.of("id", id, "handleStatus", st, "bizType", d.get("biz_type"), "bizNo", d.get("biz_no")));
        }
        Map<String, Object> result = Map.of("scanned", list.size(), "healed", healed, "failed", failed, "details", details);
        log.info("[reconcile] 自动补偿完成：{}", result);
        return result;
    }

    /** 按差异类型执行真实补偿，返回动作描述；不可自动补偿的类型抛异常转人工。 */
    private String compensate(Map<String, Object> diff) {
        String bizType = (String) diff.get("biz_type");
        String bizNo = (String) diff.get("biz_no");
        String diffType = (String) diff.get("diff_type");
        switch (bizType + "/" + diffType) {
            case "INVENTORY/STATUS": {
                // 已取消订单仍锁定 → 补释放
                inventory.release(bizNo);
                return "补释放预扣库存 " + bizNo;
            }
            case "WAYBILL/MISSING_REMOTE": {
                // 已出库无运单 → 补发运单
                fulfillment.createWaybill(bizNo);
                return "补发运单 " + bizNo;
            }
            case "ORDER/STATUS": {
                // 支付成功但订单已取消 → 自动全额退款（refund_no 幂等）
                List<Map<String, Object>> pays = mapper.selectPays(bizNo);
                if (pays.isEmpty()) throw new BizException("STATE", "无成功支付单可退款，需人工核实");
                Map<String, Object> pay = pays.get(0);
                Long payAmount = ((Number) pay.get("amount")).longValue();
                Long refunded = mapper.selectRefunded(bizNo);
                long rest = payAmount - (refunded == null ? 0 : refunded);
                if (rest <= 0) return "订单 " + bizNo + " 已全额退款（幂等返回）";
                try {
                    mapper.insertRefund(ids.nextId(), ids.refundNo(), bizNo, pay.get("payment_no"), rest, "对账自动补偿：支付成功但订单取消", "RC" + System.currentTimeMillis(), Timestamp.valueOf(LocalDateTime.now()));
                } catch (org.springframework.dao.DuplicateKeyException e) {
                    return "订单 " + bizNo + " 退款已存在（幂等返回）";
                }
                mapper.updatePaymentStatus(pay.get("payment_no"));
                mapper.updateAfterSaleRefundStatus(bizNo);
                return "自动退款 " + rest + " 分（订单 " + bizNo + "）";
            }
            case "EVENT/DEAD_LETTER": {
                // 死信事件：重投一次（幂等由消费端保证）
                Integer n = mapper.countEventOutbox(bizNo);
                if (n == null || n == 0) throw new BizException("STATE", "死信事件 " + bizNo + " 不存在，需人工核实");
                mapper.updateEventOutboxStatus(bizNo);
                return "重投死信事件 " + bizNo;
            }
            default:
                throw new BizException("STATE", "差异类型 " + bizType + "/" + diffType + " 不支持自动补偿，需人工处理");
        }
    }
}
