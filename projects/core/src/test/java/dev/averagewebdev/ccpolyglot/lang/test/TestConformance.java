// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.test;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.conformance.ConformanceCase;
import dev.averagewebdev.ccpolyglot.conformance.ConformanceLanguage;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The test language's programs for the conformance suite: Java lambdas ({@link TestPrograms}) by case. */
public final class TestConformance implements ConformanceLanguage {
    private static final String NO_FUNCTIONS = "the test language has no functions of its own: its programs are Java";
    private static final String NO_EVENTS = "native events reach only the shared host's processes (F5 of 19.5), "
        + "and blocking native calls wait for one";
    private static final String NO_GUEST = "the test language has no guest values or guest stack to limit: its programs are Java";
    private static final String NO_SANDBOX = "the test language's programs are Java code of the tests: there is no sandbox to escape";

    private static final Map<String, TestPrograms.Program> PROGRAMS = new HashMap<>();
    private static final Map<ConformanceCase, Answer> ANSWERS = new HashMap<>();

    static {
        program("value.test", TestConformance::value,
            ConformanceCase.VALUE_ABSENT, ConformanceCase.VALUE_BOOL, ConformanceCase.VALUE_INT, ConformanceCase.VALUE_FLOAT,
            ConformanceCase.VALUE_TEXT, ConformanceCase.VALUE_BYTES, ConformanceCase.VALUE_LIST, ConformanceCase.VALUE_MAP,
            ConformanceCase.VALUE_NESTED);
        program("value.handle.test", self -> {
            var pipe = (Handle) ((MapValue) self.receive().data()).get("pipe");
            self.call(java.util.Objects.requireNonNull(pipe), "write", new Text("through the handle\n"));
            self.call(pipe, "end");
            return 0;
        }, ConformanceCase.VALUE_HANDLE);
        notApplicable(NO_FUNCTIONS, ConformanceCase.VALUE_CALLABLE);
        // The test language counts from 0, as Java does.
        program("value.index.test", self -> {
            if (!Int.of(0).equals(self.call("conformance", "firstIndex"))) return fail(self, "firstIndex is not 0");
            if (!Int.of(0).equals(self.call("conformance", "indexSeen", Int.of(0)))) return fail(self, "index 0 did not arrive as 0");
            if (!(self.call("conformance", "indexed") instanceof KeyedValue map) || !new Text("a").equals(map.get(Int.of(0)))) {
                return fail(self, "indexed() has no entry at 0");
            }
            reply(self, new Text("ok"));
            return 0;
        }, ConformanceCase.VALUE_INDEX);

        program("error.test", self -> {
            var kind = self.args().getFirst();
            try {
                self.call("conformance", "fail", new Text(kind));
                return fail(self, "the call did not fail");
            } catch (TestProcess.Failure e) {
                if (!e.error().kind().name().equals(kind)) return fail(self, "the kind is " + e.error().kind());
                var error = e.error();
                reply(self, MapValue.of(Map.of(
                    "code", new Text(String.valueOf(error.code())), "message", new Text(error.message()),
                    "detail", java.util.Objects.requireNonNull(error.fields().get("detail")))));
                return 0;
            }
        }, ConformanceCase.ERROR_GENERAL, ConformanceCase.ERROR_ARGUMENT_TYPE, ConformanceCase.ERROR_ARGUMENT_VALUE,
            ConformanceCase.ERROR_ARGUMENT_RANGE, ConformanceCase.ERROR_STATE, ConformanceCase.ERROR_IO,
            ConformanceCase.ERROR_PERMISSION, ConformanceCase.ERROR_NOT_FOUND, ConformanceCase.ERROR_LIMIT,
            ConformanceCase.ERROR_UNSUPPORTED);
        program("error.internal.test", self -> {
            try {
                self.call("conformance", "bug");
                return fail(self, "the call did not fail");
            } catch (TestProcess.Failure e) {
                reply(self, MapValue.of(Map.of("message", new Text(e.getMessage()),
                    "text", new Text(e + " " + e.error().fields()))));
                return 0;
            }
        }, ConformanceCase.ERROR_INTERNAL);
        program("error.declared.test", self -> {
            var result = self.call("conformance", "twice", Int.of(4));
            var type = failure(self, "ARGUMENT_TYPE", new Text("x"));
            var range = failure(self, "ARGUMENT_RANGE", Int.of(11));
            if (type == null || range == null) return 1;
            reply(self, MapValue.of(Map.of("result", result, "type", new Text(type), "range", new Text(range))));
            return 0;
        }, ConformanceCase.ERROR_DECLARED);

        notApplicable(NO_EVENTS, ConformanceCase.BLOCK_NATIVE, ConformanceCase.BLOCK_NATIVE_FAILURE,
            ConformanceCase.ASYNC_NATIVE, ConformanceCase.EVENT_NATIVE, ConformanceCase.EVENT_LISTENER_TASKS,
            ConformanceCase.PROC_NATURAL_END);
        program("block.receive.test", self -> {
            var n = ((MapValue) self.receive().data()).getLong("n");
            reply(self, MapValue.of(Map.of("n", Int.of(n + 1))));
            return 0;
        }, ConformanceCase.BLOCK_RECEIVE);
        program("block.stdin.test", self -> {
            for (var text = self.read(); text != null; text = self.read()) self.write(text);
            return 0;
        }, ConformanceCase.BLOCK_STDIN);

        program("proc.start.test", self -> {
            var args = new ArrayList<ScriptValue>();
            for (var arg : self.args()) args.add(new Text(arg));
            var env = self.environment().get("CONFORMANCE");
            reply(self, MapValue.of(Map.of("args", ListValue.of(args), "cwd", new Text(self.cwd()),
                "env", env == null ? Absent.INSTANCE : new Text(env))));
            return 0;
        }, ConformanceCase.PROC_START);
        program("proc.exit-code.test", self -> 3, ConformanceCase.PROC_EXIT_CODE);
        program("proc.uncaught.test", self -> {
            throw new IllegalStateException("conformance boom");
        }, ConformanceCase.PROC_UNCAUGHT);
        program("proc.caller.test", self -> {
            reply(self, self.call("conformance", "caller"));
            return 0;
        }, ConformanceCase.PROC_CALLER);

        program("sig.term-default.test", self -> {
            self.write("ready\n");
            while (true) self.sleep(1000);
        }, ConformanceCase.SIG_TERM_DEFAULT);
        program("sig.term-caught.test", self -> {
            var caught = new AtomicBoolean();
            self.onSignal(Signal.SIGTERM, () -> caught.set(true));
            self.write("ready\n");
            while (!caught.get()) self.sleep(20);
            self.write("caught\n");
            return 5;
        }, ConformanceCase.SIG_TERM_CAUGHT);
        program("sig.kill.test", self -> {
            self.onSignal(Signal.SIGTERM, () -> self.write("handler\n"));
            self.write("ready\n");
            try {
                while (true) self.sleep(1000);
            } finally {
                self.write("cleanup\n");
            }
        }, ConformanceCase.SIG_KILL);
        program("sig.int-busy.test", self -> {
            self.write("ready\n");
            while (true) self.poll();
        }, ConformanceCase.SIG_INT_BUSY);
        program("sig.stop-cont.test", self -> {
            while (true) {
                self.write("tick\n");
                self.sleep(50);
            }
        }, ConformanceCase.SIG_STOP_CONT);
        program("sig.pipe.test", self -> {
            self.write("ready\n");
            self.receive();
            while (true) {
                self.write("more\n");
                self.sleep(10);
            }
        }, ConformanceCase.SIG_PIPE);

        notApplicable(NO_GUEST, ConformanceCase.LIMIT_STRING, ConformanceCase.LIMIT_BUFFER, ConformanceCase.LIMIT_RECURSION);
        notApplicable("the test language's minimal binding cannot start processes", ConformanceCase.LIMIT_PROCESSES);

        program("watchdog.soft.test", self -> {
            self.write("ready\n");
            while (true) self.poll();
        }, ConformanceCase.WATCHDOG_SOFT);
        program("watchdog.hard.test", self -> {
            self.write("ready\n");
            while (true) {
                try {
                    while (true) self.poll();
                } catch (TestProcess.Interrupted e) {
                    // Go on spinning: the watchdog's second step must end it.
                }
            }
        }, ConformanceCase.WATCHDOG_HARD);
        notApplicable("the heap guard watches the shared host's process threads only, and the test language runs off "
            + "the host (decided for 19.8; see Left ready for Phase 20)", ConformanceCase.HEAPGUARD_KILL);

        notApplicable(NO_SANDBOX, ConformanceCase.ESCAPE_GLOBALS, ConformanceCase.ESCAPE_HOST_VALUES,
            ConformanceCase.ESCAPE_FILES, ConformanceCase.ESCAPE_CLOCK, ConformanceCase.ESCAPE_PATCHED_BUILTINS);
        program("escape.host-errors.test", self -> {
            var texts = new ArrayList<ScriptValue>();
            for (var call : List.of(List.of("bug"), List.of("fail", "STATE"))) {
                try {
                    if (call.size() == 1) {
                        self.call("conformance", call.getFirst());
                    } else {
                        self.call("conformance", call.getFirst(), new Text(call.get(1)));
                    }
                    return fail(self, "the call did not fail");
                } catch (TestProcess.Failure e) {
                    texts.add(new Text(e.getMessage()));
                    texts.add(new Text(e.toString()));
                    texts.add(new Text(String.valueOf(e.error().code())));
                    texts.add(new Text(e.error().fields().toString()));
                }
            }
            reply(self, ListValue.of(texts));
            return 0;
        }, ConformanceCase.ESCAPE_HOST_ERRORS);
    }

