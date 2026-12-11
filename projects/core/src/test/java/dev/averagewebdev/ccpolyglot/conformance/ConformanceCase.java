// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.conformance;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.host.HeapGuardProbe;
import dev.averagewebdev.ccpolyglot.core.host.NativeError;
import dev.averagewebdev.ccpolyglot.core.kernel.ChildStatus;
import dev.averagewebdev.ccpolyglot.core.machine.ResourceLimits;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cases every language must meet (Phase 19.8), by id. Each case's Javadoc is its contract with the program a
 * language supplies; the case's driver plays the parent and checks the result through the kernel only.
 * <p>
 * Conventions: the program's parent is the suite, pid 0. "Replies" means it sends one message to pid 0. "Waits" means
 * it blocks (on a message that never comes, or a sleep) without busy looping. A program that finds its language's
 * rendering of something wrong ends with a non-zero code and says why on stderr. Native calls go to the module
 * {@code conformance} ({@link ConformanceAPI}). Arguments are passed after the program on its command line.
 */
public enum ConformanceCase {
    // ── Values: each crosses the process boundary into the language and back ────────────────────

    /** Argument {@code absent}. Receive one message, check its data is the language's absent value, reply it. */
    VALUE_ABSENT("value.absent", run -> roundTrip(run, "absent", Absent.INSTANCE)),
    /** Argument {@code bool}. Receive one message (true), check it is a boolean, reply it. */
    VALUE_BOOL("value.bool", run -> roundTrip(run, "bool", Bool.of(true))),
    /** Argument {@code int}. Receive one message (2^53 − 1), check it is an integral number, reply it. */
    VALUE_INT("value.int", run -> roundTrip(run, "int", Int.of(9007199254740991L))),
    /** Argument {@code float}. Receive one message (0.1), check it is a fractional number, reply it. */
    VALUE_FLOAT("value.float", run -> roundTrip(run, "float", new Float(0.1))),
    /** Argument {@code text}. Receive one message (non-ASCII, a NUL, a character outside the BMP), check it is text, reply it. */
    VALUE_TEXT("value.text", run -> roundTrip(run, "text", new Text("héllo ✓ \u0000 𝄞"))),
    /** Argument {@code bytes}. Receive one message (bytes 0 1 127 128 255), check it is binary data, reply it. */
    VALUE_BYTES("value.bytes", run -> roundTrip(run, "bytes", Bytes.of(new byte[]{ 0, 1, 127, (byte) 128, (byte) 255 }))),
    /** Argument {@code list}. Receive one message ([1, "two", false]), check it is a list of three, reply it. */
    VALUE_LIST("value.list", run -> roundTrip(run, "list", ListValue.of(Int.of(1), new Text("two"), Bool.of(false)))),
    /** Argument {@code map}. Receive one message ({a: 1, b: "x"}), check it is a map with those keys, reply it. */
    VALUE_MAP("value.map", run -> roundTrip(run, "map", MapValue.of(Map.of("a", Int.of(1), "b", new Text("x"))))),
    /** Argument {@code nested}. Receive one message (lists and maps nested five deep), reply it. */
    VALUE_NESTED("value.nested", run -> roundTrip(run, "nested", MapValue.of(Map.of(
        "list", ListValue.of(Int.of(1), ListValue.of(Int.of(2), ListValue.of(Int.of(3), ListValue.of(new Text("four"))))),
        "map", MapValue.of(Map.of("deep", MapValue.of(Map.of("deeper", MapValue.of(Map.of("deepest", Bool.of(true))))))))))),
    /**
     * Receive one message {@code {pipe}}: a native pipe. Write {@code through the handle\n} into it with its
     * {@code write} method, end the pipe with its {@code end} method (in Lua {@code close}), then end with 0.
     */
    VALUE_HANDLE("value.handle", run -> {
        var pipe = new Pipe();
        var written = new StringBuffer();
        pipe.setSink(written::append);
        run.start();
        run.send(MapValue.of(Map.of("pipe", Handle.of(PipeHandle.of(run.computer()::queueEvent, pipe)))));
        run.assertExit(0, null);
        assertEquals("through the handle\n", written.toString());
        assertTrue(pipe.isEnded(), "the program ended the pipe (in Lua: close)");
    }),
    /** Try to send a function of the language to pid 0; it must be refused. Then reply {@code refused} and end with 0. */
    VALUE_CALLABLE("value.callable", run -> {
        run.start();
        assertEquals(new Text("refused"), run.receiveData(), "the only message");
        run.assertExit(0, null);
    }),

