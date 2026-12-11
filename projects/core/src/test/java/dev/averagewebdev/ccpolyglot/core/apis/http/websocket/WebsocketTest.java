// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebsocketTest {
    @Test
    void incomingMessagesFitAnArrayBuffer() {
        var old = CoreConfig.jsMaxArrayBufferSize;
        CoreConfig.jsMaxArrayBufferSize = 1 << 20;
        try {
            assertEquals(1 << 20, Websocket.maxMessageSize(0), "unlimited is capped");
            assertEquals(1 << 20, Websocket.maxMessageSize(1 << 24), "a larger limit is capped");
            assertEquals(1000, Websocket.maxMessageSize(1000), "a smaller limit is kept");
        } finally {
            CoreConfig.jsMaxArrayBufferSize = old;
        }
    }
}
