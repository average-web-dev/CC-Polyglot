// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.request;

import dev.averagewebdev.ccpolyglot.core.Logging;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.http.HTTPRequestException;
import dev.averagewebdev.ccpolyglot.core.apis.http.NetworkUtils;
import dev.averagewebdev.ccpolyglot.core.apis.http.Resource;
import dev.averagewebdev.ccpolyglot.core.apis.http.ResourceGroup;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.*;
import io.netty.handler.timeout.ReadTimeoutHandler;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Represents an in-progress HTTP request.
 */
public class HttpRequest extends Resource<HttpRequest> {
    private static final Logger LOG = LoggerFactory.getLogger(HttpRequest.class);

    private static final int MAX_REDIRECTS = 16;

    // Volatile: assigned on one thread, then checkClosed(); dispose() may run on another at the same time, and one of
    // the two must see the other's write, or the connection stays open.
    private volatile @Nullable Future<?> executorFuture;
    private volatile @Nullable ChannelFuture connectFuture;
    private volatile @Nullable HttpRequestHandler currentRequest;
    private volatile HttpRequestHandle.@Nullable HttpOutcome outcome;

    private final IAPIEnvironment environment;

    private final int id;
    private final String address;
    private final ByteBuf postBuffer;
    private final HttpHeaders headers;
    private final boolean binary;
    private final int timeout;

    final AtomicInteger redirects;

    public HttpRequest(
        ResourceGroup<HttpRequest> limiter, IAPIEnvironment environment, int id, String address, @Nullable ByteBuffer postBody,
        HttpHeaders headers, boolean binary, boolean followRedirects, int timeout
    ) {
        super(limiter);
        this.environment = environment;
        this.id = id;
        this.address = address;
        postBuffer = postBody != null
            ? Unpooled.wrappedBuffer(postBody)
            : Unpooled.buffer(0);
        this.headers = headers;
        this.binary = binary;
        redirects = new AtomicInteger(followRedirects ? MAX_REDIRECTS : 0);
        this.timeout = timeout;

        if (postBody != null) {
            if (!headers.contains(HttpHeaderNames.CONTENT_TYPE)) {
                headers.set(HttpHeaderNames.CONTENT_TYPE, "application/x-www-form-urlencoded; charset=utf-8");
            }

            if (!headers.contains(HttpHeaderNames.CONTENT_LENGTH)) {
                headers.set(HttpHeaderNames.CONTENT_LENGTH, postBuffer.readableBytes());
            }
        }
    }

    public IAPIEnvironment environment() {
        return environment;
    }

    /**
     * The id of this request, unique on its computer; every event about it carries it.
     *
     * @return The request id.
     */
    public int id() {
        return id;
    }

    /**
     * Abort this request: cancel the network work, free its slot in the limiter and drop its outcome. No event is
     * queued for an aborted request.
     *
     * @return Whether the request was still pending. {@code false} if it had already finished (its event is then
     * already queued) or was aborted before.
     */
    public boolean abort() {
        return tryClose();
    }

    public static URI checkUri(String address) throws HTTPRequestException {
        URI url;
        try {
            url = new URI(address);
        } catch (URISyntaxException e) {
            throw new HTTPRequestException("URL malformed");
        }

        checkUri(url);
        return url;
    }

    public static void checkUri(URI url) throws HTTPRequestException {
        // Validate the URL
        if (url.getScheme() == null) throw new HTTPRequestException("Must specify http or https");
        if (url.getHost() == null) throw new HTTPRequestException("URL malformed");

        var scheme = url.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            throw new HTTPRequestException("Invalid protocol '" + scheme + "'");
        }
    }

    public void request(URI uri, HttpMethod method) {
        if (isClosed()) return;
        executorFuture = NetworkUtils.EXECUTOR.submit(() -> doRequest(uri, method));
        checkClosed();
    }

    private void doRequest(URI uri, HttpMethod method) {
        // If we're cancelled, abort.
        if (isClosed()) return;

        try {
            var ssl = uri.getScheme().equalsIgnoreCase("https");
            var socketAddress = NetworkUtils.getAddress(uri, ssl);
            var options = NetworkUtils.getOptions(uri.getHost(), socketAddress);
            var sslContext = ssl ? NetworkUtils.getSslContext() : null;
            var proxy = NetworkUtils.getProxyHandler(options, timeout);

            // getAddress may have a slight delay, so let's perform another cancellation check.
            if (isClosed()) return;

            var requestBody = getHeaderSize(headers) + postBuffer.capacity();
            if (options.maxUpload() != 0 && requestBody > options.maxUpload()) {
                failure("Request body is too large");
                return;
            }

            // Add request size to the tracker before opening the connection
            environment.observe(Metrics.HTTP_REQUESTS);
            environment.observe(Metrics.HTTP_UPLOAD, requestBody);

            var handler = currentRequest = new HttpRequestHandler(this, uri, method, options);
            connectFuture = new Bootstrap()
                .group(NetworkUtils.LOOP_GROUP)
                .channelFactory(NioSocketChannel::new)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        NetworkUtils.initChannel(ch, uri, socketAddress, sslContext, proxy, timeout);

                        var p = ch.pipeline();
                        if (timeout > 0) p.addLast(new ReadTimeoutHandler(timeout, TimeUnit.MILLISECONDS));

                        p.addLast(
                            new HttpClientCodec(),
                            new HttpContentDecompressor(),
                            handler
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
            LOG.error(Logging.HTTP_ERROR, "Error in HTTP request", e);
        }
    }

    void failure(String message) {
        failure(message, null);
    }

    void failure(String message, @Nullable HttpResponseHandle object) {
        if (!tryClose()) return;
        outcome = new HttpRequestHandle.HttpOutcome(object, message);
        environment.queueEvent(new CoreEvents.HttpFailure(id, address, message, object));
    }

    void success(HttpResponseHandle object) {
        if (!tryClose()) return;
        outcome = new HttpRequestHandle.HttpOutcome(object, null);
        environment.queueEvent(new CoreEvents.HttpSuccess(id, address, object));
    }

    /** How the request ended (set before its event is queued), or null while it runs or after an abort. */
    HttpRequestHandle.@Nullable HttpOutcome outcome() {
        return outcome;
    }

    @Override
    protected void dispose() {
        super.dispose();

        executorFuture = closeFuture(executorFuture);
        connectFuture = closeChannel(connectFuture);
        currentRequest = closeCloseable(currentRequest);
    }

    public static long getHeaderSize(HttpHeaders headers) {
        long size = 0;
        for (var header : headers) {
            size += header.getKey() == null ? 0 : header.getKey().length();
            size += header.getValue() == null ? 0 : header.getValue().length() + 1;
        }
        return size;
    }

    public ByteBuf body() {
        return postBuffer;
    }

    public HttpHeaders headers() {
        return headers;
    }

    public boolean isBinary() {
        return binary;
    }
}