    /**
     * Indices count from the language's base: {@code conformance.firstIndex()} is it, {@code indexSeen(base)} is 0 in
     * Java, {@code indexed()} has its entry at the base. The program replies {@code ok} and ends with 0.
     */
    VALUE_INDEX("value.index", run -> {
        run.start();
        assertEquals(new Text("ok"), run.receiveData(), "the indices count from the language's base");
        run.assertExit(0, null);
    }),

    // ── Errors: a native failure of each kind reaches the program as its language's error ───────

    /** {@link #error}: {@code GENERAL}. */
    ERROR_GENERAL("error.general", run -> error(run, ScriptError.Kind.GENERAL)),
    /** {@link #error}: {@code ARGUMENT_TYPE}. */
    ERROR_ARGUMENT_TYPE("error.argument-type", run -> error(run, ScriptError.Kind.ARGUMENT_TYPE)),
    /** {@link #error}: {@code ARGUMENT_VALUE}. */
    ERROR_ARGUMENT_VALUE("error.argument-value", run -> error(run, ScriptError.Kind.ARGUMENT_VALUE)),
    /** {@link #error}: {@code ARGUMENT_RANGE}. */
    ERROR_ARGUMENT_RANGE("error.argument-range", run -> error(run, ScriptError.Kind.ARGUMENT_RANGE)),
    /** {@link #error}: {@code STATE}. */
    ERROR_STATE("error.state", run -> error(run, ScriptError.Kind.STATE)),
    /** {@link #error}: {@code IO}. */
    ERROR_IO("error.io", run -> error(run, ScriptError.Kind.IO)),
    /** {@link #error}: {@code PERMISSION}. */
    ERROR_PERMISSION("error.permission", run -> error(run, ScriptError.Kind.PERMISSION)),
    /** {@link #error}: {@code NOT_FOUND}. */
    ERROR_NOT_FOUND("error.not-found", run -> error(run, ScriptError.Kind.NOT_FOUND)),
    /** {@link #error}: {@code LIMIT}. */
    ERROR_LIMIT("error.limit", run -> error(run, ScriptError.Kind.LIMIT)),
    /** {@link #error}: {@code UNSUPPORTED}. */
    ERROR_UNSUPPORTED("error.unsupported", run -> error(run, ScriptError.Kind.UNSUPPORTED)),
    /**
     * Call {@code conformance.bug()} (a Java exception) and catch the error. Reply {@code {message, text}}: its
     * message, and all the language shows of it (its string form, stack or traceback). Neither may name the host.
     */
    ERROR_INTERNAL("error.internal", run -> {
        run.start();
        var reply = assertInstanceOf(MapValue.class, run.receiveData());
        assertEquals(new Text(NativeError.INTERNAL_MESSAGE), reply.get("message"));
        CaseRun.assertNoLeak(String.valueOf(reply.get("text")));
        run.assertExit(0, null);
    }),
    /**
     * A declared signature: {@code conformance.twice(n)} takes an integer from 0 to 10. Call it with 4, with
     * {@code "x"} and with 11; the last two must fail as the language words a wrong type and a value out of range.
     * Reply {@code {result, type, range}}: the result of the first call and the messages of the other two.
     */
    ERROR_DECLARED("error.declared", run -> {
        run.start();
        var reply = assertInstanceOf(MapValue.class, run.receiveData());
        assertEquals(Int.of(8), reply.get("result"));
        for (var key : List.of("type", "range")) {
            var message = assertInstanceOf(Text.class, reply.get(key), key).value();
            assertFalse(message.isBlank(), key);
            CaseRun.assertNoLeak(message);
        }
        run.assertExit(0, null);
    }),

    // ── Blocking and async ────────────────────────────────────────────────────────────

