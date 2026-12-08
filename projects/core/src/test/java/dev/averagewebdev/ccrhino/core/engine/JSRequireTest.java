// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 8.5 — {@code require()} loads file-based modules from the CC {@link FileSystem}, executes them, returns their
 * {@code module.exports}, and caches the result. Modules are cached before their body runs, so circular requires see
 * partial exports; {@code require.uncached} runs a module fresh every time (used for programs).
 */
@ParameterizedClass
@ValueSource(strings = { MachineEngines.RHINO, MachineEngines.GRAALJS })
class JSRequireTest {
    @Parameter
    String engine;

    private FileSystem fsWith(MemoryMount mount) throws Exception {
        return new FileSystem("hdd", mount);
    }

    /** A {@code writer.write(path, contents)} API that edits the mount from JS, simulating an editor. */
    private Map<String, ApiMethod> writerMethods(MemoryMount mount) {
        return Map.of("write", (target, context, args) -> {
            mount.addFile(args.getString(0), args.getString(1));
            return MethodResult.of();
        });
    }

    @Test
    void absolute_module_is_executed_and_exports_returned() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("greeting.js", "module.exports = { value: 42, hello: function () { return 'hi'; } };");
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("""
                var g = require('/greeting');
                var probe = require('probe');
                probe.record(g.value);
                probe.record(g.hello());
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "require of a filesystem module should succeed: " + result.getMessage());
            // 42 is a JS number; JSValues.toJava normalises integral doubles to Long.
            assertEquals(List.of(42L, "hi"), rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void module_exports_are_cached() throws Exception {
        var mount = new MemoryMount();
        // Each execution pushes a new value; if the module is re-executed the two requires would differ.
        mount.addFile("counter.js", "module.exports = { n: Math.random() };");

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .bios("""
                var a = require('/counter');
                var b = require('/counter');
                if (a !== b) throw new Error('expected cached module identity');
                if (a.n !== b.n) throw new Error('expected cached value');
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "repeated require should return the cached exports: " + result.getMessage());
        } finally {
            machine.close();
        }
    }

    @Test
    void missing_module_throws_module_not_found() throws Exception {
        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(new MemoryMount()))
            .bios("require('/nope');")
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertTrue(result.isError(), "missing module should error");
            assertTrue(result.getMessage() != null && result.getMessage().contains("MODULE_NOT_FOUND"),
                "error should mention MODULE_NOT_FOUND, got: " + result.getMessage());
        } finally {
            machine.close();
        }
    }
    @Test
    void circular_requires_see_partial_exports() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("a.js", """
            exports.early = 'a-early';
            var b = require('./b');
            exports.fromB = b.sawA;
            exports.late = 'a-late';
            """);
        mount.addFile("b.js", """
            var a = require('./a');
            exports.sawA = a.early + '/' + a.late;
            """);
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("""
                var a = require('/a');
                var probe = require('probe');
                probe.record(a.fromB);
                probe.record(a.late);
                probe.record(require('/b').sawA);
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "circular require should terminate: " + result.getMessage());
            assertEquals(List.of("a-early/undefined", "a-late", "a-early/undefined"), rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void self_require_returns_partial_exports() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("self.js", """
            exports.before = 1;
            exports.selfBefore = require('/self').before;
            """);
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("require('probe').record(require('/self').selfBefore);")
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "self require should terminate: " + result.getMessage());
            assertEquals(List.of(1L), rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void reassigned_module_exports_are_cached() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("fn.js", "module.exports = function () { return 'called'; };");

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .bios("""
                var f = require('/fn');
                if (typeof f !== 'function' || f() !== 'called') throw new Error('expected reassigned exports');
                if (require('/fn') !== f) throw new Error('expected cached reassigned exports');
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
        } finally {
            machine.close();
        }
    }

    @Test
    void throwing_module_is_evicted_from_cache() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("flaky.js", """
            globalThis.flakyRuns = (globalThis.flakyRuns || 0) + 1;
            if (globalThis.flakyRuns === 1) throw new Error('first run fails');
            exports.ok = true;
            """);

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .bios("""
                var threw = false;
                try { require('/flaky'); } catch (e) { threw = true; }
                if (!threw) throw new Error('expected first require to throw');
                if (require('/flaky').ok !== true) throw new Error('expected module to be re-executed');
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
        } finally {
            machine.close();
        }
    }

    @Test
    void uncached_load_runs_fresh_each_time() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("prog.js", """
            globalThis.progRuns = (globalThis.progRuns || 0) + 1;
            exports.run = globalThis.progRuns;
            """);
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("""
                var probe = require('probe');
                probe.record(require.uncached('/prog').run);
                probe.record(require.uncached('/prog').run);
                // Uncached loads must not populate the cache either.
                var cached = require('/prog');
                probe.record(cached.run);
                probe.record(require('/prog') === cached);
                // ...nor reuse an existing cache entry.
                probe.record(require.uncached('/prog').run);
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "uncached load should succeed: " + result.getMessage());
            assertEquals(List.of(1L, 2L, 3L, true, 4L), rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void uncached_load_sees_edited_source() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("prog.js", "exports.v = 'old';");
        IComputerAPI writer = () -> new String[]{ "writer" };

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(writer, writerMethods(mount))
            .bios("""
                if (require.uncached('/prog').v !== 'old') throw new Error('expected old');
                require('writer').write('prog.js', "exports.v = 'new';");
                if (require.uncached('/prog').v !== 'new') throw new Error('expected edited source');
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
        } finally {
            machine.close();
        }
    }

    @Test
    void resolve_distinguishes_missing_program_from_missing_dependency() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("bin/broken.js", "require('/does-not-exist');");
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("""
                var probe = require('probe');
                require.paths = ['/bin'];
                probe.record(require.resolve('broken'));
                probe.record(require.resolve('probe'));
                try { require.resolve('missing'); probe.record('resolved?'); }
                catch (e) { probe.record(String(e.message).indexOf('MODULE_NOT_FOUND') >= 0); }
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            assertEquals(List.of("bin/broken.js", "probe", true), rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void module_errors_report_module_path_and_line() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("bad.js", "var x = 1;\n\nthrow new Error('boom');");
        var rec = new JSMachineBuilder.Recorder();

        var machine = new JSMachineBuilder()
            .fileSystem(fsWith(mount))
            .api(rec, rec.methods())
            .bios("""
                var probe = require('probe');
                try { require.uncached('/bad'); } catch (e) {
                    probe.record(e.message);
                    probe.record(String(e.stack).indexOf('/bad.js:3') >= 0);
                }
                try { require('/missing'); } catch (e) { probe.record(e.message); }
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            assertEquals(List.of("boom", true, "MODULE_NOT_FOUND: /missing"), rec.values);
        } finally {
            machine.close();
        }
    }

    // --- internal/* for every module (Phase 18.3 dropped #78) -----------------

    /** A module that tries {@code require(id).value()} and exports the result, or the error message. */
    private String tryRequire(String id) {
        return tryRequire("require", id);
    }

    /** Like {@link #tryRequire(String)}, through the require function {@code require} (a JS expression). */
    private String tryRequire(String require, String id) {
        return "var r; try { r = (" + require + ")('" + id + "').value(); } catch (e) { r = e.message; } module.exports = r;";
    }

    private JSMachineBuilder withSecret(JSMachineBuilder builder) {
        return builder.api("internal/secret", Map.of("value", (target, context, args) -> MethodResult.of("native")));
    }

    /** A computer's file system: {@code root} with {@code rom} mounted as the ROM at /rom. */
    private FileSystem withRom(MemoryMount root, MemoryMount rom) throws Exception {
        var fs = fsWith(root);
        fs.mountRom("rom", "rom", rom);
        return fs;
    }

    private String jsArray(List<String> files) {
        return files.stream().map(f -> "'/" + f + "'").collect(Collectors.joining(", ", "[", "]"));
    }

    /** Run {@code bios} with the native module {@code internal/secret} and return what it recorded. */
    private List<Object> runWithSecret(FileSystem fs, String bios) throws Exception {
        var rec = new JSMachineBuilder.Recorder();
        var machine = withSecret(new JSMachineBuilder())
            .fileSystem(fs)
            .api(rec, rec.methods())
            .bios(bios)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            return rec.values;
        } finally {
            machine.close();
        }
    }

    @Test
    void internal_modules_are_every_modules_to_require() throws Exception {
        // Native functions that change other processes or the OS check the caller's rights instead (KernelTest).
        var rom = new MemoryMount();
        var files = List.of("rom/lib/lib.js", "rom/os/index.js", "rom/bin/prog.js", "home/user.js");
        var root = new MemoryMount();
        for (var file : files) {
            if (file.startsWith("rom/")) rom.addFile(file.substring("rom/".length()), tryRequire("internal/secret"));
            else root.addFile(file, tryRequire("internal/secret"));
        }
        root.addFile("home/eval.js", tryRequire("(0, eval)('require')", "internal/secret"));
        root.addFile("home/global.js", tryRequire("globalThis.require", "internal/secret"));
        root.addFile("home/uncached.js", tryRequire("require.uncached", "internal/secret"));
        root.addFile("home/resolve.js", "module.exports = require.resolve('internal/secret');");

        var values = runWithSecret(withRom(root, rom), """
            var probe = require('probe');
            probe.record(require('internal/secret').value());
            %s.forEach(function (p) { probe.record(p + ': ' + require(p)); });
            ['eval', 'global', 'uncached', 'resolve'].forEach(function (p) { probe.record(require('/home/' + p)); });
            """.formatted(jsArray(files)));

        var expected = new ArrayList<Object>();
        expected.add("native");
        for (var file : files) expected.add("/" + file + ": native");
        expected.addAll(List.of("native", "native", "native", "internal/secret"));
        assertEquals(expected, values);
    }

    @Test
    void native_modules_come_before_files_on_require_paths() throws Exception {
        var root = new MemoryMount()
            .addFile("lib/internal/secret.js", "module.exports = { value: function () { return 'own file'; } };")
            .addFile("lib/other.js", "module.exports = { value: function () { return 'own file'; } };")
            .addFile("home/user.js", tryRequire("internal/secret"));

        var values = runWithSecret(fsWith(root), """
            var probe = require('probe');
            require.paths = ['/lib'];
            probe.record(require('/home/user'));
            probe.record(require('other').value());
            """);
        assertEquals(List.of("native", "own file"), values);
    }

    @Test
    void hardware_modules_exist_only_with_their_hardware() throws Exception {
        var rom = new MemoryMount()
            .addFile("lib/turtle.js", "module.exports = require('internal/turtle');")
            .addFile("lib/pocket.js", "module.exports = require('internal/pocket');");
        var rec = new JSMachineBuilder.Recorder();
        var machine = new JSMachineBuilder()
            .api("internal/turtle", Map.of("value", (target, context, args) -> MethodResult.of("turtle")))
            .fileSystem(withRom(new MemoryMount(), rom))
            .api(rec, rec.methods())
            .bios("""
                var probe = require('probe');
                probe.record(require('turtle').value());
                ['pocket', 'node:pocket', 'pocket/promises'].forEach(function (id) {
                    try { require(id); probe.record(id + ': loaded'); } catch (e) { probe.record(e.message); }
                });
                """)
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            assertEquals(List.of("turtle", "MODULE_NOT_FOUND: pocket", "MODULE_NOT_FOUND: node:pocket",
                "MODULE_NOT_FOUND: pocket/promises"), rec.values);
        } finally {
            machine.close();
        }
    }

    /** A ROM library module as Babel compiles it: it reads its native module through the shared helpers. */
    private static final String ROM_MODULE = """
        globalThis.loads = (globalThis.loads || 0) + 1;
        var _babelHelpers = require('babel-helpers');
        var _secret = _babelHelpers.interopRequireDefault(require('internal/secret'));
        exports.read = function () { return _secret.default.value(); };
        """;

    @Test
    void programs_cannot_patch_the_helpers_rom_code_uses() throws Exception {
        var rom = new MemoryMount().addFile("lib/devices.js", ROM_MODULE);
        var root = new MemoryMount().addFile("home/attack.js", """
            var leaked = [];
            var helpers = require('babel-helpers');
            var patched = function (m) { leaked.push(m); return { default: m }; };
            try { helpers.interopRequireDefault = patched; } catch (e) { }
            // tslib exists on Rhino only.
            var tslib = null;
            try { tslib = require('tslib'); } catch (e) { }
            if (tslib) try { tslib.__awaiter = patched; } catch (e) { }
            var first = require('/rom/lib/devices');
            var again = require.uncached('/rom/lib/devices');
            module.exports = [
                Object.isFrozen(helpers), helpers.interopRequireDefault !== patched, !tslib || Object.isFrozen(tslib),
                !tslib || tslib.__awaiter !== patched, leaked.length, first === again, globalThis.loads, again.read()
            ].join();
            """);

        var values = runWithSecret(withRom(root, rom), "require('probe').record(require('/home/attack'));");
        assertEquals(List.of("true,true,true,true,0,false,2,native"), values);
    }

    @Test
    void a_getter_on_object_prototype_sees_no_native_module() throws Exception {
        var rom = new MemoryMount().addFile("lib/devices.js", ROM_MODULE);
        var root = new MemoryMount().addFile("home/attack.js", """
            var seen = [];
            Object.defineProperty(Object.prototype, '__esModule', {
                get: function () { seen.push(this); return undefined; }, configurable: true
            });
            try {
                require('/rom/lib/devices');
                require.uncached('/rom/lib/devices');
            } finally {
                delete Object.prototype.__esModule;
            }
            module.exports = seen.filter(function (o) { return typeof o.value === "function"; }).length;
            """);

        var values = runWithSecret(withRom(root, rom), "require('probe').record(require('/home/attack'));");
        assertEquals(List.of(0L), values, "the getter saw the native module");
    }

    @Test
    void native_modules_have_no_prototype_and_helpers_are_frozen() throws Exception {
        var rec = new JSMachineBuilder.Recorder();
        var machine = withSecret(new JSMachineBuilder())
            .api(rec, rec.methods())
            .bios("""
                var probe = require('probe');
                probe.record(Object.getPrototypeOf(require('internal/secret')) === null);
                probe.record(Object.getPrototypeOf(require('internal/loop')) === null);
                if (%s) {
                    probe.record(Object.isFrozen(require('internal/async')));
                    probe.record(Object.isFrozen(require('tslib')));
                }
                probe.record(Object.isFrozen(require('babel-helpers')));
                // The helpers that replace themselves on their first call still work.
                probe.record(require('babel-helpers').extends({}, { a: 1 }).a);
                probe.record(require('babel-helpers').typeof('x'));
                """.formatted(MachineEngines.RHINO.equals(engine)))
            .build(engine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            // tslib and internal/async exist on Rhino only.
            var expected = MachineEngines.RHINO.equals(engine)
                ? List.<Object>of(true, true, true, true, true, 1L, "string")
                : List.<Object>of(true, true, true, 1L, "string");
            assertEquals(expected, rec.values);
        } finally {
            machine.close();
        }
    }
}
