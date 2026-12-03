package com.gov.test.mapper.ecommerce;

import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface SupportMessageMapper {
    Long seller(@Param("buyerId") long buyerId, @Param("orderNo") String orderNo,
                @Param("productId") long productId, @Param("legacySeller") long legacySeller);

    Long activeShop(@Param("shopId") Long shopId);

    String agentRole(@Param("accountId") Long accountId, @Param("merchantId") Long merchantId);

    boolean platformAgent(@Param("accountId") long accountId, @Param("merchantId") long merchantId);

    Conversation byContext(Conversation context);

    int createConversation(Conversation conversation);

    Conversation byMerchant(@Param("id") String id, @Param("merchantId") long merchantId,
                            @Param("queue") String queue);

    List<InboxItem> inbox(@Param("merchantId") long merchantId, @Param("queue") String queue);

    List<Message> history(@Param("id") String id, @Param("beforeId") Long beforeId);

    List<Delivery> batchDeliveries(@Param("events") List<Event> events);

    int insertBatch(@Param("events") List<Event> events);

    int updateInbox(@Param("heads") Map<String, Long> heads);

    record Conversation(String id, String queue, long merchantId, long buyerId, String orderNo) {}

    record InboxItem(String conversationId, long buyerId, String orderNo, long id, String text, long sentAt) {}

    record Message(long id, String eventId, String conversationId, String sender, String text, long sentAt) {}

    record Event(String eventId, String conversationId, String sender, String text, long sentAt) {}

    record Delivery(long id, String eventId, String conversationId, String sender, String text, long sentAt,
                    long merchantId, long buyerId, String queue, String orderNo) {
        public Message message() {
            return new Message(id, eventId, conversationId, sender, text, sentAt);
        }
    }
}
