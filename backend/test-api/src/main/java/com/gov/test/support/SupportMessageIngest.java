package com.gov.test.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Delivery;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Event;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Component
class SupportMessageIngest {
    private final SupportMessageMapper messages;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final SupportChat chat;

    SupportMessageIngest(SupportMessageMapper messages, ObjectMapper json,
                         @Qualifier("ecommerceTx") TransactionTemplate transaction, SupportChat chat) {
        this.messages = messages;
        this.json = json;
        this.transaction = transaction;
        this.chat = chat;
    }

    @KafkaListener(topics = "${app.support.topic}", groupId = "${app.support.group}")
    void persist(List<String> batch) throws JsonProcessingException {
        if (batch.isEmpty()) {
            return;
        }
        List<Event> decoded = new ArrayList<>(batch.size());
        for (String message : batch) {
            decoded.add(json.readValue(message, Event.class));
        }
        List<Delivery> committed = transaction.execute(status -> {
            messages.insertBatch(decoded);
            List<Delivery> deliveries = messages.batchDeliveries(decoded);
            Map<String, Long> heads = new TreeMap<>();
            deliveries.forEach(item -> heads.merge(item.conversationId(), item.id(), Math::max));
            if (!heads.isEmpty()) {
                messages.updateInbox(heads);
            }
            return deliveries;
        });
        for (Delivery delivery : committed) {
            chat.publish(delivery);
        }
    }
}
