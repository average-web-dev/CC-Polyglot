// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import com.google.common.base.Strings;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.Logging;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.http.*;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Options;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import dev.averagewebdev.ccpolyglot.core.util.AtomicHelpers;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.*;
import io.netty.util.concurrent.GenericFutureListener;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provides functionality to verify and connect to a remote websocket.
 */
public class Websocket extends Resource<Websocket> implements WebsocketClient {
    private static final Logger LOG = LoggerFactory.getLogger(Websocket.class);

    /**
     * We declare the maximum size to be 2^30 bytes. While messages can be much longer, we set an arbitrary limit as
     * working with larger messages (especially within a script VM) is absurd.
     */
    public static final int MAX_MESSAGE_SIZE = 1 << 30;

    /**
     * The largest message to accept: the configured limit (0 = none), but never more than a script can hold in an
     * {@code ArrayBuffer}, as the engine could not hand a larger message to it.
     */
    static int maxMessageSize(int configured) {
        return Math.min(configured <= 0 ? MAX_MESSAGE_SIZE : configured, CoreConfig.jsMaxArrayBufferSize);
    }

    /**
     * How long to wait for the server's answer to our {@link CloseWebSocketFrame} before closing the channel, in
     * seconds.
     */
    private static final long CLOSE_TIMEOUT = 5;

    /** The close code reported when the server never answered our close frame. */
    private static final int ABNORMAL_CLOSURE = 1006;

    // Volatile: assigned on one thread, then checkClosed(); dispose() may run on another at the same time, and one of
    // the two must see the other's write, or the connection stays open.
    private volatile @Nullable Future<?> executorFuture;
    private volatile @Nullable ChannelFuture channelFuture;
    private volatile @Nullable ScheduledFuture<?> closeFuture;

    /**
     * The connected channel, set by {@link #success} on Netty's thread before {@code websocket_success} is queued.
     * {@link #channelFuture} is only assigned once {@code connect()} returned on the executor thread, which may be
     * after the handshake completed and the program already sends.
     */
    private volatile @Nullable Channel channel;

    /** Whether we sent a close frame: no more messages may be sent, but the socket stays open for the answer. */
    private volatile boolean isClosing = false;

    private final IAPIEnvironment environment;
    private final int id;
    private final URI uri;
    private final String address;
    private final HttpHeaders headers;
    private final int timeout;

    private final boolean queueMessages;
    /** Received messages kept for {@code receive()} / {@code tryReceive()} when {@link #queueMessages} (guarded by itself). */
    private final ArrayDeque<WebsocketReceiveResult> inbox = new ArrayDeque<>();
    private static final int MAX_QUEUED = 256;

    /** How the connection attempt ended (set before its event is queued), or null while it runs. */
    private volatile WebsocketRequestHandle.@Nullable WebsocketConnectOutcome connectOutcome;
    /** How the connection ended (set before {@code websocket_closed} is queued), or null while it is open. */
    private volatile WebsocketHandle.@Nullable WebsocketCloseStatus closeStatus;

    private final AtomicInteger inFlight = new AtomicInteger(0);
    private final GenericFutureListener<? extends io.netty.util.concurrent.Future<? super Void>> onSend = f -> inFlight.decrementAndGet();

    public Websocket(
        ResourceGroup<Websocket> limiter, IAPIEnvironment environment, int id, URI uri, String address, HttpHeaders headers,
        int timeout, boolean queueMessages
    ) {
        super(limiter);
        this.queueMessages = queueMessages;
        this.environment = environment;
        this.id = id;
        this.uri = uri;
        this.address = address;
        this.headers = headers;
        this.timeout = timeout;
    }

    public void connect() {
        if (isClosed()) return;
        executorFuture = NetworkUtils.EXECUTOR.submit(this::doConnect);
        checkClosed();
    }

