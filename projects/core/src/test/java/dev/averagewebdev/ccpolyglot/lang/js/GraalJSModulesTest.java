// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.lang.js.modules.ModuleSources;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Phase 18.3: the module loaders of the GraalJS binding — native ES modules (bare specifiers, the native modules and
 * CommonJS files as ES modules, Node's file resolution, fresh instances by query), CommonJS and ES modules requiring
 * each other, top-level await, and the ROM's parsed sources shared between processes. The rules both engines share
 * are in {@code GraalJSRequireTest}; the sandbox of the module file system is in {@code GraalJSSandboxTest}.
 */
class GraalJSModulesTest {
    /** {@code probe.record(value)}: what the processes saw. */
    public static final class Probe implements IComputerAPI {
        final List<Object> values = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String[] getNames() {
            return new String[]{ "probe" };
        }

        @ScriptFunction
        public final void record(Object value) {
            values.add(value);
        }
    }

    private final Probe probe = new Probe();
    private final AtomicInteger ticks = new AtomicInteger();
    private @Nullable HostMachine machine;

    private HostMachine boot(FileSystem fileSystem, String init) throws MachineException, FileSystemException {
        var timers = new MachineTimers() {
            private final AtomicInteger ids = new AtomicInteger();

            @Override
            public Started start(long ticks) {
                return new Started(ids.incrementAndGet(), ticks);
            }

            @Override
            public void cancel(int id) {
            }
        };
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(probe), ApiMethodSupplier.create(List.of()), "test", fileSystem, ticks::incrementAndGet,
            timers, kernel);
        var machine = this.machine = new HostMachine(environment, ComputerBootstrap.mountInit(fileSystem, init));
        kernel.boot(machine);
        return machine;
    }

    /** Run the machine until {@code count} values are recorded. */
    private void runUntil(HostMachine machine, int count) throws InterruptedException {
        var result = machine.handleEvent(null, null);
        assertFalse(result.isError(), result.getMessage());
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (probe.values.size() < count) {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out; recorded " + probe.values);
            result = machine.handleEvent("cc:js-tick", new Object[0]);
            assertFalse(result.isError(), result.getMessage());
            Thread.sleep(5);
        }
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private static FileSystem withRom(MemoryMount root, MemoryMount rom) throws Exception {
        var fs = new FileSystem("hdd", root);
        fs.mountRom("rom", "rom", rom);
        return fs;
    }

    /** A process running {@code program} as {@code /home/<name>}, with {@code files} next to it and the ROM. */
    private List<Object> run(String name, String program, int count, MemoryMount root, MemoryMount rom) throws Exception {
        root.addFile("home/" + name, program);
        var machine = boot(withRom(root, rom), "require('internal/kernel').spawn({ program: '/home/" + name + "' });");
        runUntil(machine, count);
        return probe.values;
    }

    private static MemoryMount romWithLibraries() {
        // As Babel compiles the ROM: CommonJS, a default export marked with __esModule (#49).
        return new MemoryMount()
            .addFile("lib/util.js", """
                Object.defineProperty(exports, "__esModule", { value: true });
                exports.default = { name: 'util default' };
                exports.format = function (x) { return 'formatted ' + x; };
                exports['with-dash'] = 1;
                """)
            .addFile("lib/extra.js", "module.exports = function extra() { return 'extra'; }; module.exports.flag = true;")
            .addFile("lib/extra/index.js", "module.exports = 'shadowed';");
    }

    @Test
    void es_module_programs_import_native_rom_and_path_modules() throws Exception {
        var values = run("prog.mjs", """
            import probe, { record } from 'probe';
            import kernel, { spawn } from 'internal/kernel';
            import util, { format } from 'util';
            import * as nodeUtil from 'node:util';
            import extra, { flag } from 'extra';
            record(record === probe.record && spawn === kernel.spawn);
            record(Object.getPrototypeOf(kernel) === null && kernel === require('internal/kernel'));
            record(util.name + ', ' + format(1) + ', ' + nodeUtil['with-dash'] + ', ' + (nodeUtil.default === util));
            record(extra() + ' ' + flag);
            """, 4, new MemoryMount(), romWithLibraries());
        assertEquals(List.of(true, true, "util default, formatted 1, 1, true", "extra true"), values);
    }

    @Test
    void rom_es_modules_imported_by_name_are_like_node_builtins() throws Exception {
        // The ROM is native ES modules with named exports. Imported by name, a ROM module's default export is its
        // value, as for Node's builtins: its "module.exports" export, or else its namespace; require() returns the
        // same.
        var rom = new MemoryMount()
            .addFile("lib/value.js", "const value = { name: 'value' };\nexport const extra = 1;\nexport { value as 'module.exports' };")
            .addFile("lib/named.js", "export const a = 1; export function b() { return 2; }");
        var values = run("prog.mjs", """
            import { record } from 'probe';
            import value, { extra } from 'value';
            import named, { a } from 'named';
            import * as namedFace from 'named';
            import * as direct from '/rom/lib/named.js';
            import events from 'internal/events';
            import loop from 'internal/loop';
            record(value === require('value') && value.name === 'value' && extra === 1);
            record(named === require('named') && named === direct && a === 1 && namedFace.b() === 2 && namedFace.default === named);
            record(!('default' in direct));
            // The engine's own native modules have ES module faces too.
            record(events === require('internal/events') && typeof events.on === 'function' && loop === require('internal/loop'));
            """, 4, new MemoryMount(), rom);
        assertEquals(List.of(true, true, true, true), values);
    }

    @Test
    void import_resolves_files_like_node() throws Exception {
        var root = new MemoryMount()
            .addFile("home/dep.js", "export const dep = 'dep.js';")
            .addFile("home/dir/index.js", "export default 'dir/index.js';")
            .addFile("home/data.mjs", "export let count = 0; export function bump() { return ++count; }")
            .addFile("lib/later.js", "module.exports = 'on require.paths';");
        var values = run("prog.js", """
            import { record } from 'probe';
            import { dep } from './dep';
            import dir from './dir';
            import { bump } from '/home/data.mjs';
            record(dep + ', ' + dir);
            bump();
            let fresh;
            try { fresh = await import('./data.mjs?v=1'); } catch (e) { record('fresh import failed: ' + e.stack); }
            record('cached ' + bump() + ', fresh ' + fresh.bump());
            require.paths.push('/lib');
            record((await import('later')).default);
            try { await import('nowhere'); } catch (e) { record(e instanceof Error); }
            """, 4, root, new MemoryMount());
        assertEquals(List.of("dep.js, dir/index.js", "cached 2, fresh 1", "on require.paths", true), values);
    }

    @Test
    void commonjs_and_es_modules_require_each_other() throws Exception {
        var root = new MemoryMount()
            .addFile("home/esm.mjs", "export const value = 'from esm'; export default 'esm default'; globalThis.esmRuns = (globalThis.esmRuns || 0) + 1;")
            .addFile("home/syntax.js", "import { value } from './esm.mjs';\nexport const seen = value;")
            .addFile("home/cjs.js", """
                // A failure is the module's value, so that the assertion shows it.
                try {
                    const esm = require('./esm.mjs');
                    const syntax = require('./syntax');
                    const again = require.uncached('./esm.mjs');
                    module.exports = [esm.value, esm.default, syntax.seen, esm === require('./esm.mjs'), again !== esm, globalThis.esmRuns].join();
                } catch (e) {
                    module.exports = 'failed: ' + e.stack;
                }
                // An `export` in a string does not make an ES module.
                const text = `
                export default 1`;
                """);
        var values = run("prog.js", "require('probe').record(require('./cjs'));", 1, root, new MemoryMount());
        assertEquals(List.of("from esm,esm default,from esm,true,true,2"), values);
    }

    @Test
    void programs_may_await_at_the_top_level_and_main_may_be_async() throws Exception {
        var root = new MemoryMount();
        root.addFile("home/main.mjs", """
            import { record } from 'probe';
            export async function main(args, cwd) {
                await new Promise(resolve => setImmediate(resolve));
                record('main ' + args.length + ' ' + cwd);
            }
            """);
        var values = run("prog.mjs", """
            import { record } from 'probe';
            await new Promise(resolve => setImmediate(resolve));
            record('top level');
            require('internal/kernel').spawn({ program: '/home/main.mjs' });
            """, 2, root, new MemoryMount());
        assertEquals(List.of("top level", "main 0 /"), values);
    }

    @Test
    void a_missing_module_fails_the_import() throws Exception {
        var root = new MemoryMount().addFile("home/broken.mjs", "import 'missing'; ");
        var values = run("prog.js", """
            const { record } = require('probe');
            import('/home/broken.mjs').then(() => record('loaded'), e => record(String(e.message).includes('missing')));
            try { require('/home/broken.mjs'); } catch (e) { record(String(e.message).includes('missing')); }
            """, 2, root, new MemoryMount());
        assertEquals(List.of(true, true), values);
    }

    @Test
    void a_module_that_throws_fails_each_require_of_it() throws Exception {
        var root = new MemoryMount()
            .addFile("home/throws.mjs", "export const x = 1; throw new TypeError('boom');")
            .addFile("home/uses.mjs", "import { x } from './throws.mjs'; export const y = x;");
        var values = run("prog.mjs", """
            import { record } from 'probe';
            for (const path of ['/home/throws.mjs', '/home/throws.mjs', '/home/uses.mjs']) {
                try { require(path); record('loaded'); } catch (e) { record(e.name + ': ' + e.message); }
            }
            record('after');
            """, 4, root, new MemoryMount());
        assertEquals(List.of("TypeError: boom", "TypeError: boom", "TypeError: boom", "after"), values);
    }

    @Test
    void require_of_a_module_with_top_level_await_throws() throws Exception {
        var root = new MemoryMount().addFile("home/waits.mjs", "export let x = 1; await 0; x = 2;");
        var values = run("prog.mjs", """
            import { record } from 'probe';
            try { require('/home/waits.mjs'); record('loaded'); } catch (e) { record(e.code); }
            record(String((await import('/home/waits.mjs')).x));
            """, 2, root, new MemoryMount());
        assertEquals(List.of("ERR_REQUIRE_ASYNC_MODULE", "2"), values);
    }

    @Test
    void hooks_of_the_os_are_the_root_processes() throws Exception {
        var values = run("prog.js", """
            const { record } = require('probe');
            try { require('internal/kernel').handleSignals(); record('handled'); } catch (e) { record(e.code); }
            """, 1, new MemoryMount(), new MemoryMount());
        assertEquals(List.of("EPERM"), values);
    }

    @Test
    void rom_sources_are_kept_and_others_are_not() {
        var text = "module.exports = 1;";
        var first = ModuleSources.module("/rom/lib/kept.js", text, true);
        assertSame(first, ModuleSources.module("/rom/lib/kept.js", text, true), "a ROM module is parsed once");
        // A ROM directory in development may change: the new text is a new source.
        assertNotSame(first, ModuleSources.module("/rom/lib/kept.js", text + " ", true));
        ModuleSources.module("/home/user.js", text, false);
        assertNull(ModuleSources.kept("/home/user.js"), "other modules are left to GraalJS's own (weak) cache");
    }

    @Test
    void processes_share_the_rom_sources() throws Exception {
        var rom = new MemoryMount().addFile("lib/shared.js", "module.exports = 'shared';");
        var root = new MemoryMount().addFile("home/prog.js", "require('probe').record(require('/rom/lib/shared'));");
        var machine = boot(withRom(root, rom), """
            const kernel = require('internal/kernel');
            for (let i = 0; i < 3; i++) kernel.spawn({ program: '/home/prog.js' });
            """);
        assertNull(ModuleSources.kept("/rom/lib/shared.js"));
        runUntil(machine, 3);
        assertEquals(List.of("shared", "shared", "shared"), probe.values);
        // The processes loaded it through the kept source (GraalJS reuses its parse while the source is reachable).
        assertNotNull(ModuleSources.kept("/rom/lib/shared.js"));
        assertNull(ModuleSources.kept("/home/prog.js"));
    }
}
