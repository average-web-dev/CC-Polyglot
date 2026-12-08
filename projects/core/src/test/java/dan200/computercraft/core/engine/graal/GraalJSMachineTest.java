// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.engine.graal;

import dan200.computercraft.core.ComputerContext;
import dan200.computercraft.core.computer.Computer;
import dan200.computercraft.core.computer.mainthread.MainThread;
import dan200.computercraft.core.computer.mainthread.MainThreadConfig;
import dan200.computercraft.core.filesystem.MemoryMount;
import dan200.computercraft.core.terminal.Terminal;
import dan200.computercraft.test.core.computer.BasicEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The GraalJS prototype machine (#83) on a real computer: bios output, native modules, sandbox, runaway scripts. */
class GraalJSMachineTest {
    @Test
    @Timeout(60)
    void biosAndStartup() throws InterruptedException {
        var screen = run("""
            const fs = require('internal/fs');
            const system = require('internal/system');
            console.log('id', system.getComputerID(), 'exists', fs.existsSync('/startup.js'));
            fs.writeFileSync('/out.txt', 'written by graal');
            console.log('read', fs.readFileSync('/out.txt', 'utf8'));
            try { fs.readFileSync('/missing.txt', 'utf8'); } catch (e) { console.log('caught', e instanceof Error, e.code); }
            console.log('stat', fs.statSync('/out.txt').size);
            console.log('done');
            """, s -> s.contains("done") || s.contains("Error"));
        assertTrue(screen.contains("CC: Rhino on GraalJS"), screen);
        assertTrue(screen.contains("Running /startup.js"), screen);
        assertTrue(screen.contains("id 0 exists true"), screen);
        assertTrue(screen.contains("read written by graal"), screen);
        assertTrue(screen.contains("caught true ENOENT"), screen);
        assertTrue(screen.contains("stat 16"), screen);
        assertTrue(screen.contains("/startup.js finished"), screen);
    }

    @Test
    @Timeout(60)
    void sandbox() throws InterruptedException {
        var screen = run("""
            const names = ['Java', 'Packages', 'Polyglot', 'Graal', 'print', 'printErr', 'load', 'loadWithNewGlobal', 'quit'];
            console.log('globals', names.filter(n => typeof globalThis[n] !== 'undefined').join(',') || 'none');
            const fs = require('internal/fs');
            let host = 'none';
            try { host = typeof fs.readFileSync.getClass; } catch (e) { host = 'threw'; }
            console.log('host', host);
            let ev = 'ok';
            try { new Function('return 1')(); eval('1'); } catch (e) { ev = 'blocked'; }
            console.log('eval', ev);
            console.log('done');
            """, s -> s.contains("done") || s.contains("Error"));
        assertTrue(screen.contains("globals none"), screen);
        assertTrue(screen.contains("host undefined"), screen);
        assertTrue(screen.contains("done"), screen);
    }

    @Test
    void noHostClassLookup() {
        try (var context = GraalJSMachine.newContext()) {
            var result = context.eval("js", """
                (function () {
                    if (typeof Java === 'undefined') return 'no Java global';
                    try { Java.type('java.lang.System'); return 'lookup worked'; } catch (e) { return 'lookup refused'; }
                })()
                """).asString();
            assertTrue(result.equals("no Java global") || result.equals("lookup refused"), result);
        }
    }

    @Test
    @Timeout(60)
    void runawayScriptIsStopped() throws InterruptedException {
        var screen = run("console.log('looping'); while (true) {}", s -> s.contains("Too long without yielding"));
        assertTrue(screen.contains("Too long without yielding"), screen);
    }

    private static String run(String startup, Predicate<String> done) throws InterruptedException {
        var term = new Terminal(51, 19, true);
        var mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var environment = new BasicEnvironment(new MemoryMount().addFile("startup.js", startup)) {
            @Override
            public InputStream createResourceFile(String domain, String subPath) {
                // GraalJSMachine ignores the Rhino bios and loads its own.
                if (subPath.equals("js/bios.js")) return new ByteArrayInputStream(new byte[0]);
                return super.createResourceFile(domain, subPath);
            }
        };
        var context = ComputerContext.builder(environment).mainThreadScheduler(mainThread)
            .machineFactory(GraalJSMachine::new).build();
        var computer = new Computer(context, environment, term, 0);
        try {
            computer.turnOn();
            var screen = "";
            for (var tick = 0; tick < 20 * 30; tick++) {
                computer.tick();
                mainThread.tick();
                screen = screen(term);
                if (done.test(screen)) break;
                Thread.sleep(50);
            }
            computer.shutdown();
            return screen;
        } finally {
            context.ensureClosed(5, TimeUnit.SECONDS);
        }
    }

    private static String screen(Terminal term) {
        var out = new StringBuilder();
        for (var y = 0; y < term.getHeight(); y++) out.append(term.getLine(y).toString().stripTrailing()).append('\n');
        return out.toString();
    }
}
