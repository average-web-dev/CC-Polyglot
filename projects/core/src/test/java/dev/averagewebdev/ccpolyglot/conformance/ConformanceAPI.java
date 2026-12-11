// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.conformance;

import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.TaskCompletion;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.computer.Computer;

import java.util.Map;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The native module {@code conformance} of the suite's computers: what the cases need of native code, declared as any
 * API is, so every language reaches it through its own binding.
 */
public final class ConformanceAPI implements IComputerAPI {
    /** How long a {@link #delay} waits (in real time, as an external task would). */
    static final long DELAY_MS = 100;
    static final String LATE_CODE = "E_CONF_LATE";
    static final String SECRET = "secret java detail";

    private final Computer computer;

    ConformanceAPI(Computer computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "conformance" };
    }

    /** The code of the error {@link #fail} throws for {@code kind}. */
    static String code(ScriptError.Kind kind) {
        return "E_CONF_" + kind.name();
    }

    static String message(ScriptError.Kind kind) {
        return "conformance " + kind.name().toLowerCase(Locale.ROOT);
    }

    static String detail(ScriptError.Kind kind) {
        return "detail of " + kind.name();
    }

    /**
     * Fail with an error of {@code kind}: the code {@code E_CONF_<KIND>}, the message {@code conformance <kind>} and
     * the field {@code detail}.
     *
     * @param kind A {@link ScriptError.Kind} by name.
     * @throws ScriptException Always.
     */
    @ScriptFunction
    public void fail(String kind) throws ScriptException {
        var value = ScriptError.Kind.valueOf(kind);
        throw ScriptError.of(value, code(value), message(value)).withField("detail", new Text(detail(value))).exception();
    }

    /**
     * Return {@code value} as it came.
     *
     * @param value Any value.
     * @return {@code value}.
     */
    @ScriptFunction
    public ScriptValue echo(ScriptValue value) {
        return value;
    }

    /** Fail with a Java exception, whose message must not reach the program. */
    /** Index 0 as the language counts it (0 in JS, 1 in Lua): an {@code @Index} result. */
    @ScriptFunction
    public @Index int firstIndex() {
        return 0;
    }

    /** What Java sees of an {@code @Index} argument: the language's first index must arrive as 0. */
    @ScriptFunction
    public int indexSeen(@Index int index) {
        return index;
    }

    /** A map keyed by index: its key 0 is the language's first. */
    @ScriptFunction
    public Map<@Index Integer, String> indexed() {
        return Map.of(0, "a");
    }

    @ScriptFunction
    public void bug() {
        throw new IllegalStateException(SECRET);
    }

    /**
     * A declared signature: twice {@code n}.
     *
     * @param n An integer from 0 to 10.
     * @return {@code 2 * n}.
     */
    @ScriptFunction
    public int twice(@Range(min = 0, max = 10) int n) {
        return 2 * n;
    }

    /**
     * Block until a task completed elsewhere (after {@link #DELAY_MS}) returns {@code value}.
     *
     * @param value What the call returns.
     * @return {@code value}, later.
     */
    @ScriptFunction
    public MethodResult delay(String value) {
        return complete(true, value);
    }

    /**
     * Block until a task completed elsewhere fails with the code {@link #LATE_CODE}.
     *
     * @return Nothing: it fails.
     */
    @ScriptFunction
    public MethodResult delayFail() {
        return complete(false, ScriptError.state(LATE_CODE, "conformance late"));
    }

    private MethodResult complete(boolean success, Object result) {
        var id = computer.getUniqueTaskId();
        CompletableFuture.runAsync(
            () -> computer.queueEvent(new CoreEvents.TaskComplete(id, success, result)),
            CompletableFuture.delayedExecutor(DELAY_MS, TimeUnit.MILLISECONDS)
        );
        return TaskCompletion.await(id);
    }

    /** The process the kernel holds responsible for this call ({@code Kernel.caller()}), whose rights it checks. */
    @ScriptFunction
    public int caller() {
        var kernel = computer.getAPIEnvironment().kernel();
        return kernel == null ? -1 : kernel.caller();
    }

    /** A native object with a method, as handles returned by native code are. */
    @ScriptFunction
    public Thing thing() {
        return new Thing();
    }

    /** What {@link #thing} returns. */
    public static final class Thing {
        @ScriptFunction
        public String name() {
            return "thing";
        }
    }
}
