package com.gov.test.report;

import com.gov.test.mapper.ecommerce.SalesReportMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@ConditionalOnProperty(name = "app.sales-report.enabled", havingValue = "true")
class SalesReportScheduler {
    private static final Logger log = LoggerFactory.getLogger(SalesReportScheduler.class);
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Set<String> TERMINAL = Set.of("SENT", "FAILED", "UNKNOWN");
    private final SalesReportMapper mapper;
    private final DailySalesReport report;
    private final FeishuSalesWebhook feishu;
    private final LocalTime sendTime;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> new Thread(task, "sales-report"));
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile LocalDate completedDate;

    SalesReportScheduler(SalesReportMapper mapper, DailySalesReport report, FeishuSalesWebhook feishu,
                         @Value("${app.sales-report.send-time}") String sendTime) {
        this.mapper = mapper;
        this.report = report;
        this.feishu = feishu;
        this.sendTime = LocalTime.parse(sendTime);
    }

    @Scheduled(initialDelay = 5000, fixedDelay = 60000)
    void queue() {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        LocalDate date = now.toLocalDate().minusDays(1);
        if (now.toLocalTime().isBefore(sendTime) || date.equals(completedDate) || !running.compareAndSet(false, true)) return;
        worker.execute(() -> {
            try {
                deliver(date);
            } catch (RuntimeException e) {
                log.warn("Sales report {} processing failed ({})", date, e.getClass().getSimpleName());
            } finally {
                running.set(false);
            }
        });
    }

    private void deliver(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(SHANGHAI);
        if (mapper.expire(date, now) == 1) log.warn("Sales report {} delivery lease expired; check delivery state", date);
        String state = mapper.state(date);
        if (state == null) mapper.ensureDelivery(date, now);
        else if (TERMINAL.contains(state)) {
            completedDate = date;
            return;
        }

        String token = UUID.randomUUID().toString();
        if (mapper.claim(date, now, now.plusMinutes(2), token) != 1) return;
        String text;
        try {
            text = report.prepare(date);
        } catch (RuntimeException e) {
            mapper.retry(date, token, LocalDateTime.now(SHANGHAI).plusMinutes(5), "Preparation failed");
            throw e;
        }
        LocalDateTime sendStarted = LocalDateTime.now(SHANGHAI);
        if (mapper.beginSend(date, sendStarted, sendStarted.plusMinutes(2), token) != 1) return;

        FeishuSalesWebhook.Outcome result = feishu.send(text);
        LocalDateTime finished = LocalDateTime.now(SHANGHAI);
        if ("READY".equals(result.state())) {
            mapper.retry(date, token, finished.plusMinutes(5), result.detail());
        } else if (mapper.finish(date, token, result.state(), "SENT".equals(result.state()) ? finished : null,
                result.detail()) == 1) {
            completedDate = date;
        }
        if ("SENT".equals(result.state())) log.info("Feishu sales report {} accepted", date);
        else log.warn("Feishu sales report {}: {}", date, result.detail());
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
