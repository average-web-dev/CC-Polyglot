// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http

import io.netty.bootstrap.ServerBootstrap
import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import io.netty.channel.*
import io.netty.channel.nio.NioEventLoopGroup
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioServerSocketChannel
import io.netty.handler.codec.http.*
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame
import io.netty.handler.codec.http.websocketx.WebSocketFrame
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler.HandshakeComplete
import io.netty.handler.codec.http.websocketx.extensions.compression.WebSocketServerCompressionHandler
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Counters of what the test server saw, for tests that look at the server side of a request. */
class ServerStats {
    /** The number of requests to `/seq` so far; the n-th request is answered with `n`. */
    val sequence = AtomicInteger()

    /** The number of requests to `/hang` (never answered) that arrived. */
    val hangStarted = AtomicInteger()

    /** The number of `/hang` requests whose connection was closed by the client. */
    val hangClosed = AtomicInteger()

    /** The websockets that are open on the server right now. */
    val websocketsOpen = AtomicInteger()

    /** The body of the last request to `/echo`. */
    val lastBody = AtomicReference<ByteArray>()
}

class HttpServer(
    val port: Int,
    private val workerGroup: EventLoopGroup,
    private val activeConnections: Set<Channel>,
    val stats: ServerStats,
) {
    /** Stop the server from running */
    fun stop() {
        workerGroup.shutdownGracefully()
    }

    /** Broadcast this message to every connected websocket */
    fun broadcast(message: WebSocketFrame) {
        for (chan in activeConnections) chan.writeAndFlush(message)
    }

    companion object {
        /**
         * Runs a small HTTP server to run alongside [TestHttpApi]. With [closeWebsocket] false, the server never
         * answers a websocket close frame.
         */
        fun runServer(closeWebsocket: Boolean = true, run: (server: HttpServer) -> Unit) {
            val workerGroup: EventLoopGroup = NioEventLoopGroup(2)
            val activeConnections = mutableSetOf<Channel>()
            val stats = ServerStats()
            try {
                val ch = ServerBootstrap()
                    .group(workerGroup)
                    .channel(NioServerSocketChannel::class.java)
                    .childHandler(
                        object : ChannelInitializer<SocketChannel>() {
                            override fun initChannel(ch: SocketChannel) {
                                val p: ChannelPipeline = ch.pipeline()
                                p.addLast(HttpServerCodec())
                                p.addLast(HttpContentCompressor())
                                p.addLast(HttpObjectAggregator(8192))
                                p.addLast(HttpServerHandler(stats))
                                p.addLast(WebSocketServerCompressionHandler())
                                p.addLast(
                                    WebSocketServerProtocolHandler(
                                        WebSocketServerProtocolConfig.newBuilder()
                                            .websocketPath("/ws")
                                            .allowExtensions(true)
                                            .handleCloseFrames(closeWebsocket)
                                            .build(),
                                    ),
                                )
                                p.addLast(WebSocketFrameHandler(activeConnections, stats))
                            }
                        },
                    ).bind(0).sync().channel()
                val port = (ch.localAddress() as InetSocketAddress).port
                try {
                    run(HttpServer(port, workerGroup, activeConnections, stats))
                } finally {
                    ch.close().sync()
                }
            } finally {
                workerGroup.shutdownGracefully().get()
            }
        }
    }
}

/**
 * A HTTP handler which hosts `/` (a simple static page), `/seq` (the number of the request), `/echo` (keeps the request body in [ServerStats.lastBody]), `/hang` (never answers),
 * `/info` (the method, headers and body of the request as JSON), `/json`, `/cookies` (two `Set-Cookie` headers), `/redirect` (to `/`), `/status/201`, `/status/404`, `/status/500`
 * and `/ws` (see [WebSocketFrameHandler])
 */
private class HttpServerHandler(private val stats: ServerStats) : SimpleChannelInboundHandler<FullHttpRequest>() {
    private var hanging = false

    companion object {
        private val CONTENT = "Hello, world!".toByteArray(StandardCharsets.UTF_8)
    }

