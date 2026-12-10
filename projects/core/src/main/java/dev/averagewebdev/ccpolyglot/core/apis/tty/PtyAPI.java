// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.tty;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import dev.averagewebdev.ccpolyglot.core.tty.Tty;

import java.util.Optional;

/**
 * The engine-internal {@code internal/pty} module: creates virtual TTYs. The ROM's {@code tty} module builds the
 * Node-style API on top of it.
 *
 * @cc.module internal/pty
 */
public class PtyAPI implements IComputerAPI {
    /** The size of a virtual TTY when none is given: the screen of a computer. */
    static final int DEFAULT_COLUMNS = 51;
    static final int DEFAULT_ROWS = 19;

    private final IAPIEnvironment environment;

    public PtyAPI(IAPIEnvironment environment) {
        this.environment = environment;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/pty" };
    }

    /**
     * Create a virtual TTY: not attached to a device, its output is read from {@code stdout}/{@code stderr} and its
     * input written to {@code stdin}.
     *
     * @param columns The width in characters (default 51).
     * @param rows    The height in characters (default 19).
     * @return The new TTY.
     * @throws ScriptException If the size is not positive.
     */
    @ScriptFunction
    public final TtyHandle create(Optional<Integer> columns, Optional<Integer> rows) throws ScriptException {
        var width = columns.orElse(DEFAULT_COLUMNS);
        var height = rows.orElse(DEFAULT_ROWS);
        if (width < 1 || height < 1) throw new ScriptException("Size must be positive");
        var tty = new Tty(width, height);
        tty.setOnInterrupt(() -> environment.queueEvent(new CoreEvents.Terminate(tty.id())));
        tty.setOnSuspend(() -> environment.queueEvent(new CoreEvents.TtySuspend(tty.id())));
        return new TtyHandle(environment::queueEvent, tty, true);
    }

    /**
     * Create a pipe, as for a pipeline or a child's stdio: what is written to it is read at the other end, and
     * {@code end()} closes it (readers get end of input once the buffered data is read). Unlike a TTY's pipes it has no
     * line discipline and no device.
     *
     * @param capacity How many characters it buffers before it is full (default: the configured pipe capacity; at
     *                 most the maximum string length), e.g. to hold a whole file read at once.
     * @return The new pipe.
     */
    @ScriptFunction
    public final PipeHandle createPipe(Optional<Integer> capacity) {
        var size = Math.max(CoreConfig.pipeCapacity, Math.min(capacity.orElse(0), CoreConfig.jsMaxStringLength));
        var pipe = new Pipe(size);
        return new PipeHandle(environment::queueEvent, pipe, pipe::write, null);
    }
}