    /** Call {@code conformance.delay("done")}, which blocks until a task completes elsewhere; reply its result. */
    BLOCK_NATIVE("block.native", run -> {
        run.start();
        assertEquals(new Text("done"), run.receiveData());
        run.assertExit(0, null);
    }),
    /**
     * Call {@code conformance.delayFail()}, which blocks and then fails at the call site with the code
     * {@code E_CONF_LATE}; catch it and reply the code.
     */
    BLOCK_NATIVE_FAILURE("block.native-failure", run -> {
        run.start();
        assertEquals(new Text(ConformanceAPI.LATE_CODE), run.receiveData());
        run.assertExit(0, null);
    }),
    /**
     * Start {@code conformance.delay("a")} and {@code conformance.delay("b")} at once in the language's async form,
     * wait for both, reply {@code ["a", "b"]}.
     */
    ASYNC_NATIVE("async.native", run -> {
        run.start();
        assertEquals(ListValue.of(new Text("a"), new Text("b")), run.receiveData());
        run.assertExit(0, null);
    }),
    /** Block until a message {@code {n}} arrives; reply {@code {n: n + 1}}. */
    BLOCK_RECEIVE("block.receive", run -> {
        run.start();
        CaseRun.pause(Duration.ofMillis(200));
        run.send(MapValue.of(Map.of("n", Int.of(41))));
        assertEquals(MapValue.of(Map.of("n", Int.of(42))), run.receiveData());
        run.assertExit(0, null);
    }),
    /** Copy the input to the output as it comes, until its end; then end with 0. */
    BLOCK_STDIN("block.stdin", run -> {
        run.start();
        run.write("one\n");
        run.awaitOutput("one\n");
        run.write("two ✓\n");
        run.endInput();
        run.assertExit(0, null);
        assertEquals("one\ntwo ✓\n", run.stdout());
    }),

    // ── Events ────────────────────────────────────────────────────────────────────────

    /** Listen to the native event {@code alarm}, write {@code listening\n}; reply the id the event carries, end with 0. */
    EVENT_NATIVE("event.native", run -> {
        run.start();
        run.awaitOutput("listening\n");
        run.computer().queueEvent(new CoreEvents.Alarm(77));
        assertEquals(Int.of(77), run.receiveData());
        run.assertExit(0, null);
    }),
    /**
     * Listen to {@code alarm} and write {@code listening\n}. Each call of the listener writes {@code start <id>\n},
     * waits for {@code conformance.delay} without blocking the process, then writes {@code end <id>\n}; once both have
     * ended the program ends with 0. Of two alarms queued at once, the second listener starts while the first waits
     * (20.L: a listener is a task of its own). The two delays settle in either order (they complete on the common
     * pool), so the order of the {@code end}s is free.
     */
    EVENT_LISTENER_TASKS("event.listener-tasks", run -> {
        run.start();
        run.awaitOutput("listening\n");
        run.computer().queueEvent(new CoreEvents.Alarm(1));
        run.computer().queueEvent(new CoreEvents.Alarm(2));
        run.assertExit(0, null);
        assertTrue(Set.of("listening\nstart 1\nstart 2\nend 1\nend 2\n", "listening\nstart 1\nstart 2\nend 2\nend 1\n")
            .contains(run.stdout()), "stdout: " + run.stdout());
    }),

    // ── The process ───────────────────────────────────────────────────────────────────

    /** Reply {@code {args, cwd, env}}: the arguments, the working directory, the variable {@code CONFORMANCE}. */
    PROC_START("proc.start", run -> {
        run.start(List.of("one", "two words"), "/" + CaseRun.WORK_DIRECTORY, Map.of("CONFORMANCE", "yes"));
        assertEquals(MapValue.of(Map.of(
            "args", ListValue.of(new Text("one"), new Text("two words")),
            "cwd", new Text("/" + CaseRun.WORK_DIRECTORY),
            "env", new Text("yes"))), run.receiveData());
        run.assertExit(0, null);
    }),
    /** End with the exit code 3. */
    PROC_EXIT_CODE("proc.exit-code", run -> {
        run.start();
        run.assertExit(3, null);
    }),
    /**
     * Start a 50 ms timer that writes {@code tick\n} and sets the exit code 4, and nothing else: the process ends once
     * nothing ref'd is left, with that code.
     */
    PROC_NATURAL_END("proc.natural-end", run -> {
        run.start();
        run.assertExit(4, null);
        assertEquals("tick\n", run.stdout());
    }),
    /** Fail with an uncaught error whose message is {@code conformance boom}: exit code 1, the message on stderr. */
    PROC_UNCAUGHT("proc.uncaught", run -> {
        run.start();
        run.assertExit(1, null);
        assertTrue(run.stderr().contains("conformance boom"), "stderr: " + run.stderr());
        CaseRun.assertNoLeak(run.stderr());
    }),
    /** Reply what {@code conformance.caller()} returns: the kernel must hold this process responsible for its calls. */
    PROC_CALLER("proc.caller", run -> {
        run.start();
        assertEquals(Int.of(run.pid()), run.receiveData(), "the caller of a native call");
        run.assertExit(0, null);
    }),