    override fun channelReadComplete(ctx: ChannelHandlerContext) {
        ctx.flush()
    }

    override fun channelRead0(ctx: ChannelHandlerContext, request: FullHttpRequest) {
        when (request.uri()) {
            "/", "/index.html" -> handleIndex(ctx, request)
            "/ws" -> handleWebsocket(ctx, request)
            "/seq" -> sendHttpResponse(
                ctx,
                request,
                DefaultFullHttpResponse(
                    request.protocolVersion(),
                    HttpResponseStatus.OK,
                    Unpooled.wrappedBuffer(stats.sequence.incrementAndGet().toString().toByteArray(StandardCharsets.UTF_8)),
                ),
            )
            "/echo" -> {
                stats.lastBody.set(ByteBufUtil.getBytes(request.content()))
                handleIndex(ctx, request)
            }
            "/hang" -> {
                hanging = true
                stats.hangStarted.incrementAndGet()
            }
            "/info" -> {
                val headers = request.headers().entries().joinToString(",") { "${jsonString(it.key.lowercase())}:${jsonString(it.value)}" }
                val body = jsonString(request.content().toString(StandardCharsets.UTF_8))
                respond(ctx, request, HttpResponseStatus.OK, "{\"method\":${jsonString(request.method().name())},\"headers\":{$headers},\"body\":$body}", "application/json")
            }
            "/json" -> respond(ctx, request, HttpResponseStatus.OK, "{\"hello\":\"world\",\"list\":[1,2,3]}", "application/json")
            "/..%2Fescaped.txt" -> respond(ctx, request, HttpResponseStatus.OK, "escaped", "text/plain")
            "/binary" -> {
                val response = DefaultFullHttpResponse(
                    request.protocolVersion(),
                    HttpResponseStatus.OK,
                    Unpooled.wrappedBuffer(byteArrayOf(0, -1, -128, 10, -56, 65)),
                )
                response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/octet-stream")
                HttpUtil.setContentLength(response, response.content().readableBytes().toLong())
                sendHttpResponse(ctx, request, response, true)
            }
            "/script.js" -> respond(ctx, request, HttpResponseStatus.OK, "console.log('ran ' + process.argv.slice(2).join(','));", "text/javascript")
            "/redirect" -> {
                val response = DefaultFullHttpResponse(request.protocolVersion(), HttpResponseStatus.FOUND)
                response.headers().set(HttpHeaderNames.LOCATION, "/")
                HttpUtil.setContentLength(response, 0)
                sendHttpResponse(ctx, request, response, true)
            }
            "/cookies" -> {
                val response = DefaultFullHttpResponse(request.protocolVersion(), HttpResponseStatus.OK)
                response.headers().add(HttpHeaderNames.SET_COOKIE, "a=1; Expires=Wed, 21 Oct 2026 07:28:00 GMT")
                response.headers().add(HttpHeaderNames.SET_COOKIE, "b=2")
                HttpUtil.setContentLength(response, 0)
                sendHttpResponse(ctx, request, response, true)
            }
            "/status/201" -> respond(ctx, request, HttpResponseStatus.CREATED, "created", "text/plain")
            "/status/404" -> respond(ctx, request, HttpResponseStatus.NOT_FOUND, "nothing here", "text/plain")
            "/status/500" -> respond(ctx, request, HttpResponseStatus.INTERNAL_SERVER_ERROR, "broken", "text/plain")
            else -> sendHttpResponse(ctx, request, DefaultFullHttpResponse(request.protocolVersion(), HttpResponseStatus.NOT_FOUND))
        }
    }

    override fun channelInactive(ctx: ChannelHandlerContext) {
        if (hanging) stats.hangClosed.incrementAndGet()
        super.channelInactive(ctx)
    }

