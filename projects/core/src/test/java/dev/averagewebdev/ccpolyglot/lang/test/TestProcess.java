// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.test;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.apis.tty.TtyHandle;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.Message;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;
import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

/**
 * A process of the test language: a virtual thread of its own, off the shared host (F4 of 19.5). It holds the
 * computer's {@link dev.averagewebdev.ccpolyglot.core.kernel.CpuPermit} while its program runs and gives it up while it
 * blocks, so the kernel's watchdog covers it as any process. What the kernel decides arrives here as state that every
 * call of the program's API checks: an ending signal or a kill end the program (its call throws {@link Ended}), a stop
 * holds it, a caught signal runs its handler, the watchdog's soft step makes the call throw.
 */
public final class TestProcess implements ProcessRuntime {
    /** Thrown into the program when its process ends (a signal, a kill). */
    static final class Ended extends RuntimeException {
        final Signal signal;

        Ended(Signal signal) {
            super(signal.name(), null, false, false);
            this.signal = signal;
        }
    }

    /** Thrown into the program by the watchdog's soft step. */
    public static final class Interrupted extends RuntimeException {
        Interrupted() {
            super("Too long without yielding", null, false, false);
        }
    }

    private final Kernel kernel;
    private final StartRequest request;
    private final TestPrograms.Program program;
    private final Thread thread;

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    // Guarded by the lock.
    private boolean started;
    private boolean ended;
    private boolean stopped;
    private boolean closing;
    private boolean interrupted;
    private @Nullable Signal terminating;
    private final ArrayDeque<Signal> caught = new ArrayDeque<>();
    private final Map<Signal, Runnable> handlers = new EnumMap<>(Signal.class);

    // Confined to the process's thread.
    private boolean holdsPermit;

    TestProcess(Kernel kernel, StartRequest request, TestPrograms.Program program) {
        this.kernel = kernel;
        this.request = request;
        this.program = program;
        thread = Thread.ofVirtual().name("cc-test-" + request.pid()).unstarted(this::run);
    }

    void start() {
        thread.start();
    }

    private void run() {
        var code = 0;
        Signal signal = null;
        try {
            acquire();
            signal = kernel.attach(request.pid(), this);
            if (signal == null) {
                locked(() -> started = true);
                code = program.run(this);
            }
        } catch (Ended e) {
            signal = e.signal;
        } catch (Interrupted e) {
            error(e.getMessage() + "\n");
            code = 1;
        } catch (Exception e) {
            error(request.program() + ": " + e + "\n");
            code = 1;
        } finally {
            release();
        }
        if (signal != null) code = signal.exitCode();
        kernel.exiting(request.pid());
        locked(() -> ended = true);
        kernel.exited(request.pid(), code, signal);
    }

    // ── The program's API ───────────────────────────────────────────────────────────

    public int pid() {
        return request.pid();
    }

    /** The command line ({@code argv[0]} as the parent gave it). */
    public List<String> argv() {
        return request.argv();
    }

    /** The arguments after the program ({@code argv} without its first two words, as bash runs programs). */
    public List<String> args() {
        var argv = request.argv();
        return argv.size() <= 2 ? List.of() : argv.subList(2, argv.size());
    }

    /** Wait for input: what can be read, or {@code null} at its end. */
    public @Nullable String read() {
        var pipe = input();
        if (pipe == null) return null;
        while (true) {
            checkpoint();
            var read = pipe.read();
            if (read.isEof()) return null;
            if (!read.isEmpty()) return read.data();
            var readable = new AtomicBoolean();
            if (pipe.await(() -> {
                readable.set(true);
                poke();
            })) {
                block(readable::get, Long.MAX_VALUE);
            }
        }
    }

    /** Read every line of the input until its end. */
    public String readAll() {
        var out = new StringBuilder();
        for (var text = read(); text != null; text = read()) out.append(text);
        return out.toString();
    }

    /** Write to stdout, waiting while its pipe is full; a pipe nobody reads any more ends the process (SIGPIPE). */
    public void write(String text) {
        checkpoint();
        var pipe = output(request.stdout(), false);
        if (pipe == null) return;
        while (pipe.isFull() && !pipe.isEnded()) {
            var drained = new AtomicBoolean();
            if (pipe.awaitDrain(() -> {
                drained.set(true);
                poke();
            })) {
                block(drained::get, Long.MAX_VALUE);
            }
        }
        if (!pipe.write(text) && pipe.isEnded()) {
            kernel.kill(request.pid(), Signal.SIGPIPE);
            checkpoint();
        }
    }

    /** Write to stderr (dropped when its pipe is full). */
    public void error(String text) {
        var pipe = output(request.stderr(), true);
        if (pipe != null) pipe.write(text);
    }

