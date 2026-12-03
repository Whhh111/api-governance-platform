package com.gov.test.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Conversation;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Delivery;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Event;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
class SupportChat {
    private final SupportMessageMapper messages;
    private final ObjectMapper json;
    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final Map<String, Set<Channel>> rooms = new ConcurrentHashMap<>();

    SupportChat(SupportMessageMapper messages, ObjectMapper json, KafkaTemplate<String, String> kafka,
                @Value("${app.support.topic}") String topic) {
        this.messages = messages;
        this.json = json;
        this.kafka = kafka;
        this.topic = topic;
    }

    void join(Channel channel, SupportTickets.Identity identity) throws JsonProcessingException {
        rooms.compute(room(identity), (key, channels) -> {
            Set<Channel> members = channels == null ? ConcurrentHashMap.newKeySet() : channels;
            members.add(channel);
            return members;
        });
        emit(channel, Map.of("type", "ready"));
        if (identity.isAgent()) {
            emit(channel, Map.of("type", "conversations", "items", messages.inbox(identity.merchantId(), identity.queue())));
        } else {
            history(channel, identity.conversation(), null);
        }
    }

    void leave(Channel channel, SupportTickets.Identity identity) {
        rooms.computeIfPresent(room(identity), (key, channels) -> {
            channels.remove(channel);
            return channels.isEmpty() ? null : channels;
        });
    }

    Conversation select(SupportTickets.Identity identity, String id) {
        Conversation conversation = identity.isAgent()
                ? messages.byMerchant(id, identity.merchantId(), identity.queue()) : identity.conversation();
        if (conversation == null || !conversation.id().equals(id)) {
            throw new IllegalArgumentException("客服会话不存在或无权访问");
        }
        return conversation;
    }

    void history(Channel channel, Conversation conversation, Long beforeId) throws JsonProcessingException {
        var items = messages.history(conversation.id(), beforeId);
        emit(channel, Map.of("type", "history", "conversationId", conversation.id(), "items", items,
                "older", beforeId != null, "hasMore", items.size() == 100));
    }

    void send(Channel channel, SupportTickets.Identity identity, Conversation conversation, JsonNode request)
            throws JsonProcessingException {
        JsonNode body = request.path("text");
        String text = body.isTextual() ? body.textValue().strip() : "";
        if (text.isEmpty() || text.length() > 1000) {
            throw new IllegalArgumentException("请输入 1 至 1000 字的消息");
        }
        if (conversation == null || !conversation.id().equals(request.path("conversationId").asText())) {
            throw new IllegalArgumentException("请先打开客服会话");
        }
        String sender = identity.isAgent() ? "agent" : "buyer";
        UUID clientId = UUID.fromString(request.path("clientId").asText());
        String eventId = UUID.nameUUIDFromBytes((conversation.id() + "/" + sender + "/" + clientId)
                .getBytes(StandardCharsets.UTF_8)).toString();
        Event event = new Event(eventId, conversation.id(), sender, text, System.currentTimeMillis());
        String payload = json.writeValueAsString(event);
        String accepted = json.writeValueAsString(Map.of("type", "accepted", "clientId", clientId.toString()));
        String failure = json.writeValueAsString(Map.of("type", "error", "message", "消息未确认入队，请重试",
                "clientId", clientId.toString()));
        try {
            kafka.send(topic, conversation.id(), payload)
                    .whenComplete((result, error) -> write(channel, error == null ? accepted : failure));
        } catch (org.springframework.kafka.KafkaException e) {
            write(channel, failure);
        }
    }

    void publish(Delivery delivery) throws JsonProcessingException {
        String payload = json.writeValueAsString(Map.of("type", "message", "message", delivery.message(),
                "buyerId", delivery.buyerId(), "orderNo", delivery.orderNo()));
        broadcast("buyer:" + delivery.conversationId(), payload);
        broadcast(agentRoom(delivery.merchantId(), delivery.queue()), payload);
    }

    void error(Channel channel, String message) throws JsonProcessingException {
        emit(channel, Map.of("type", "error", "message", message));
    }

    private void emit(Channel channel, Map<String, ?> event) throws JsonProcessingException {
        write(channel, json.writeValueAsString(event));
    }

    private void broadcast(String room, String payload) {
        Set<Channel> channels = rooms.get(room);
        if (channels != null) {
            channels.forEach(channel -> write(channel, payload));
        }
    }

    private static String room(SupportTickets.Identity identity) {
        return identity.isAgent() ? agentRoom(identity.merchantId(), identity.queue())
                : "buyer:" + identity.conversation().id();
    }

    private static String agentRoom(long merchantId, String queue) {
        return "agent:" + merchantId + ":" + queue;
    }

    private static void write(Channel channel, String payload) {
        if (channel.isActive()) {
            if (channel.isWritable()) {
                channel.writeAndFlush(new TextWebSocketFrame(payload));
            } else {
                channel.close();
            }
        }
    }
}