    private fun jsonString(text: String): String {
        val out = StringBuilder("\"")
        for (c in text) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c < ' ' -> out.append("\\u%04x".format(c.code))
                else -> out.append(c)
            }
        }
        return out.append('"').toString()
    }

    private fun respond(ctx: ChannelHandlerContext, request: FullHttpRequest, status: HttpResponseStatus, body: String, type: String) {
        val response = DefaultFullHttpResponse(request.protocolVersion(), status, Unpooled.wrappedBuffer(body.toByteArray(StandardCharsets.UTF_8)))
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, type)
        HttpUtil.setContentLength(response, response.content().readableBytes().toLong())
        sendHttpResponse(ctx, request, response, true)
    }

    private fun handleIndex(ctx: ChannelHandlerContext, request: FullHttpRequest) {
        sendHttpResponse(
            ctx,
            request,
            DefaultFullHttpResponse(request.protocolVersion(), HttpResponseStatus.OK, Unpooled.wrappedBuffer(CONTENT)),
        )
    }

    private fun handleWebsocket(ctx: ChannelHandlerContext, request: FullHttpRequest) {
        if (!request.headers().contains(HttpHeaderNames.UPGRADE, HttpHeaderValues.WEBSOCKET, true)) {
            return sendHttpResponse(ctx, request, DefaultFullHttpResponse(request.protocolVersion(), HttpResponseStatus.BAD_REQUEST))
        }

        ctx.fireChannelRead(request.retain())
    }

    private fun sendHttpResponse(ctx: ChannelHandlerContext, request: FullHttpRequest, response: FullHttpResponse, keepBody: Boolean = false) {
        // Generate an error page if response getStatus code is not OK (200).
        val responseStatus = response.status()
        if (responseStatus.code() != 200 && !keepBody) {
            ByteBufUtil.writeUtf8(response.content(), responseStatus.toString())
            HttpUtil.setContentLength(response, response.content().readableBytes().toLong())
        }

        // Send the response and close the connection if necessary.
        val keepAlive = HttpUtil.isKeepAlive(request) && responseStatus.code() == 200
        HttpUtil.setKeepAlive(response, keepAlive)
        val future = ctx.writeAndFlush(response)
        if (!keepAlive) future.addListener(ChannelFutureListener.CLOSE)
    }
}

/**
 * A basic WS server: a text message comes back in upper case, except `close` (the server closes with code 4001 and the
 * reason `bye`) and `binary` (answered with the bytes 1, 2, 3); a binary message comes back unchanged.
 */
private class WebSocketFrameHandler(private val activeConnections: MutableSet<Channel>, private val stats: ServerStats) : SimpleChannelInboundHandler<WebSocketFrame>() {
    override fun channelRead0(ctx: ChannelHandlerContext, frame: WebSocketFrame) {
        if (frame is TextWebSocketFrame) {
            // Send the uppercase string back.
            val request = frame.text()
            when (request) {
                "close" -> ctx.channel().writeAndFlush(CloseWebSocketFrame(4001, "bye")).addListener(ChannelFutureListener.CLOSE)
                "binary" -> ctx.channel().writeAndFlush(BinaryWebSocketFrame(Unpooled.wrappedBuffer(byteArrayOf(1, 2, 3))))
                else -> ctx.channel().writeAndFlush(TextWebSocketFrame(request.uppercase()))
            }
        } else if (frame is BinaryWebSocketFrame) {
            ctx.channel().writeAndFlush(BinaryWebSocketFrame(frame.content().retain()))
        } else if (frame is CloseWebSocketFrame) {
            // Only reached when the protocol handler does not answer close frames: ignore them.
        } else {
            throw UnsupportedOperationException("unsupported frame type: ${frame.javaClass.name}")
        }
    }

    override fun userEventTriggered(ctx: ChannelHandlerContext, evt: Any) {
        if (evt is HandshakeComplete) {
            // Channel upgrade to websocket, remove HttpServerHandler.
            ctx.pipeline().remove(HttpServerHandler::class.java)
            activeConnections.add(ctx.channel())
            stats.websocketsOpen.incrementAndGet()
        } else {
            super.userEventTriggered(ctx, evt)
        }
    }

    override fun channelInactive(ctx: ChannelHandlerContext) {
        super.channelInactive(ctx)
        if (activeConnections.remove(ctx.channel())) stats.websocketsOpen.decrementAndGet()
    }
}
