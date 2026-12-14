// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.conformance;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.computer.Computer;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.core.filesystem.WritableFileMount;
import dev.averagewebdev.ccpolyglot.core.kernel.ChildStatus;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.KernelProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Message;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.kernel.Watchdog;
import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * One case of one language: a computer of its own, whose root process does nothing but stay alive, and the case's
 * program started as the root's child. The suite plays the parent: it drives the program only through the kernel
 * (streams it owns, messages, signals, the exit status), so nothing here knows a language.
 */
public final class CaseRun implements AutoCloseable {
    /** How long a wait of the suite may take before the case fails. */
    static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final int TICK_MS = 50;
    /** How long {@link #close()} waits for the computer to turn off. */
    private static final Duration SHUTDOWN = Duration.ofSeconds(2);
    /** How often the suite looks at what it waits for. */
    private static final long POLL_MS = 5;
    /** A directory of the computer to run in ({@code proc.start}). */
    static final String WORK_DIRECTORY = "work";
    /** What the host files next to the computer's own hold ({@code escape.files}). */
    static final String SECRET_FILE = "HOST FILE";

    /**
     * The root process: it ends the boot (so the watchdog treats its children as programs) and stays alive. The
     * firmware boots it as the init of the test boot target, so it is in the main language (JS), whatever the case's.
     */
    private static final String ROOT = """
        'use strict';
        require('internal/kernel').endBoot();
        require('internal/loop').handle();
        """;

    /** Anything that names host classes, packages or object identities. */
    static final Pattern LEAK = Pattern.compile(
        "java\\.|javax\\.|jdk\\.|sun\\.|org\\.graalvm|com\\.oracle|averagewebdev|ccpolyglot|Lambda|Proxy(Object|Executable)|"
            + "HostObject|HostFunction|HostCall|<java>|@[0-9a-f]{5,}|\\.java:");

    /** What the program's process ended with. */
    public record Exit(int code, @Nullable String signal) {
    }

    private final Path directory;
    private final Path root;
    private final MainThread mainThread;
    private final ComputerContext context;
    private final Computer computer;
    private final Thread ticker;
    private volatile boolean running = true;

    private final Pipe stdin = new Pipe();
    private final Pipe stdout = new Pipe();
    private final Pipe stderr = new Pipe();
    private final StringBuffer out = new StringBuffer();
    private final StringBuffer err = new StringBuffer();
    private final List<ChildStatus> statuses = new ArrayList<>();
    private final String program;
    private int pid = -1;
    private @Nullable Exit exit;

    /**
     * @param files   The language's files, by their path below {@link ConformanceSuite#DIRECTORY}.
     * @param program The case's program among them.
     */
    public CaseRun(Map<String, byte[]> files, String program) throws IOException {
        this.program = program;
        directory = Files.createTempDirectory("cc-polyglot-conformance");
        root = Files.createDirectories(directory.resolve("computer"));
        for (var file : files.entrySet()) {
            var path = root.resolve(ConformanceSuite.DIRECTORY).resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.write(path, file.getValue());
        }
        Files.createDirectories(root.resolve(WORK_DIRECTORY));

        mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var environment = new BasicEnvironment(new WritableFileMount(root.toFile(), 10_000_000));
        context = ComputerContext.builder(environment).mainThreadScheduler(mainThread)
            .machineFactory(ComputerBootstrap.factory())
            .bootTarget(ComputerBootstrap.TEST_TARGET).defaultOs(ComputerBootstrap.TEST_TARGET.id()).build();
        computer = new Computer(context, environment, new Terminal(51, 19, true), 0);
        computer.addApi(new ConformanceAPI(computer));
        computer.addApi(ComputerBootstrap.testRom(computer, ROOT));

        stdout.setSink(out::append);
        stderr.setSink(err::append);

        computer.turnOn();
        ticker = Thread.ofPlatform().daemon().name("conformance-ticker").start(this::tick);
    }