    private static void program(String file, TestPrograms.Program program, ConformanceCase... cases) {
        PROGRAMS.put(file, program);
        for (var conformanceCase : cases) {
            if (ANSWERS.put(conformanceCase, new Program(file)) != null) throw new IllegalStateException("Twice: " + conformanceCase);
        }
    }

    private static void notApplicable(String reason, ConformanceCase... cases) {
        for (var conformanceCase : cases) {
            if (ANSWERS.put(conformanceCase, new NotApplicable(reason)) != null) throw new IllegalStateException("Twice: " + conformanceCase);
        }
    }

    private static int value(TestProcess self) {
        var kind = self.args().getFirst();
        var data = self.receive().data();
        var expected = switch (kind) {
            case "absent" -> data instanceof Absent;
            case "bool" -> data instanceof Bool;
            case "int" -> data instanceof Int;
            case "float" -> data instanceof Float;
            case "text" -> data instanceof Text;
            case "bytes" -> data instanceof Bytes;
            case "list" -> data instanceof ListValue list && list.size() == 3;
            case "map", "nested" -> data instanceof MapValue;
            default -> false;
        };
        if (!expected) return fail(self, kind + " arrived as " + data.type());
        reply(self, data);
        return 0;
    }

    /** Call {@code conformance.twice(argument)}, which must fail with {@code kind}: its message, or {@code null}. */
    private static @Nullable String failure(TestProcess self, String kind, ScriptValue argument) {
        try {
            self.call("conformance", "twice", argument);
            fail(self, "twice(" + argument + ") did not fail");
            return null;
        } catch (TestProcess.Failure e) {
            if (e.error().kind().name().equals(kind)) return e.getMessage();
            fail(self, "twice(" + argument + ") failed with " + e.error().kind());
            return null;
        }
    }

    private static void reply(TestProcess self, ScriptValue data) {
        if (self.send(Kernel.ROOT, data) != Kernel.Delivery.SENT) throw new IllegalStateException("The reply was not delivered");
    }

    private static int fail(TestProcess self, String message) {
        self.error(message + "\n");
        return 1;
    }

    @Override
    public String id() {
        return TestProvider.ID;
    }

    @Override
    public Map<String, byte[]> files() {
        var files = new HashMap<String, byte[]>();
        for (var program : PROGRAMS.entrySet()) {
            files.put(program.getKey(), new byte[0]);
            TestPrograms.register("/conformance/" + program.getKey(), program.getValue());
        }
        return files;
    }

    @Override
    public @Nullable Answer answer(ConformanceCase conformanceCase) {
        return ANSWERS.get(conformanceCase);
    }
}
