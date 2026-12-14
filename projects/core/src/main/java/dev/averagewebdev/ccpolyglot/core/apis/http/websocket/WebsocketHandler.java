// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.http.NetworkUtils;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Options;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.websocketx.*;
import io.netty.util.CharsetUtil;

import java.nio.charset.StandardCharsets;

class WebsocketHandler extends SimpleChannelInboundHandler<Object> {
    /** The close code of a close frame without a status code. */
    private static final int NO_STATUS = 1005;

    private final Websocket websocket;
    private final Options options;
    private final CustomWebSocketHandshaker handshaker;
    private boolean handshakeComplete = false;

    WebsocketHandler(Websocket websocket, CustomWebSocketHandshaker handshaker, Options options) {
        this.websocket = websocket;
        this.handshaker = handshaker;
        this.options = options;
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        fail("Connection closed");
        super.channelInactive(ctx);
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
        if (evt == WebSocketClientProtocolHandler.ClientHandshakeStateEvent.HANDSHAKE_COMPLETE) {
            var headers = handshaker.getResponseHeaders();
            if (headers == null) throw new NullPointerException("Headers cannot be null once handshake is complete");
            websocket.success(ctx.channel(), headers, options);
            handshakeComplete = true;
        } else if (evt == WebSocketClientProtocolHandler.ClientHandshakeStateEvent.HANDSHAKE_TIMEOUT) {
            websocket.failure("Timed out");
        }
    }

    @Override
    public void channelRead0(ChannelHandlerContext ctx, Object msg) {
        if (websocket.isClosed()) return;

        if (msg instanceof FullHttpResponse response) {
            throw new IllegalStateException("Unexpected FullHttpResponse (getStatus=" + response.status() + ", content=" + response.content().toString(CharsetUtil.UTF_8) + ')');
        }

        var frame = (WebSocketFrame) msg;
        if (frame instanceof TextWebSocketFrame textFrame) {
            var data = NetworkUtils.toBytes(textFrame.content());

            websocket.environment().observe(Metrics.WEBSOCKET_INCOMING, data.length);
            var text = new String(data, StandardCharsets.UTF_8);
            websocket.received(WebsocketReceiveResult.message(text, false));
            websocket.environment().queueEvent(CoreEvents.WebsocketMessage.text(websocket.id(), websocket.address(), text));
        } else if (frame instanceof BinaryWebSocketFrame) {
            var data = NetworkUtils.toBytes(frame.content());

            websocket.environment().observe(Metrics.WEBSOCKET_INCOMING, data.length);
            websocket.received(WebsocketReceiveResult.message(data, true));
            websocket.environment().queueEvent(CoreEvents.WebsocketMessage.binary(websocket.id(), websocket.address(), data));
        } else if (frame instanceof CloseWebSocketFrame closeFrame) {
            // A close frame without a status code counts as 1005 (RFC 6455, section 7.1.5).
            var status = closeFrame.statusCode();
            websocket.serverClose(status < 0 ? NO_STATUS : status, closeFrame.reasonText());
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        fail(NetworkUtils.toFriendlyError(cause));
        ctx.close();
    }

    private void fail(String message) {
        if (handshakeComplete) {
            websocket.serverClose(-1, message);
        } else {
            websocket.failure(message);
        }
    }
}
