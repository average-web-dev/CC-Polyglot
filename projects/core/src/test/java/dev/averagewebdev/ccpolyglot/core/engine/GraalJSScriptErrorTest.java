// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptName;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * How the JS binding renders the neutral value model (19.3a): {@link ScriptError} kinds as JS error classes, {@link
 * Optional} and {@link Outcome} returns, and per-language method names.
 */
class GraalJSScriptErrorTest {
    private List<Object> run(String bios, Map<String, ApiMethod> methods) throws Exception {
        var rec = new GraalJSMachineBuilder.Recorder();
        var machine = new GraalJSMachineBuilder()
            .api(rec, rec.methods())
            .api("t", new HashMap<>(methods))
            .bios("var probe = require('probe'); var t = require('t');\n" + bios)
            .build();
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "bios should succeed: " + result.getMessage());
            return List.copyOf(rec.values);
        } finally {
            machine.close();
        }
    }

    private static ApiMethod throwing(ScriptError error) {
        return (target, context, args) -> {
            throw error.exception();
        };
    }

    @Test
    void error_kinds_map_to_js_classes() throws Exception {
        var methods = Map.of(
            "type", throwing(ScriptError.of(ScriptError.Kind.ARGUMENT_TYPE, "ERR_INVALID_ARG_TYPE", "bad type")),
            "value", throwing(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "bad value")),
            "range", throwing(ScriptError.of(ScriptError.Kind.ARGUMENT_RANGE, "out of range")),
            "limit", throwing(ScriptError.of(ScriptError.Kind.LIMIT, "too big")),
            "state", throwing(ScriptError.state("ERR_NO_THING", "no thing")),
            "io", throwing(ScriptError.of(ScriptError.Kind.IO, "ENOENT", "missing").withField("path", Text.of("/a")).withField("errno", Int.of(-2))),
            "clone", throwing(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "ERR_DATA_CLONE", "cannot clone"))
        );
        var values = run("""
            function describe(name) {
                try { t[name](); return 'no error'; }
                catch (e) { return [e.constructor.name, e.name, e.message, e.code ?? '-'].join('|'); }
            }
            for (var name of ['type', 'value', 'range', 'limit', 'state', 'clone']) probe.record(describe(name));
            try { t.io(); } catch (e) { probe.record(e instanceof Error && e.path === '/a' && e.errno === -2 && e.code === 'ENOENT'); }
            """, methods);
        assertEquals(List.of(
            "TypeError|TypeError|bad type|ERR_INVALID_ARG_TYPE",
            // Argument errors get Node's codes.
            "TypeError|TypeError|bad value|ERR_INVALID_ARG_VALUE",
            "RangeError|RangeError|out of range|ERR_OUT_OF_RANGE",
            "RangeError|RangeError|too big|-",
            "Error|Error|no thing|ERR_NO_THING",
            "Error|DataCloneError|cannot clone|25",
            true
        ), values);
    }

    @Test
    void promise_flavour_rejects_with_the_same_error() throws Exception {
        var methods = Map.of("type", throwing(ScriptError.of(ScriptError.Kind.ARGUMENT_TYPE, "ERR_INVALID_ARG_TYPE", "bad type")));
        var values = run("""
            var p = require('t/promises');
            p.type().catch(e => probe.record(e instanceof TypeError && e.code === 'ERR_INVALID_ARG_TYPE'));
            """, methods);
        assertEquals(List.of(true), values);
    }

    @Test
    void optional_and_outcome_returns() throws Exception {
        Map<String, ApiMethod> methods = Map.of(
            "empty", (target, context, args) -> MethodResult.of(Optional.empty()),
            "present", (target, context, args) -> MethodResult.of(Optional.of("x")),
            "done", (target, context, args) -> MethodResult.of(Outcome.done(5)),
            "nothing", (target, context, args) -> MethodResult.of(Outcome.nothing(false, "no block")),
            "failed", throwing(ScriptError.state("ERR_BLOCKED", "Movement obstructed"))
        );
        var values = run("""
            probe.record(t.empty() === undefined);
            probe.record(t.present());
            probe.record(t.done());
            probe.record(t.nothing());
            try { t.failed(); } catch (e) { probe.record(e.code + ': ' + e.message); }
            """, methods);
        assertEquals(List.of(true, "x", 5L, false, "ERR_BLOCKED: Movement obstructed"), values);
    }

    public static final class Named {
        @ScriptFunction(names = @ScriptName(language = "js", value = { "jsName", "jsAlias" }))
        public final String canonical() {
            return "called";
        }

        @ScriptFunction(names = @ScriptName(language = "lua", value = "lua_only"))
        public final String other() {
            return "other";
        }
    }

    @Test
    void language_names_replace_canonical_names() throws Exception {
        var values = run("""
            var o = t.make();
            probe.record(o.canonical === undefined);
            probe.record(o.jsName() + ',' + o.jsAlias());
            probe.record(o.other());
            probe.record(o.lua_only === undefined);
            """, Map.of("make", (target, context, args) -> MethodResult.of(new Named())));
        assertEquals(List.of(true, "called,called", "other", true), values);
    }
}
