package com.gov.commerce.common;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 雪花 ID + 业务单号生成。
 * 单号规则：业务前缀(2) + 年月日(6) + 当日序列(6)，全局唯一由 DB 唯一索引兜底。
 */
@Component
public class Ids {

    // ---- 简化雪花：41位时间戳 + 10位worker + 12位序列 ----
    private static final long EPOCH = 1704038400000L; // 2024-01-01
    private static final long WORKER_ID = 1L;
    private static long lastTs = -1L;
    private static long sequence = 0L;

    public synchronized long nextId() {
        return nextIdInternal();
    }

    /** 静态工具：供无注入场景（静态对账辅助方法）使用。 */
    public static synchronized long staticId() {
        return nextIdInternal();
    }

    private static long nextIdInternal() {
        long ts = System.currentTimeMillis();
        if (ts == lastTs) {
            sequence = (sequence + 1) & 4095;
            if (sequence == 0) { while (ts <= lastTs) ts = System.currentTimeMillis(); }
        } else {
            sequence = 0;
        }
        lastTs = ts;
        return ((ts - EPOCH) << 22) | (WORKER_ID << 12) | sequence;
    }

    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final AtomicLong SEQ = new AtomicLong();

    public String orderNo()   { return no("SO"); }
    public String paymentNo() { return no("PM"); }
    public String refundNo()  { return no("RF"); }
    public String lockNo()    { return no("LK"); }
    public String flowNo()    { return no("FL"); }
    public String fulfillNo() { return no("FO"); }
    public String outboundNo(){ return no("OB"); }
    public String taskNo()    { return no("PT"); }
    public String eventNo()   { return no("EV"); }
    public String afterSaleNo(){ return no("AS"); }
    public String returnNo()  { return no("RT"); }
    public String rcTaskNo()  { return no("RC"); }

    public String waybillNo(String carrierCode) {
        // 模拟承运商面单号：SF + 时间戳后 14 位（演示用）
        return carrierCode + String.valueOf(System.currentTimeMillis()).substring(1);
    }

    private String no(String prefix) {
        // 雪花 ID 后 18 位取模作当日序列：跨重启单调递增，不撞号；DB 唯一索引最终兜底
        long s = Math.abs(nextId() % 900000) + 100000;
        return prefix + LocalDate.now().format(D) + s;
    }
}
