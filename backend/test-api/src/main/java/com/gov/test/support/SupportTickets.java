package com.gov.test.support;

import com.gov.test.mapper.ecommerce.SupportMessageMapper.Conversation;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
class SupportTickets {
    private static final Duration VALIDITY = Duration.ofSeconds(45);
    private static final int MAX_PENDING = 4096;
    private final Map<String, Ticket> tickets = new HashMap<>();

    synchronized String issue(Identity identity) {
        long now = System.currentTimeMillis();
        tickets.values().removeIf(ticket -> ticket.expiresAt() <= now);
        if (tickets.size() >= MAX_PENDING) {
            throw new IllegalStateException("客服连接繁忙，请稍后重试");
        }
        String code = UUID.randomUUID().toString();
        tickets.put(code, new Ticket(identity, now + VALIDITY.toMillis()));
        return code;
    }

    synchronized Identity consume(String code) {
        Ticket ticket = tickets.remove(code);
        return ticket != null && ticket.expiresAt() > System.currentTimeMillis() ? ticket.identity() : null;
    }

    record Identity(long merchantId, String queue, Conversation conversation) {
        boolean isAgent() {
            return conversation == null;
        }
    }

    private record Ticket(Identity identity, long expiresAt) {}
}
