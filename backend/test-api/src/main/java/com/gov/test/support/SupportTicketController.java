package com.gov.test.support;

import com.gov.test.common.ApiResponse;
import com.gov.test.mapper.ecommerce.SupportMessageMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Conversation;
import com.gov.test.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.UUID;

@RestController
class SupportTicketController {
    private final SupportTickets tickets;
    private final SupportMessageMapper messages;
    private final SupportLogistics logistics;
    private final JwtUtil buyerJwt;
    private final JwtUtil merchantJwt;
    private final long legacySeller;

    SupportTicketController(SupportTickets tickets, SupportMessageMapper messages, SupportLogistics logistics,
                            JwtUtil buyerJwt, @Value("${app.support.merchant-jwt-secret}") String merchantSecret,
                            @Value("${app.support.legacy-seller-id}") long legacySeller) {
        this.tickets = tickets;
        this.messages = messages;
        this.logistics = logistics;
        this.buyerJwt = buyerJwt;
        this.merchantJwt = new JwtUtil(merchantSecret, 0);
        this.legacySeller = legacySeller;
    }

    @PostMapping("/ec/support/ticket")
    ResponseEntity<Map<String, Object>> buyer(HttpServletRequest request, @RequestBody BuyerRequest context,
                                              @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        if (!(request.getAttribute("currentUserId") instanceof Long buyerId)
                || buyerJwt.parse(authorization.substring(7)).containsKey("merchantId")) {
            return reply(401, ApiResponse.fail("请使用买家账号登录"));
        }
        try {
            String queue = queue(context.queue());
            String orderNo = context.orderNo();
            Long merchantId;
            if (context.shopId() != null) {
                if (!"commerce".equals(queue) || context.productId() != null || (orderNo != null && !orderNo.isBlank())) {
                    throw new IllegalArgumentException("请选择店铺咨询或订单咨询");
                }
                merchantId = messages.activeShop(context.shopId());
                orderNo = "";
            } else {
                if (orderNo == null || !orderNo.matches("[A-Za-z0-9_.-]{1,64}") || ".".equals(orderNo) || "..".equals(orderNo)) {
                    throw new IllegalArgumentException("请选择有效的订单");
                }
                merchantId = queue.equals("commerce")
                        ? messages.seller(buyerId, orderNo, productId(context), legacySeller)
                        : logistics.findMerchant(orderNo, buyerId, authorization);
            }
            if (merchantId == null || merchantId <= 0) {
                return reply(404, ApiResponse.fail("暂无可接待的商家客服"));
            }
            var key = new Conversation(UUID.randomUUID().toString(), queue, merchantId, buyerId, orderNo);
            Conversation conversation = messages.byContext(key);
            if (conversation == null) {
                messages.createConversation(key);
                conversation = messages.byContext(key);
            }
            return issue(new SupportTickets.Identity(merchantId, queue, conversation));
        } catch (IllegalArgumentException e) {
            return reply(400, ApiResponse.fail(e.getMessage()));
        } catch (RestClientException e) {
            return reply(502, ApiResponse.fail("暂时无法核实运单归属"));
        }
    }

    @PostMapping("/support/merchant/ticket")
    ResponseEntity<Map<String, Object>> merchant(@RequestBody MerchantRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        try {
            String queue = queue(request.queue());
            Long merchantId = merchantId(authorization, queue);
            if (merchantId == null) return reply(401, ApiResponse.fail("当前账号无法接待此客服队列"));
            return issue(new SupportTickets.Identity(merchantId, queue, null));
        } catch (IllegalArgumentException e) {
            return reply(400, ApiResponse.fail(e.getMessage()));
        }
    }

    private Long merchantId(String authorization, String queue) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        try {
            var claims = merchantJwt.parse(authorization.substring(7));
            Object id = claims.get("merchantId");
            if (!(id instanceof Number number) || number.longValue() <= 0) return null;
            long merchantId = number.longValue();
            long accountId = Long.parseLong(claims.getSubject());
            if (Boolean.TRUE.equals(claims.get("shopScope", Boolean.class))) {
                return "commerce".equals(queue) && "platform_admin".equals(claims.get("role", String.class))
                        && messages.platformAgent(accountId, merchantId) ? merchantId : null;
            }
            String role = messages.agentRole(accountId, merchantId);
            return role == null || ("support".equals(role) && !"commerce".equals(queue)) ? null : merchantId;
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    private static String queue(String queue) {
        if ("commerce".equals(queue) || "logistics".equals(queue)) {
            return queue;
        }
        throw new IllegalArgumentException("请选择电商或物流客服");
    }

    private static long productId(BuyerRequest context) {
        if (context.productId() == null || context.productId() <= 0) {
            throw new IllegalArgumentException("请选择订单商品");
        }
        return context.productId();
    }

    private ResponseEntity<Map<String, Object>> issue(SupportTickets.Identity identity) {
        try {
            return reply(200, ApiResponse.ok(Map.of("ticket", tickets.issue(identity))));
        } catch (IllegalStateException e) {
            return reply(503, ApiResponse.fail(e.getMessage()));
        }
    }

    private static ResponseEntity<Map<String, Object>> reply(int status, Map<String, Object> body) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(body);
    }

    record BuyerRequest(String queue, String orderNo, Long productId, Long shopId) {}
    record MerchantRequest(String queue) {}
}