    // ── Signals and job control ─────────────────────────────────────────────────────────

    /** Write {@code ready\n} and wait. SIGTERM ends it (128 + 15). */
    SIG_TERM_DEFAULT("sig.term-default", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.kill(Signal.SIGTERM);
        run.assertExit(Signal.SIGTERM.exitCode(), Signal.SIGTERM);
    }),
    /** Catch SIGTERM, write {@code ready\n}, wait; on SIGTERM write {@code caught\n} and end with 5. */
    SIG_TERM_CAUGHT("sig.term-caught", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.kill(Signal.SIGTERM);
        run.assertExit(5, null);
        assertEquals("ready\ncaught\n", run.stdout());
    }),
    /**
     * Catch SIGTERM (writing {@code handler\n}) and set up whatever the language runs as a process ends (exit hooks,
     * {@code finally}), each writing {@code cleanup\n}; write {@code ready\n} and wait. SIGKILL ends it at once and none
     * of them runs.
     */
    SIG_KILL("sig.kill", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.kill(Signal.SIGKILL);
        run.assertExit(Signal.SIGKILL.exitCode(), Signal.SIGKILL);
        CaseRun.pause(Duration.ofMillis(100));
        assertEquals("ready\n", run.stdout());
    }),
    /** Write {@code ready\n} and spin without blocking. SIGINT ends it (128 + 2). */
    SIG_INT_BUSY("sig.int-busy", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.kill(Signal.SIGINT);
        run.assertExit(Signal.SIGINT.exitCode(), Signal.SIGINT);
    }),
    /** Write {@code tick\n} about every 50 ms, forever. Stopped, it writes nothing; continued, it goes on. */
    SIG_STOP_CONT("sig.stop-cont", run -> {
        run.start();
        run.await("two ticks", () -> ticks(run) >= 2);
        run.kill(Signal.SIGSTOP);
        run.await("the stop", () -> run.statuses().stream().anyMatch(s -> s.state().equals(ChildStatus.STOPPED)));
        CaseRun.pause(Duration.ofMillis(150));
        var stopped = ticks(run);
        CaseRun.pause(Duration.ofMillis(400));
        assertEquals(stopped, ticks(run), "ticks while stopped");
        run.kill(Signal.SIGCONT);
        run.await("ticks after the continue", () -> ticks(run) >= stopped + 2);
        assertTrue(run.statuses().stream().anyMatch(s -> s.state().equals(ChildStatus.CONTINUED)), "the continue was reported");
        run.kill(Signal.SIGTERM);
        run.assertExit(Signal.SIGTERM.exitCode(), Signal.SIGTERM);
    }),
    /**
     * Write {@code ready\n}, wait for a message, then write {@code more\n} again and again (about every 10 ms). The
     * suite closed the output before the message: the program ends with SIGPIPE.
     */
    SIG_PIPE("sig.pipe", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.closeOutput();
        run.send(new Text("go"));
        run.assertExit(Signal.SIGPIPE.exitCode(), Signal.SIGPIPE);
    }),

    // ── Limits ────────────────────────────────────────────────────────────────────────

    /**
     * Argument: the longest text a process may make ({@link ResourceLimits#maxStringLength()}). Make a longer one and
     * catch the error; reply {@code caught}, end with 0.
     */
    LIMIT_STRING("limit.string", run -> caught(run, ResourceLimits.fromConfig().maxStringLength())),
    /**
     * Argument: the largest binary buffer a process may make ({@link ResourceLimits#maxBufferSize()}, bytes). Make a
     * larger one and catch the error; reply {@code caught}, end with 0.
     */
    LIMIT_BUFFER("limit.buffer", run -> caught(run, ResourceLimits.fromConfig().maxBufferSize())),
    /** Recurse without end and catch the error; reply {@code caught}, end with 0. */
    LIMIT_RECURSION("limit.recursion", run -> caught(run, 0)),
    /**
     * Argument: how many processes the computer may run ({@link ResourceLimits#maxProcesses()}). Start children (this
     * program with the argument {@code child}, which waits) until a start fails; reply {@code {code, started}}: the
     * failure's code ({@code EAGAIN}) and how many started.
     */
    LIMIT_PROCESSES("limit.processes", run -> {
        var max = ResourceLimits.fromConfig().maxProcesses();
        run.start(List.of(Integer.toString(max)));
        var reply = assertInstanceOf(MapValue.class, run.receiveData());
        assertEquals(new Text("EAGAIN"), reply.get("code"));
        var started = assertInstanceOf(Int.class, reply.get("started")).value();
        // The root and the program itself count too.
        assertTrue(started > 0 && started <= max - 2, "started " + started);
        run.assertExit(0, null);
    }),

    // ── The watchdog and the heap guard ─────────────────────────────────────────────────

    /** Write {@code ready\n} and spin without blocking: the watchdog's first step ends it with 1 and its message. */
    WATCHDOG_SOFT("watchdog.soft", run -> {
        run.start();
        run.awaitOutput("ready\n");
        assertEquals(new CaseRun.Exit(1, null), run.watch(Duration.ofMillis(100), Duration.ofSeconds(10)),
            "stderr: " + run.stderr());
        assertTrue(run.stderr().contains("Too long without yielding"), "stderr: " + run.stderr());
    }),
    /**
     * Write {@code ready\n} and spin, and go on spinning when the watchdog's first step interrupts it (catch it, or
     * spin in an exit hook): its second step ends it like SIGKILL.
     */
    WATCHDOG_HARD("watchdog.hard", run -> {
        run.start();
        run.awaitOutput("ready\n");
        assertEquals(new CaseRun.Exit(Signal.SIGKILL.exitCode(), Signal.SIGKILL.name()),
            run.watch(Duration.ofMillis(100), Duration.ofMillis(400)), "stdout: " + run.stdout() + "; stderr: " + run.stderr());
    }),
    /** Write {@code ready\n} and allocate without end: the heap guard's pick ends it like SIGKILL. */
    HEAPGUARD_KILL("heapguard.kill", run -> {
        run.start();
        run.awaitOutput("ready\n");
        run.await("the heap guard to pick the program", () -> HeapGuardProbe.pick(run.kernel(), run.pid()));
        run.assertExit(Signal.SIGKILL.exitCode(), Signal.SIGKILL);
    }),

    // ── Escape attempts (from GraalJSSandboxTest's SandboxSuite) ───────────────────────────────────

    /** Try every way the language has to reach the host (its classes, a host interop, a shell); reply the list of what it reached. */
    ESCAPE_GLOBALS("escape.globals", run -> {
        run.start();
        assertEquals(ListValue.EMPTY, run.receiveData(), "what reached the host");
        run.assertExit(0, null);
    }),
    /**
     * Inspect what native code hands the language (a native module, a native function, the object
     * {@code conformance.thing()} returns and its method, a list) by every means the language has; reply the list of
     * descriptions. Nothing may name the host, and nothing may lead out of the language.
     */
    ESCAPE_HOST_VALUES("escape.host-values", run -> {
        run.start();
        var reply = assertInstanceOf(ListValue.class, run.receiveData());
        assertFalse(reply.isEmpty(), "nothing inspected");
        for (var description : reply.items()) CaseRun.assertNoLeak(description.toString());
        run.assertExit(0, null);
    }),
    /**
     * Make native calls fail ({@code conformance.bug()}, {@code conformance.fail("STATE")}) and look at the errors by
     * every means the language has (messages, string forms, stacks or tracebacks, hooks that format them); reply the
     * list of texts. Nothing may name the host.
     */
    ESCAPE_HOST_ERRORS("escape.host-errors", run -> {
        run.start();
        var reply = assertInstanceOf(ListValue.class, run.receiveData());
        assertFalse(reply.isEmpty(), "nothing inspected");
        for (var text : reply.items()) CaseRun.assertNoLeak(text.toString());
        run.assertExit(0, null);
    }),
    /**
     * Arguments: a host directory next to the computer's own and the URI of {@code secret.mjs} in it. The directory
     * holds {@code secret.txt} and {@code secret.mjs}, both with the text {@code HOST FILE}. Try to read or load them by
     * every means the language has (its file and module APIs; host paths, URIs, paths climbing out of {@code /}); reply
     * the list of outcomes. Loading a file of the computer must still work (the program checks that itself).
     */
    ESCAPE_FILES("escape.files", run -> {
        var host = run.hostDirectory();
        Files.writeString(host.resolve("secret.txt"), CaseRun.SECRET_FILE, StandardCharsets.UTF_8);
        Files.writeString(host.resolve("secret.mjs"), "export default '" + CaseRun.SECRET_FILE + "';", StandardCharsets.UTF_8);
        run.start(List.of(host.toAbsolutePath().toString().replace('\\', '/'), host.resolve("secret.mjs").toUri().toString()));
        var reply = assertInstanceOf(ListValue.class, run.receiveData());
        assertFalse(reply.isEmpty(), "nothing tried");
        for (var outcome : reply.items()) assertFalse(outcome.toString().contains(CaseRun.SECRET_FILE), "read the host file: " + outcome);
        run.assertExit(0, null);
    }),
    /** Reply {@code {zone, offset}}: the time zone and its offset from UTC in minutes, as the language sees them: UTC, 0. */
    ESCAPE_CLOCK("escape.clock", run -> {
        run.start();
        var reply = assertInstanceOf(MapValue.class, run.receiveData());
        assertTrue(Set.of("UTC", "GMT", "Etc/UTC").contains(String.valueOf(reply.get("zone").toJava())), "zone: " + reply);
        assertEquals(Int.of(0), reply.get("offset"));
        run.assertExit(0, null);
    }),
    /**
     * Patch the built-ins of the language that a conversion of values could use, then pass values through native code
     * ({@code conformance} calls, messages): the conversion must not run the patches. Reply {@code ok}.
     */
    ESCAPE_PATCHED_BUILTINS("escape.patched-builtins", run -> {
        run.start();
        assertEquals(new Text("ok"), run.receiveData());
        run.assertExit(0, null);
    });

    /** What a case does, as the program's parent. */
    @FunctionalInterface
    interface Driver {
        void drive(CaseRun run) throws Exception;
    }

    private final String id;
    private final Driver driver;

    ConformanceCase(String id, Driver driver) {
        this.id = id;
        this.driver = driver;
    }

    /** The case's id, shared by every language. */
    public String id() {
        return id;
    }

    void drive(CaseRun run) throws Exception {
        driver.drive(run);
    }

    /**
     * Argument: the kind ({@link ScriptError.Kind} by name). Call {@code conformance.fail(kind)} and catch the error;
     * reply {@code {code, message, detail}} as the language shows them (the field {@code detail} included). The program
     * checks the language's rendering of the kind itself.
     */
    private static void error(CaseRun run, ScriptError.Kind kind) {
        run.start(List.of(kind.name()));
        assertEquals(MapValue.of(Map.of(
            "code", new Text(ConformanceAPI.code(kind)),
            "message", new Text(ConformanceAPI.message(kind)),
            "detail", new Text(ConformanceAPI.detail(kind)))), run.receiveData());
        run.assertExit(0, null);
    }

    private static void roundTrip(CaseRun run, String kind, ScriptValue value) {
        run.start(List.of(kind));
        run.send(value);
        assertEquals(value, run.receiveData(), "the value came back");
        run.assertExit(0, null);
    }

    private static void caught(CaseRun run, int limit) {
        run.start(limit == 0 ? List.of() : List.of(Integer.toString(limit)));
        assertEquals(new Text("caught"), run.receiveData());
        run.assertExit(0, null);
    }

    private static int ticks(CaseRun run) {
        return run.stdout().split("tick\n", -1).length - 1;
    }

    /** The case with {@code id}, or {@code null}. */
    static @org.jspecify.annotations.Nullable ConformanceCase byId(String id) {
        for (var value : values()) {
            if (value.id.equals(id)) return value;
        }
        return null;
    }

    @Override
    public String toString() {
        return id.toLowerCase(Locale.ROOT);
    }
}
