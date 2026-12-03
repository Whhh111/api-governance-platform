package com.gov.test.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.test.mapper.ecommerce.SupportMessageMapper.Conversation;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;

import java.util.concurrent.TimeUnit;

final class SupportSocketHandler extends SimpleChannelInboundHandler<TextWebSocketFrame> {
    private static final Logger log = LoggerFactory.getLogger(SupportSocketHandler.class);
    private final ObjectMapper json;
    private final SupportTickets tickets;
    private final SupportChat chat;
    private SupportTickets.Identity identity;
    private Conversation activeConversation;

    SupportSocketHandler(ObjectMapper json, SupportTickets tickets, SupportChat chat) {
        this.json = json;
        this.tickets = tickets;
        this.chat = chat;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, TextWebSocketFrame frame) throws Exception {
        try {
            JsonNode request = json.readTree(frame.text());
            String type = request != null ? request.path("type").asText() : "";
            if (identity == null) {
                authenticate(context, request, type);
                return;
            }
            switch (type) {
                case "send" -> chat.send(context.channel(), identity, activeConversation, request);
                case "history" -> openHistory(context, request);
                default -> chat.error(context.channel(), "未知的客服消息类型");
            }
        } catch (JsonProcessingException e) {
            chat.error(context.channel(), "无效的消息格式");
        } catch (IllegalArgumentException e) {
            chat.error(context.channel(), e.getMessage());
        } catch (DataAccessException e) {
            log.warn("Support chat database request failed ({})", e.getClass().getSimpleName());
            chat.error(context.channel(), "客服记录暂不可用，请稍后重试");
        }
    }

    private void openHistory(ChannelHandlerContext context, JsonNode request) throws JsonProcessingException {
        String id = request.path("conversationId").asText();
        JsonNode before = request.path("beforeId");
        if (!before.isMissingNode() && (!before.isIntegralNumber() || !before.canConvertToLong() || before.asLong() <= 0)) {
            throw new IllegalArgumentException("无效的历史消息游标");
        }
        if (activeConversation == null || !activeConversation.id().equals(id)) {
            activeConversation = chat.select(identity, id);
        }
        chat.history(context.channel(), activeConversation, before.isMissingNode() ? null : before.asLong());
    }

    private void authenticate(ChannelHandlerContext context, JsonNode request, String type) throws JsonProcessingException {
        identity = "auth".equals(type) ? tickets.consume(request.path("ticket").asText()) : null;
        if (identity == null) {
            context.writeAndFlush(new CloseWebSocketFrame(1008, "invalid ticket")).addListener(ChannelFutureListener.CLOSE);
        } else {
            activeConversation = identity.conversation();
            chat.join(context.channel(), identity);
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext context, Object event) throws Exception {
        if (event instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
            context.executor().schedule(() -> {
                if (identity == null) {
                    context.close();
                }
            }, 8, TimeUnit.SECONDS);
        }
        if (event instanceof IdleStateEvent idle) {
            if (idle.state() == IdleState.READER_IDLE) {
                context.close();
            } else if (idle.state() == IdleState.WRITER_IDLE) {
                context.writeAndFlush(new PingWebSocketFrame());
            }
        }
        super.userEventTriggered(context, event);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) throws Exception {
        if (identity != null) {
            chat.leave(context.channel(), identity);
        }
        super.channelInactive(context);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        context.close();
    }
}
