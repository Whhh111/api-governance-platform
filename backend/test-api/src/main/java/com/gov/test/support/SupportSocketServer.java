package com.gov.test.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
class SupportSocketServer implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(SupportSocketServer.class);
    private static final String PATH = "/support-ws";
    private static final int MAX_FRAME = 8192;
    private final ObjectMapper json;
    private final SupportTickets tickets;
    private final SupportChat chat;
    private final String host;
    private final int port;
    private final Set<String> origins;
    private NioEventLoopGroup acceptors;
    private NioEventLoopGroup sockets;
    private DefaultEventExecutorGroup databaseWorkers;
    private Channel listener;

    SupportSocketServer(ObjectMapper json, SupportTickets tickets, SupportChat chat,
                        @Value("${app.support.host}") String host, @Value("${app.support.port}") int port,
                        @Value("${app.support.origins}") String origins) {
        this.json = json;
        this.tickets = tickets;
        this.chat = chat;
        this.host = host;
        this.port = port;
        this.origins = Arrays.stream(origins.split(",")).map(String::strip).filter(origin -> !origin.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public synchronized void start() {
        if (isRunning()) {
            return;
        }
        acceptors = new NioEventLoopGroup(1);
        sockets = new NioEventLoopGroup(2);
        databaseWorkers = new DefaultEventExecutorGroup(4);
        try {
            var bind = new ServerBootstrap()
                    .group(acceptors, sockets)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel channel) {
                            channel.pipeline()
                                    .addLast(new IdleStateHandler(65, 25, 0))
                                    .addLast(new HttpServerCodec(), new HttpObjectAggregator(MAX_FRAME))
                                    .addLast(new OriginCheck())
                                    .addLast(new WebSocketServerProtocolHandler(PATH, null, false, MAX_FRAME))
                                    .addLast(new WebSocketFrameAggregator(MAX_FRAME))
                                    .addLast(databaseWorkers, new SupportSocketHandler(json, tickets, chat));
                        }
                    })
                    .bind(host, port).awaitUninterruptibly();
            if (!bind.isSuccess()) {
                throw new IllegalStateException("无法启动客服 WebSocket 监听 " + host + ":" + port, bind.cause());
            }
            listener = bind.channel();
            log.info("Support WebSocket listening at {}", listener.localAddress());
        } catch (RuntimeException e) {
            stop();
            throw e;
        }
    }

    @Override
    public synchronized void stop() {
        if (listener != null) {
            listener.close().syncUninterruptibly();
            listener = null;
        }
        if (acceptors != null) {
            acceptors.shutdownGracefully(0, 3, TimeUnit.SECONDS).syncUninterruptibly();
            sockets.shutdownGracefully(0, 3, TimeUnit.SECONDS).syncUninterruptibly();
            databaseWorkers.shutdownGracefully(0, 3, TimeUnit.SECONDS).syncUninterruptibly();
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return listener != null && listener.isActive();
    }

    private final class OriginCheck extends SimpleChannelInboundHandler<FullHttpRequest> {
        @Override
        protected void channelRead0(ChannelHandlerContext context, FullHttpRequest request) {
            String origin = request.headers().get(HttpHeaderNames.ORIGIN);
            if (PATH.equals(request.uri()) && origin != null && origins.contains(origin)) {
                context.fireChannelRead(request.retain());
                return;
            }
            HttpResponseStatus status = PATH.equals(request.uri()) ? HttpResponseStatus.FORBIDDEN
                    : HttpResponseStatus.NOT_FOUND;
            context.writeAndFlush(new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status))
                    .addListener(ChannelFutureListener.CLOSE);
        }
    }
}
