// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptCallback;
import org.graalvm.polyglot.Value;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A JS function handed to native code as a {@link ScriptCallback}: made on the process's thread during the host call,
 * it holds a keep-alive handle of the process until it is called or closed; the call itself runs as a task of the
 * process's loop, so it may come from any thread.
 */
final class GraalCallback implements ScriptCallback<Object> {
    private final GraalBridge bridge;
    private final Value function;
    private final int handle;
    private final AtomicBoolean done = new AtomicBoolean();

    GraalCallback(GraalBridge bridge, Value function) {
        this.bridge = bridge;
        this.function = function;
        handle = bridge.process().openHandle();
    }

    @Override
    public void call(@Nullable Object value) {
        if (!done.compareAndSet(false, true)) return;
        var process = bridge.process();
        process.post(() -> {
            process.closeHandle(handle);
            bridge.runtime.invokeMember("call", function, bridge.values.toJs(value, false));
        });
    }

    @Override
    public void close() {
        if (!done.compareAndSet(false, true)) return;
        var process = bridge.process();
        process.post(() -> process.closeHandle(handle));
    }
}