    private void doConnect() {
        // If we're cancelled, abort.
        if (isClosed()) return;

        try {
            var ssl = uri.getScheme().equalsIgnoreCase("wss");
            var socketAddress = NetworkUtils.getAddress(uri, ssl);
            var options = NetworkUtils.getOptions(uri.getHost(), socketAddress);
            var sslContext = ssl ? NetworkUtils.getSslContext() : null;
            var proxy = NetworkUtils.getProxyHandler(options, timeout);

            // getAddress may have a slight delay, so let's perform another cancellation check.
            if (isClosed()) return;

            channelFuture = new Bootstrap()
                .group(NetworkUtils.LOOP_GROUP)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        NetworkUtils.initChannel(ch, uri, socketAddress, sslContext, proxy, timeout);

                        var subprotocol = headers.get(HttpHeaderNames.SEC_WEBSOCKET_PROTOCOL);
                        var handshaker = new CustomWebSocketHandshaker(
                            uri, WebSocketVersion.V13, subprotocol, true, headers,
                            maxMessageSize(options.websocketMessage())
                        );

                        var p = ch.pipeline();
                        p.addLast(
                            new HttpClientCodec(),
                            new HttpObjectAggregator(8192),
                            WebsocketCompressionHandler.INSTANCE,
                            new WebSocketClientProtocolHandler(handshaker, false, timeout),
                            new WebsocketHandler(Websocket.this, handshaker, options)
                        );
                    }
                })
                .remoteAddress(socketAddress)
                .connect()
                .addListener(c -> {
                    if (!c.isSuccess()) failure(NetworkUtils.toFriendlyError(c.cause()));
                });

            // Do an additional check for cancellation
            checkClosed();
        } catch (HTTPRequestException e) {
            failure(NetworkUtils.toFriendlyError(e));
        } catch (Exception e) {
            failure(NetworkUtils.toFriendlyError(e));
            LOG.error(Logging.HTTP_ERROR, "Error in websocket", e);
        }
    }

    void success(Channel channel, HttpHeaders responseHeaders, Options options) {
        if (isClosed()) return;
        this.channel = channel;

        Map<String, String> headers = new HashMap<>();
        for (var header : responseHeaders) {
            headers.compute(header.getKey(), (k, existing) -> existing == null ? header.getValue() : existing + "," + header.getValue());
        }


        var handle = new WebsocketHandle(environment, id, this, headers, options);
        connectOutcome = new WebsocketRequestHandle.WebsocketConnectOutcome(handle, null);
        environment().queueEvent(new CoreEvents.WebsocketSuccess(id, address, handle));
        createOwnerReference(handle);

        checkClosed();
    }

    void failure(String message) {
        if (!tryClose()) return;
        connectOutcome = new WebsocketRequestHandle.WebsocketConnectOutcome(null, message);
        environment.queueEvent(new CoreEvents.WebsocketFailure(id, address, message));
    }

    /** A message arrived: kept for {@code receive()} if this connection queues them (its event is queued as well). */
    void received(WebsocketReceiveResult message) {
        if (!queueMessages) return;
        synchronized (inbox) {
            if (inbox.size() >= MAX_QUEUED) inbox.poll();
            inbox.add(message);
        }
    }

    @Override
    public boolean queuesMessages() {
        return queueMessages;
    }

    @Override
    public @Nullable WebsocketReceiveResult poll() {
        synchronized (inbox) {
            return inbox.poll();
        }
    }

    WebsocketRequestHandle.@Nullable WebsocketConnectOutcome connectOutcome() {
        return connectOutcome;
    }

    @Override
    public WebsocketHandle.@Nullable WebsocketCloseStatus closeStatus() {
        return closeStatus;
    }

    /**
     * The connection ended: the server sent a close frame (or answered ours), the connection was lost, or the server
     * did not answer our close frame in time. Queues {@code websocket_closed}.
     *
     * @param status The close code, or {@code -1} if there is none (the connection was lost).
     * @param reason The reason, or an error message if the connection was lost.
     */
    void serverClose(int status, String reason) {
        if (tryClose()) {
            closeStatus = new WebsocketHandle.WebsocketCloseStatus(status < 0 ? null : status, Strings.isNullOrEmpty(reason) ? null : reason);
            environment.queueEvent(new CoreEvents.WebsocketClosed(id, address,
                Strings.isNullOrEmpty(reason) ? null : reason,
                status < 0 ? null : status));
        }
    }

    @Override
    protected void dispose() {
        super.dispose();

        var channel = this.channel;
        this.channel = null;
        if (channel != null && channel.isOpen()) channel.close();
        executorFuture = closeFuture(executorFuture);
        channelFuture = closeChannel(channelFuture);
        closeFuture = closeFuture(closeFuture);
    }

    IAPIEnvironment environment() {
        return environment;
    }

    String address() {
        return address;
    }

    /**
     * The id of this websocket, unique on its computer; every event about it carries it.
     *
     * @return The websocket id.
     */
    public int id() {
        return id;
    }

    @Override
    public void sendText(String message) throws ScriptException {
        sendMessage(new TextWebSocketFrame(message), message.length());
    }

    @Override
    public void sendBinary(ByteBuffer message) throws ScriptException {
        long size = message.remaining();
        sendMessage(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(message)), size);
    }

    private void sendMessage(WebSocketFrame frame, long size) throws ScriptException {
        var channel = this.channel;
        if (channel == null || isClosing) throw new ScriptException(CLOSED_ERROR);

        // Grow the number of in-flight requests, aborting if we've hit the limit. This is then decremented when the
        // promise finishes.
        if (!AtomicHelpers.incrementToLimit(inFlight, ResourceQueue.DEFAULT_LIMIT)) {
            throw new ScriptException("Too many ongoing websocket messages");
        }

        environment.observe(Metrics.WEBSOCKET_OUTGOING, size);
        channel.writeAndFlush(frame).addListener(onSend);
    }

    @Override
    public void close(int status, String reason) {
        // Closing is idempotent: it must not fail if the socket is already closed or closing.
        var channel = this.channel;
        if (channel == null || isClosed() || isClosing) return;

        isClosing = true;

        var frame = status < 0 ? new CloseWebSocketFrame() : new CloseWebSocketFrame(status, reason);
        environment.observe(Metrics.WEBSOCKET_OUTGOING, frame.content().readableBytes());
        channel.writeAndFlush(frame);

        // Force-close the socket if the server does not answer. This reimplements
        // WebSocketProtocolHandler.applyCloseSentTimeout: our CustomWebSocketHandshaker cannot set forceCloseTimeoutMillis.
        closeFuture = channel.eventLoop().schedule(() -> serverClose(ABNORMAL_CLOSURE, ""), CLOSE_TIMEOUT, TimeUnit.SECONDS);
    }
}