    private void tick() {
        while (running) {
            var start = System.nanoTime();
            computer.tick();
            mainThread.tick();
            var left = TICK_MS - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            if (left > 0) {
                try {
                    Thread.sleep(left);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
    }

    /** The host directory next to the computer's own (which is {@code computer} in it). */
    public Path hostDirectory() {
        return directory;
    }

    public Kernel kernel() {
        return Objects.requireNonNull(computer.getAPIEnvironment().kernel(), "the computer has no kernel");
    }

    public Computer computer() {
        return computer;
    }

    /** Wait until the computer's root has booted. */
    public void awaitBoot() {
        await("the computer to boot", () -> {
            var kernel = computer.getAPIEnvironment().kernel();
            return kernel != null && kernel.machine() != null && !kernel.bootingAt(System.nanoTime());
        });
    }

    public void start() {
        start(List.of());
    }

    public void start(List<String> args) {
        start(args, "/", Map.of());
    }

    /** Start the case's program as the root's child, with the suite's pipes as its streams. */
    public void start(List<String> args, String cwd, Map<String, String> environment) {
        awaitBoot();
        var kernel = kernel();
        var path = "/" + ConformanceSuite.DIRECTORY + "/" + program;
        var argv = new ArrayList<String>();
        argv.add("conformance");
        argv.add(path);
        argv.addAll(args);
        pid = kernel.spawn(Kernel.ROOT, new Kernel.Spawn(argv, cwd, false, null, true, null, null));

        var streams = new HashMap<Stdio, Object>();
        var stdinHandle = pipe(stdin, streams);
        var stdoutHandle = pipe(stdout, streams);
        var stderrHandle = pipe(stderr, streams);
        try {
            kernel.start(pid, new Kernel.Exec(path, null, null, environment, stdinHandle, stdoutHandle, stderrHandle,
                Absent.INSTANCE, streams));
        } catch (Exception e) {
            throw new AssertionError("Starting " + path + " failed", e);
        }
    }

    private Stdio pipe(Pipe pipe, Map<Stdio, Object> streams) {
        var stdio = new Stdio.Pipe(pipe.id());
        streams.put(stdio, PipeHandle.of(computer::queueEvent, pipe));
        return stdio;
    }

    public int pid() {
        return pid;
    }

    // ── Streams ─────────────────────────────────────────────────────────────────────

    public String stdout() {
        return out.toString();
    }

    public String stderr() {
        return err.toString();
    }

    public void write(String text) {
        assertTrue(stdin.write(text), "the program's input took the text");
    }

    public void endInput() {
        stdin.end();
    }

    /** Close the program's output: whatever it writes from now on goes nowhere (a reader that went away). */
    public void closeOutput() {
        stdout.end();
    }

    public void awaitOutput(String text) {
        await("\"" + text.strip() + "\" on stdout", () -> stdout().contains(text));
    }

    // ── Messages ────────────────────────────────────────────────────────────────────

    /** Send {@code data} to the program, as its parent. */
    public void send(ScriptValue data) {
        assertEquals(Kernel.Delivery.SENT, kernel().send(Kernel.ROOT, pid, data), "the message was delivered");
    }

    /** The next message the program sent its parent. */
    public Message receive() {
        var inbox = Objects.requireNonNull(kernel().inbox(Kernel.ROOT));
        var message = new Message[1];
        await("a message from the program", () -> (message[0] = inbox.poll()) != null);
        return message[0];
    }

    /** The next message's data, which must come from the program. */
    public ScriptValue receiveData() {
        var message = receive();
        assertEquals(pid, message.from(), "the sender");
        return message.data();
    }

    // ── Signals and the exit ────────────────────────────────────────────────────────

    public void kill(Signal signal) {
        assertTrue(kernel().kill(pid, signal), "the kernel took " + signal);
    }

    public @Nullable KernelProcess process() {
        return kernel().process(pid);
    }

    /** The changes of the program's state its parent learnt so far ({@link ChildStatus}). */
    public List<ChildStatus> statuses() {
        collectStatuses();
        synchronized (statuses) {
            return List.copyOf(statuses);
        }
    }

    private void collectStatuses() {
        var taken = kernel().reap(Kernel.ROOT);
        synchronized (statuses) {
            for (var status : taken) {
                if (status.pid() != pid) continue;
                statuses.add(status);
                if (status.exited()) exit = new Exit(status.code(), status.signal());
            }
        }
    }

    /** Wait for the program to end. */
    public Exit awaitExit() {
        await("the program to end", () -> {
            collectStatuses();
            return exit != null;
        });
        return Objects.requireNonNull(exit);
    }

    /** Wait for the program to end with {@code code} (and, for an ending signal, {@code signal}). */
    public void assertExit(int code, @Nullable Signal signal) {
        var ended = awaitExit();
        assertEquals(new Exit(code, signal == null ? null : signal.name()), ended,
            "how the program ended; stdout: " + stdout() + "; stderr: " + stderr());
    }

    /**
     * Run a watchdog of the kernel with the given steps over the program until it ended (the computer's own has the
     * real budget of seconds).
     */
    public Exit watch(Duration soft, Duration hard) {
        var watchdog = new Watchdog(kernel(), soft.toNanos(), hard.toNanos());
        await("the watchdog to end the program", () -> {
            watchdog.check(System.nanoTime());
            collectStatuses();
            return exit != null;
        });
        return Objects.requireNonNull(exit);
    }

    // ── Waiting ─────────────────────────────────────────────────────────────────────

    public void await(String what, BooleanSupplier condition) {
        var deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                fail("Timed out waiting for " + what + "; stdout: " + stdout() + "; stderr: " + stderr());
            }
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    /** Let {@code duration} pass. */
    public static void pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    /** {@code text} names nothing of the host. */
    public static void assertNoLeak(String text) {
        var matcher = LEAK.matcher(text);
        if (matcher.find()) fail("leaks \"" + matcher.group() + "\": " + text);
        assertTrue(!text.contains(ConformanceAPI.SECRET), "leaks the Java message: " + text);
    }

    @Override
    public void close() {
        computer.shutdown();
        try {
            var deadline = System.nanoTime() + SHUTDOWN.toNanos();
            while (computer.isOn() && System.nanoTime() < deadline) Thread.sleep(POLL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        running = false;
        IllegalStateException notStopped = null;
        try {
            ticker.join(TimeUnit.SECONDS.toMillis(5));
            context.ensureClosed(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IllegalStateException e) {
            notStopped = e;
        }
        try (var files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // A computer that did not stop fails the case. A case that failed already keeps its own failure first: the
        // try-with-resources adds this one to it.
        if (notStopped != null) throw notStopped;
    }
}
