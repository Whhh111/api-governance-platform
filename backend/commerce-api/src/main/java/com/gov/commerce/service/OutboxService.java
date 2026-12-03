package com.gov.commerce.service;

import com.gov.commerce.mapper.OutboxServiceMapper;
import com.gov.commerce.common.Ids;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Outbox 写入与投递状态维护（shop_center.t_event_outbox）。
 * 状态：0待投递 10已投递 20重试中 30已消费 40死信（重试耗尽，停止轮询）。
 */
@Service
public class OutboxService {

    private final OutboxServiceMapper mapper;
    private final Ids ids;

    public OutboxService(OutboxServiceMapper mapper, Ids ids) {
        this.mapper = mapper;
        this.ids = ids;
    }

    /** 业务事务内调用：落事件（NEW）。 */
    public void publish(String eventType, String bizNo, String payloadJson) {
        mapper.insertEventOutbox(ids.nextId(), ids.eventNo(), eventType, bizNo, payloadJson == null ? "{}" : payloadJson);
    }

    public void markConsumed(long id) {
        mapper.updateEventOutboxStatus(id);
    }

    public void markSent(long id) {
        mapper.updateEventOutboxStatus2(id);
    }

    /** 消费失败：未耗尽 → 20 + 退避；耗尽 → 40 死信（清空 next_retry_time 停止轮询）。 */
    public void markFailed(long id, int retryCount, int retryMax, int backoffSeconds) {
        if (retryCount >= retryMax) {
            mapper.updateEventOutboxStatus3(retryCount, id);
        } else {
            mapper.updateEventOutboxStatus4(backoffSeconds * (retryCount + 1), id);
        }
    }

    /** 事件列表（死信/重试/消费均可查看）。 */
    public List<Map<String, Object>> events(Integer status, int limit) {
        return mapper.listEvents(status, Math.max(1, Math.min(limit, 200)));
    }

    /** 人工重投死信：仅 status=40 → 0，清空重试计数，重新进入调度。 */
    public Map<String, Object> retry(long id) {
        int n = mapper.updateEventOutboxStatus5(id);
        if (n == 0) throw new com.gov.commerce.common.ApiResponse.BizException("STATE", "仅死信事件（status=40）可人工重投");
        return Map.of("id", id, "status", 0, "message", "已重新入队");
    }

    /** 人工确认放弃死信（不重投，关单留痕）。 */
    public Map<String, Object> ignore(long id) {
        int n = mapper.updateEventOutboxStatus6(id);
        if (n == 0) throw new com.gov.commerce.common.ApiResponse.BizException("STATE", "仅死信事件（status=40）可忽略");
        return Map.of("id", id, "status", 30, "message", "已人工确认忽略");
    }
}
