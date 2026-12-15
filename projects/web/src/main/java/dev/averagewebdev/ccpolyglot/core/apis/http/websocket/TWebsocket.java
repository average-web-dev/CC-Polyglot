// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import cc.tweaked.web.js.Console;
import com.google.common.base.Strings;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.http.Resource;
import dev.averagewebdev.ccpolyglot.core.apis.http.ResourceGroup;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Action;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Options;
import io.netty.handler.codec.http.HttpHeaders;
import org.jspecify.annotations.Nullable;
import org.teavm.jso.typedarrays.ArrayBuffer;
import org.teavm.jso.typedarrays.Int8Array;
import org.teavm.jso.websocket.WebSocket;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Replaces {@link Websocket} with a version which uses Javascript's built-in {@link WebSocket} client.
 */
public class TWebsocket extends Resource<TWebsocket> implements WebsocketClient {
    private final IAPIEnvironment environment;
    private final int id;
    private final URI uri;
    private final String address;

    private @Nullable WebSocket websocket;

    public TWebsocket(ResourceGroup<TWebsocket> limiter, IAPIEnvironment environment, int id, URI uri, String address, HttpHeaders headers, int timeout) {
        super(limiter);
        this.environment = environment;
        this.id = id;
        this.uri = uri;
        this.address = address;
    }

    public void connect() {
        if (isClosed()) return;

        var client = this.websocket = new WebSocket(uri.toASCIIString());
        client.setBinaryType("arraybuffer");
        client.onOpen(e -> success(Action.ALLOW.toPartial().toOptions()));
        client.onError(e -> {
            Console.error(e);
            failure("Could not connect");
        });
        client.onMessage(e -> {
            if (isClosed()) return;
            if (e.getData() instanceof ArrayBuffer buffer) {
                var contents = new Int8Array(buffer).copyToJavaArray();
                environment.queueEvent(CoreEvents.WebsocketMessage.binary(id, address, contents));
            } else {
                environment.queueEvent(CoreEvents.WebsocketMessage.text(id, address, e.getDataAsString()));
            }
        });
        client.onClose(e -> serverClose(e.getCode(), e.getReason()));
    }

    @Override
    public void sendText(String message) {
        if (websocket == null) return;
        websocket.send(message);
    }

    @Override
    public void sendBinary(ByteBuffer message) {
        if (websocket == null) return;
        websocket.send(Int8Array.fromJavaBuffer(message));
    }

    @Override
    protected void dispose() {
        super.dispose();
        if (websocket != null) {
            websocket.close();
            websocket = null;
        }
    }

    private void success(Options options) {
        if (isClosed()) return;

        var handle = new WebsocketHandle(environment, id, this, List.of(), options);
        environment.queueEvent(new CoreEvents.WebsocketSuccess(id, address, handle));
        createOwnerReference(handle);

        checkClosed();
    }

    void failure(String message) {
        if (tryClose()) environment.queueEvent(new CoreEvents.WebsocketFailure(id, address, message));
    }

    @Override
    public void close(int status, String reason) {
        var websocket = this.websocket;
        if (websocket == null || isClosed()) return;
        // The browser runs the closing handshake; its close event ends up in serverClose.
        if (status < 0) {
            websocket.close();
        } else {
            websocket.close(status, reason);
        }
    }

    void serverClose(int status, String reason) {
        if (!tryClose()) return;

        environment.queueEvent(new CoreEvents.WebsocketClosed(id, address, Strings.isNullOrEmpty(reason) ? null : reason, status < 0 ? null : status));
    }
}
