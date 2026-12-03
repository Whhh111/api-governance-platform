package com.gov.commerce.common;

import com.gov.biz.api.id.SnowflakeIds;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 雪花 ID + 业务单号生成。
 * 订单号使用业务前缀加完整雪花 ID，其他业务单号沿用日期和当日序列。
 */
@Component
public class Ids {

    private final SnowflakeIds orderIds;

    public Ids(@Value("${app.order.snowflake-worker-id:1}") int workerId) {
        this.orderIds = new SnowflakeIds(workerId);
    }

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
    private static final AtomicLong SEQ = new AtomicLong(-1);
    private static volatile String seqDate = "";
    private static final Object SEQ_LOCK = new Object();

    public String orderNo()   { return "SO" + orderIds.nextId(); }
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
        // 模拟承运商面单号：前缀 + 全局唯一雪花 ID 十进制（避免同毫秒撞号）
        return carrierCode + nextId();
    }

    private String no(String prefix) {
        // 当日原子递增序列：跨进程用 DB 唯一索引兜底；同进程内严格单调不撞号
        String date = LocalDate.now().format(D);
        synchronized (SEQ_LOCK) {
            if (!seqDate.equals(date)) {
                seqDate = date;
                // 用雪花低位做当日随机起点，跨重启不撞号；进程内原子递增保证单调
                SEQ.set(nextId() % 1_000_000);
            }
            long s = SEQ.incrementAndGet() % 1_000_000;
            return prefix + date + String.format("%06d", s);
        }
    }
}
