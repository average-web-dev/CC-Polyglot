// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.tty;

import dev.averagewebdev.ccpolyglot.api.scripting.ICallback;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptName;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * One direction of a TTY ({@code stdin}, {@code stdout} or {@code stderr}), as seen by scripts.
 * <p>
 * The engine-internal side of the ROM's {@code tty} streams: it reads plain strings and writes strings or bytes, and {@code read()}
 * blocks until data arrives.
 *
 * @cc.module internal/pty.Pipe
 */
public final class PipeHandle {
    private final Consumer<Record> queue;
    private final Pipe pipe;
    private final Predicate<String> writer;
    private final @Nullable Integer tty;

    /**
     * @param queue  Queues an event on the computer reading this pipe, to wake it when data arrives.
     * @param pipe   The pipe.
     * @param writer Where writes go: the pipe itself, or the line discipline for a TTY's {@code stdin}; returns
     *               whether the data was taken.
     * @param tty    The TTY whose input this pipe carries (its {@code stdin}), or {@code null}.
     */
    PipeHandle(Consumer<Record> queue, Pipe pipe, Predicate<String> writer, @Nullable Integer tty) {
        this.queue = queue;
        this.pipe = pipe;
        this.writer = writer;
        this.tty = tty;
    }

    /**
     * A handle on a plain pipe (not a TTY's input).
     *
     * @param queue Queues an event on the computer reading the pipe.
     * @param pipe  The pipe.
     * @return The handle.
     */
    public static PipeHandle of(Consumer<Record> queue, Pipe pipe) {
        return new PipeHandle(queue, pipe, pipe::write, null);
    }

    /** The pipe itself (for runtimes that read and write it natively). */
    public Pipe pipe() {
        return pipe;
    }

    /**
     * The id of this pipe, as carried by the {@code pipe_data} and {@code pipe_readable} events.
     *
     * @return The id.
     */
    @ScriptFunction
    public int getId() {
        return pipe.id();
    }

    /**
     * Wait until data is available and return it: everything buffered up to the next end of input.
     *
     * @return The text, or {@code undefined} at end of input (Ctrl+D on an empty line, or the pipe was closed).
     * @cc-r.return string | undefined
     */
    @ScriptFunction
    public MethodResult read() {
        return new ReadCallback().next();
    }

    /**
     * Return what can be read now, without waiting.
     *
     * @return The text ({@code ""} if nothing is buffered), or {@code undefined} at end of input.
     */
    @ScriptFunction
    public Optional<String> tryRead() {
        return Optional.ofNullable(pipe.read().data());
    }

    /**
     * Write text. For a TTY's {@code stdin}, the text passes the line discipline as if it were typed. Never blocks:
     * see {@link #isFull()}.
     *
     * @param data The text.
     * @return Whether the data was taken: false once the pipe has ended, or if it holds four times its capacity
     * already (the data is dropped).
     */
    @ScriptFunction
    public boolean write(String data) {
        return writer.test(data);
    }

    /**
     * Write bytes, taken as Latin-1, one character each (the terminal's character set); as {@link #write(String)}
     * otherwise.
     *
     * @param data The bytes.
     * @return Whether the data was taken.
     */
    @ScriptFunction("write")
    public boolean writeBytes(ByteBuffer data) {
        return writer.test(StandardCharsets.ISO_8859_1.decode(data).toString());
    }

    /**
     * Whether the pipe holds its capacity or more (a writer should wait for it to drain).
     *
     * @return Whether it is full.
     */
    @ScriptFunction
    public boolean isFull() {
        return pipe.isFull();
    }

    /**
     * How many characters the pipe buffers before it is full.
     *
     * @return The capacity.
     */
    @ScriptFunction
    public int getCapacity() {
        return pipe.capacity();
    }

    /**
     * Wait until the pipe is no longer full (or has ended).
     *
     * @return Nothing, once a write may go on.
     * @cc-r.return void
     */
    @ScriptFunction
    public MethodResult waitDrain() {
        return new DrainCallback().next();
    }

    /**
     * Queue a {@code pipe_drain} event for this pipe once it is no longer full, without waiting. Returns false (and
     * queues nothing) if it is not full.
     *
     * @return Whether an event will follow.
     */
    @ScriptFunction
    public boolean notifyDrain() {
        return pipe.awaitDrain(() -> queue.accept(new CoreEvents.PipeDrain(pipe.id())));
    }

    /**
     * Queue a {@code pipe_readable} event for this pipe once something can be read, without waiting. Returns false (and
     * queues nothing) if something can be read already. Lets one wait cover several pipes (GraalJS's
     * {@code internal/kernel.waitChild}).
     *
     * @return Whether an event will follow.
     */
    @ScriptFunction
    public boolean notifyReadable() {
        return pipe.await(() -> queue.accept(new CoreEvents.PipeReadable(pipe.id())));
    }

    /**
     * Tell the pipe that the {@code pipe_data} event it pushed last has been handled, so it pushes the next one. A
     * flowing pipe has one event outstanding at a time: while its reader falls behind, the pipe fills up and its writer
     * is held back.
     */
    @ScriptFunction
    public void acknowledge() {
        pipe.acknowledge();
    }

    /**
     * Start or stop pushing what becomes readable as {@code pipe_data} events (data, or {@code null} at end of input)
     * to this computer, instead of keeping it for {@link #read()}. Buffered data is pushed at once.
     *
     * @param flowing Whether to push.
     */
    @ScriptFunction
    public void setFlowing(boolean flowing) {
        pipe.setFlow(flowing ? read -> queue.accept(new CoreEvents.PipeData(pipe.id(), read.data(), tty)) : null);
    }

    /**
     * Whether data is pushed as {@code pipe_data} events.
     *
     * @return Whether the pipe flows.
     */
    @ScriptFunction
    public boolean isFlowing() {
        return pipe.isFlowing();
    }

    /** Close the pipe: readers get end of input once the buffered data is read. In Lua {@code close} ({@code end} is a keyword there). */
    @ScriptFunction(names = @ScriptName(language = "lua", value = "close"))
    public void end() {
        pipe.end();
    }

    /**
     * Whether the pipe was closed with {@link #end()}.
     *
     * @return Whether it is closed.
     */
    @ScriptFunction
    public boolean isEnded() {
        return pipe.isEnded();
    }

    /**
     * The number of characters waiting to be read.
     *
     * @return The number of buffered characters.
     */
    @ScriptFunction
    public int getBuffered() {
        return pipe.buffered();
    }

    private final class DrainCallback implements ICallback {
        private final MethodResult pull = MethodResult.pullEvent("pipe_drain", this);

        MethodResult next() {
            return notifyDrain() ? pull : MethodResult.of();
        }

        @Override
        public MethodResult resume(@Nullable Object[] response) {
            if (response.length < 2 || !(response[1] instanceof Number id) || id.intValue() != pipe.id()) return pull;
            return next();
        }
    }

    private final class ReadCallback implements ICallback {
        private final MethodResult pull = MethodResult.pullEvent("pipe_readable", this);

        MethodResult next() {
            while (true) {
                var read = pipe.read();
                // End of input (no data) is undefined in JS.
                if (!read.isEmpty()) return read.data() == null ? MethodResult.of() : MethodResult.of(read.data());
                if (pipe.await(() -> queue.accept(new CoreEvents.PipeReadable(pipe.id())))) return pull;
            }
        }

        @Override
        public MethodResult resume(@Nullable Object[] response) {
            if (response.length < 2 || !(response[1] instanceof Number id) || id.intValue() != pipe.id()) return pull;
            return next();
        }
    }
}