    public void sleep(long millis) {
        checkpoint();
        var until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        block(() -> System.nanoTime() - until >= 0, until);
    }

    /** Catch {@code signal}: {@code handler} runs instead of its default action, in a later call of the program. */
    public void onSignal(Signal signal, Runnable handler) {
        locked(() -> handlers.put(signal, handler));
        kernel.catchSignal(request.pid(), signal, true);
    }

    /** Wait for the next message of another process. */
    public Message receive() {
        var inbox = Objects.requireNonNull(kernel.inbox(request.pid()));
        checkpoint();
        var message = new Message[1];
        while (message[0] == null) block(() -> (message[0] = inbox.poll()) != null, Long.MAX_VALUE);
        return message[0];
    }

    public Kernel.Delivery send(int pid, ScriptValue data) {
        checkpoint();
        return kernel.send(request.pid(), pid, data);
    }

    // ── Blocking ────────────────────────────────────────────────────────────────────

    /**
     * Give the permit up and wait until {@code ready} (checked under the lock, after every change) or {@code until}
     * ({@link System#nanoTime()}); a signal, a stop or a kill reach the program meanwhile.
     */
    private void block(BooleanSupplier ready, long until) {
        release();
        lock.lock();
        try {
            while (!closing && terminating == null && !interrupted) {
                var left = until - System.nanoTime();
                if (!stopped && (!caught.isEmpty() || ready.getAsBoolean() || (until != Long.MAX_VALUE && left <= 0))) break;
                if (until == Long.MAX_VALUE || stopped) {
                    changed.await();
                } else {
                    changed.awaitNanos(left);
                }
            }
        } catch (InterruptedException e) {
            interrupted = true;
        } finally {
            lock.unlock();
        }
        acquire();
        checkpoint();
    }

    /** What the kernel decided reaches the program here: it ends, waits while stopped, runs caught signals' handlers. */
    private void checkpoint() {
        while (true) {
            Runnable handler = null;
            var wait = false;
            lock.lock();
            try {
                if (closing) throw new Ended(Signal.SIGKILL);
                if (terminating != null) throw new Ended(terminating);
                if (interrupted) {
                    interrupted = false;
                    Thread.interrupted();
                    throw new Interrupted();
                }
                if (stopped) {
                    wait = true;
                } else {
                    var signal = caught.poll();
                    if (signal == null) return;
                    handler = handlers.get(signal);
                }
            } finally {
                lock.unlock();
            }
            if (wait) {
                block(() -> true, Long.MAX_VALUE);
            } else if (handler != null) {
                handler.run();
            }
        }
    }

    private void poke() {
        locked(changed::signalAll);
    }

    private void acquire() {
        if (holdsPermit) return;
        while (true) {
            try {
                kernel.permit().acquire(request.pid());
                holdsPermit = true;
                return;
            } catch (InterruptedException e) {
                // A kill or the watchdog: what it means is checked once the process runs again.
                locked(() -> interrupted = !closing);
            }
        }
    }

    private void release() {
        if (!holdsPermit) return;
        holdsPermit = false;
        kernel.permit().release(request.pid());
    }

    private void locked(Runnable action) {
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }

    // ── Streams ─────────────────────────────────────────────────────────────────────

    private @Nullable Pipe input() {
        return switch (kernel.stream(request.pid(), request.stdin())) {
            case TtyHandle tty -> tty.tty().stdin();
            case PipeHandle pipe -> pipe.pipe();
            case null, default -> null;
        };
    }

    private @Nullable Pipe output(Stdio stdio, boolean error) {
        return switch (kernel.stream(request.pid(), stdio)) {
            case TtyHandle tty -> error ? tty.tty().stderr() : tty.tty().stdout();
            case PipeHandle pipe -> pipe.pipe();
            case null, default -> null;
        };
    }

    // ── ProcessRuntime ──────────────────────────────────────────────────────────────

    @Override
    public boolean terminate(Signal signal) {
        lock.lock();
        try {
            if (!started || ended) return false;
            if (terminating == null) terminating = signal;
            changed.signalAll();
            return true;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void stop() {
        locked(() -> {
            stopped = true;
            changed.signalAll();
        });
    }

    @Override
    public void resume() {
        locked(() -> {
            stopped = false;
            changed.signalAll();
        });
    }

    @Override
    public void signal(Signal signal) {
        locked(() -> {
            caught.add(signal);
            changed.signalAll();
        });
    }

    @Override
    public void interrupt() {
        locked(() -> {
            interrupted = true;
            changed.signalAll();
        });
        thread.interrupt();
    }

    @Override
    public boolean close() {
        lock.lock();
        try {
            closing = true;
            changed.signalAll();
            return started && !ended;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void wake(Notice notice) {
        poke();
    }
}
