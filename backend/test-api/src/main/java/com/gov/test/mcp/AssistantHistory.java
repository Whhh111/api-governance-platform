package com.gov.test.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
class AssistantHistory {
    private static final int MAX_TURNS = 20;
    private static final int CONTEXT_TURNS = 4;
    private static final String TTL_SECONDS = "604800";
    private static final DefaultRedisScript<Long> APPEND = new DefaultRedisScript<>("""
            local current = redis.call('LINDEX', KEYS[1], 0) or ''
            if current ~= ARGV[1] then return 0 end
            redis.call('LPUSH', KEYS[1], ARGV[2])
            redis.call('LTRIM', KEYS[1], 0, tonumber(ARGV[3]) - 1)
            return redis.call('EXPIRE', KEYS[1], ARGV[4])
            """, Long.class);
    private static final DefaultRedisScript<Long> RESET = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('LPUSH', KEYS[1], ARGV[1])
            return redis.call('EXPIRE', KEYS[1], ARGV[2])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final String prefix;

    AssistantHistory(StringRedisTemplate redis, ObjectMapper json,
                     @Value("${app.redis.key-prefix:api-governance:v1:}") String prefix) {
        this.redis = redis;
        this.json = json;
        this.prefix = prefix + "ecommerce:assistant:";
    }

    Conversation read(long userId) {
        List<String> entries = redis.opsForList().range(key(userId), 0, MAX_TURNS - 1);
        if (entries == null || entries.isEmpty()) return new Conversation("", List.of());
        List<Turn> turns = new ArrayList<>(entries.size());
        for (String entry : entries) {
            // A reset marker lets pending requests distinguish a new chat from an empty Redis key.
            if (!entry.startsWith("!")) turns.add(decode(entry));
        }
        Collections.reverse(turns);
        return new Conversation(entries.get(0), turns);
    }

    ArrayNode context(Conversation conversation) {
        ArrayNode context = json.createArrayNode();
        List<Turn> turns = conversation.turns();
        for (Turn turn : turns.subList(Math.max(0, turns.size() - CONTEXT_TURNS), turns.size())) {
            context.addObject().put("role", "user").put("content", turn.question());
            context.addObject().put("role", "assistant").put("content", turn.answer());
        }
        return context;
    }

    void append(long userId, Conversation conversation, Turn turn) {
        Long saved = redis.execute(APPEND, List.of(key(userId)), conversation.head(), encode(turn),
                Integer.toString(MAX_TURNS), TTL_SECONDS);
        if (!Long.valueOf(1).equals(saved)) {
            throw new IllegalStateException("对话已更新，请重新发送");
        }
    }

    void reset(long userId) {
        redis.execute(RESET, List.of(key(userId)), "!" + UUID.randomUUID(), TTL_SECONDS);
    }

    private String key(long userId) {
        return prefix + userId;
    }

    private String encode(Turn turn) {
        try {
            return json.writeValueAsString(turn);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法保存对话记录", e);
        }
    }

    private Turn decode(String entry) {
        try {
            return json.readValue(entry, Turn.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法读取对话记录，可开始新对话", e);
        }
    }

    record Conversation(String head, List<Turn> turns) {}

    record Turn(String id, String question, String answer, List<QwenShoppingAssistant.Source> sources) {
        Turn {
            sources = sources == null ? List.of() : List.copyOf(sources);
        }
    }
}
