// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 18.4 — the JavaScript the ROM relies on, which GraalJS runs natively: the GraalJS build
 * ({@code src/build/babel-preset-graaljs}) only strips the TypeScript types and emits native ES modules, with no
 * lowering and no runtime helper. The counterpart of {@link JSRhinoFeatureTest}, which pins what Rhino needs lowered
 * (until Rhino leaves in 18.7).
 *
 * <p>{@link #nativeSupport()} runs plain JS snippets as ES modules on a GraalJS machine. {@link #compiled(String)} runs
 * the TypeScript fixtures under {@code src/test/ts/features/} as GraalJS's build compiled them (the same fixtures
 * {@link JSRhinoFeatureTest} runs lowered), and {@link #nothing_is_lowered()} checks that the output kept the syntax.
 */
class GraalJSFeatureTest {
    private record Feature(String name, String expected, String body) {
    }

    private static final List<Feature> FEATURES = List.of(
        new Feature("async functions and await", "3,caught nope", """
            const wait = value => new Promise(resolve => setImmediate(() => resolve(value)));
            const add = async (a, b) => (await wait(a)) + (await wait(b));
            let caught;
            try { await Promise.reject(new Error('nope')); } catch (e) { caught = 'caught ' + e.message; }
            return [await add(1, 2), caught].join();
            """),
        new Feature("async generators and for await (closing the iterator)", "1,2,closed", """
            const seen = [];
            async function* numbers() { try { yield 1; yield 2; yield 3; } finally { seen.push('closed'); } }
            for await (const n of numbers()) { seen.push(n); if (n === 2) break; }
            return seen.join();
            """),
        new Feature("Symbol.asyncIterator is native", "symbol,true", """
            const iterable = { async *[Symbol.asyncIterator]() { yield 1; } };
            return [typeof Symbol.asyncIterator, typeof iterable[Symbol.asyncIterator]().next === 'function'].join();
            """),
        new Feature("class fields, #private, static blocks, #x in", "4,hidden,true,static,1", """
            class A {
                static count = 0;
                static log;
                legs = 4;
                #secret = 'hidden';
                #reveal() { return this.#secret; }
                get secret() { return this.#reveal(); }
                static has(value) { return #secret in value; }
                static { A.log = 'static'; }
                constructor() { A.count++; }
            }
            const a = new A();
            return [a.legs, a.secret, A.has(a), A.log, A.count].join();
            """),
        new Feature("classes extending built-ins, super, accessors", "true,2,E: boom,true", """
            class E extends Error { constructor(message) { super(message); this.name = 'E'; } }
            class M extends Map { get size2() { return this.size * 2; } }
            const m = new M([[1, 1]]);
            const e = new E('boom');
            return [e instanceof Error, m.size2, String(e), m instanceof Map].join();
            """),
        new Feature("let / const per loop iteration", "0,1,2|a,b", """
            const fs = [];
            for (let i = 0; i < 3; i++) fs.push(() => i);
            const names = [];
            for (const x of ['a', 'b']) names.push(() => x);
            return fs.map(f => f()).join() + '|' + names.map(f => f()).join();
            """),
        new Feature("spread in calls and new, rest parameters", "6,3,2020", """
            const sum = (...xs) => xs.reduce((a, b) => a + b, 0);
            const d = new Date(...[2020, 0, 1]);
            return [sum(...[1, 2, 3]), Math.max(...new Set([1, 3])), d.getFullYear()].join();
            """),
        new Feature("destructuring with iterators, defaults, object rest", "1,2,9,b", """
            function* gen() { yield 1; yield 2; }
            const [a, b, c = 9] = gen();
            const { x, ...rest } = { x: 1, b: 2 };
            return [a, b, c, Object.keys(rest).join()].join();
            """),
        new Feature("new.target", "true,false", """
            function F() { return new.target === F; }
            return [new F() instanceof F, F()].join();
            """),
        new Feature("modern operators and literals", "1,d,5,true,10,1000000,bigint", """
            let a = null; a ??= 1;
            let o = { b: { c: 'd' } };
            let n = 0; n ||= 5;
            return [a, o?.b?.c, n, o.z?.y === undefined, 2 ** 3 + 2, 1_000_000, typeof 1n].map(String).join();
            """),
        new Feature("ES2022+ built-ins", "3,true,4,c,x-x,cause", """
            const arr = [1, 2, 3, 4];
            const e = new Error('e', { cause: 'cause' });
            return [arr.at(-2), Object.hasOwn({ a: 1 }, 'a'), arr.findLast(x => x > 1), 'abc'.at(-1),
                'x.x'.replaceAll('.', '-'), e.cause].join();
            """),
        new Feature("dynamic import() of a module", "from dep", """
            const dep = await import('/dep.mjs');
            return dep.value;
            """)
    );

    private static final String DEP = "export const value = 'from dep';\n";

    /**
     * Run {@code module} as the ES module {@code /main.mjs}; it records its results through {@code probe}, {@code count}
     * of them or up to {@code "done"}.
     */
    private static List<Object> run(String module, MemoryMount mount, int count) throws Exception {
        var rec = new JSMachineBuilder.Recorder();
        mount.addFile("main.mjs", module);
        var machine = new JSMachineBuilder()
            .api(rec, rec.methods())
            .fileSystem(new FileSystem("hdd", mount))
            .bios("import('/main.mjs').catch(e => require('probe').record('import failed: ' + e));")
            .buildGraal();
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (rec.values.size() < count
                && rec.values.stream().noneMatch(v -> String.valueOf(v).startsWith("import failed") || "done".equals(v))) {
                if (System.nanoTime() > deadline) throw new AssertionError("Timed out; recorded " + rec.values);
                result = machine.handleEvent("cc:js-tick", new Object[0]);
                assertFalse(result.isError(), result.getMessage());
                Thread.sleep(2);
            }
        } finally {
            machine.close();
        }
        return rec.values;
    }

    @TestFactory
    Stream<DynamicTest> nativeSupport() {
        return FEATURES.stream().map(feature -> DynamicTest.dynamicTest(feature.name(), () -> {
            var module = "import { record } from 'probe';\n"
                + "try { record(String(await (async () => {\n" + feature.body() + "\n})())); }\n"
                + "catch (e) { record('threw ' + e); }\n";
            var values = run(module, new MemoryMount().addFile("dep.mjs", DEP), 1);
            assertEquals(List.of(feature.expected()), values.stream().map(String::valueOf).toList(), feature.name());
        }));
    }

    @Test
    void es_modules_top_level_await_and_module_value_exports() throws Exception {
        var mount = new MemoryMount()
            .addFile("lib.mjs", """
                export const answer = 42;
                export default function greet() { return 'hi'; }
                const value = { kind: 'value' };
                export { value as 'module.exports' };
                """)
            .addFile("reexport.mjs", "export * as lib from '/lib.mjs';\nexport { answer as renamed } from '/lib.mjs';\n");
        var values = run("""
            import { record } from 'probe';
            import greet, { answer } from '/lib.mjs';
            import * as ns from '/lib.mjs';
            import { lib, renamed } from '/reexport.mjs';
            await new Promise(resolve => setImmediate(resolve));
            record([greet(), answer, ns['module.exports'].kind, lib.answer, renamed].join());
            // require() of an ES module gives its "module.exports" export (Node's convention).
            record(require('/lib.mjs').kind);
            """, mount, 2);
        assertEquals(List.of("hi,42,value,42,42", "value"), values.stream().map(String::valueOf).toList());
    }

    private static String fixture(String name) throws IOException {
        try (var stream = GraalJSFeatureTest.class.getResourceAsStream("/ts-fixtures-graal/features/" + name + ".js")) {
            return new String(Objects.requireNonNull(stream, "Missing fixture " + name).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The global {@code check(label, actual, expected)} of the fixtures (see src/test/ts/features/check.d.ts). */
    private static final String CHECK_JS = """
        import { record } from 'probe';
        function show(value) {
            if (typeof value === 'string') return JSON.stringify(value);
            if (Array.isArray(value)) return '[' + value.map(show).join(',') + ']';
            return String(value);
        }
        globalThis.check = (label, actual, expected) => {
            const a = show(actual), e = show(expected);
            record(a === e ? 'ok ' + label : 'FAIL ' + label + ': got ' + a + ', expected ' + e);
        };
        """;

    @ParameterizedTest
    @ValueSource(strings = {
        "classes", "block-scoping", "spread", "parameters", "destructuring", "new-target", "operators",
        "literals", "iteration", "generators", "iterator-closing",
    })
    void compiled(String name) throws Exception {
        var mount = new MemoryMount().addFile("check.mjs", CHECK_JS).addFile("fixture.js", fixture(name));
        // The fixture's promise callbacks (iterator-closing) have run once an immediate after it ran.
        var values = run("""
            import '/check.mjs';
            import { record } from 'probe';
            await import('/fixture.js');
            await new Promise(resolve => setImmediate(resolve));
            record('done');
            """, mount, 1_000);
        assertEquals("done", String.valueOf(values.get(values.size() - 1)), () -> "did not finish: " + values);

        var failures = new ArrayList<String>();
        for (var value : values.subList(0, values.size() - 1)) {
            if (!String.valueOf(value).startsWith("ok ")) failures.add(String.valueOf(value));
        }
        assertEquals(List.of(), failures, "failed checks");
        assertTrue(values.size() > 3, () -> "too few checks ran: " + values);
    }

    private static final Pattern CLASS_SYNTAX = Pattern.compile("\\bclass\\s+\\w+\\s*(extends\\b|\\{)");

    @Test
    void nothing_is_lowered() throws IOException {
        var classes = fixture("classes");
        assertTrue(CLASS_SYNTAX.matcher(classes).find(), "class syntax stays:\n" + classes);
        assertTrue(classes.contains("#secret"), "#private stays:\n" + classes);
        assertTrue(classes.contains("static {"), "static blocks stay:\n" + classes);
        assertTrue(fixture("iterator-closing").contains("for await"), "for await stays");
        for (var name : List.of("classes", "iterator-closing", "spread", "destructuring", "block-scoping")) {
            var source = fixture(name);
            assertFalse(source.contains("require(\"babel-helpers\")"), name + " uses no helpers:\n" + source);
            assertFalse(source.contains("require("), name + " is no CommonJS:\n" + source);
        }
    }
}
