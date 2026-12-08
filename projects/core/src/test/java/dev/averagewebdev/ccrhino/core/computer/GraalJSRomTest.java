// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 18.4: GraalJS's build of the ROM (native ES modules, {@code data/cc_rhino/js-graal}) means the same as Rhino's
 * (CommonJS, {@code data/cc_rhino/js}). Every ROM module and every program with a {@code main} is loaded on both
 * engines: on GraalJS every one must link (its imports exist), and what loads on both must have the same type, keys
 * and value types (what {@code require} returns on Rhino; on GraalJS the namespace or its {@code "module.exports"}).
 * A bare ROM module name gives the same object as its path; on GraalJS that is the default import, which is also what
 * {@code require} returns, as Babel's interop makes it on Rhino.
 *
 * <p>The ROM does not run on GraalJS yet: its {@code internal/kernel} lacks most of Rhino's (e.g. {@code signals()}, which
 * {@code internal/tty} calls while loading), so modules that fail while evaluating there (not while linking) are only
 * counted.
 */
class GraalJSRomTest {
    /** Lists the modules: {@code modules}, paths without {@code .js}. Hand-written JS: runs on Rhino too. */
    private static final String MODULES = """
        var fs = require('fs');
        if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');
        function walk(dir, out) {
            fs.readdirSync(dir).sort().forEach(function (name) {
                var path = dir + '/' + name;
                if (fs.statSync(path).isDirectory()) walk(path, out);
                else if (/\\.js$/.test(name)) out.push(path.slice(0, -3));
            });
            return out;
        }
        // Without the test bios's own module (ComputerBootstrap's /rom/lib/test).
        var modules = walk('/rom/lib', []).filter(function (path) { return path.indexOf('/rom/lib/test/') !== 0; });
        ['/rom/bin', '/rom/os/bin', '/rom/os/sbin', '/rom/games'].forEach(function (dir) {
            walk(dir, []).forEach(function (path) {
                // Only programs that just define things: one with top-level code would run.
                var text = fs.readFileSync(path + '.js', 'utf8');
                if (/export (async )?function main\\b|exports\\.main = /.test(text)) modules.push(path);
            });
        });
        """;

    /** Describes every module with {@code load(path)} / {@code loadBare(name)}, one line each in {@code /shapes.txt}. */
    private static final String SHAPES = """
        function shape(value) {
            var keys = Object.keys(value).sort().map(function (key) { return key + ':' + typeof value[key]; });
            return typeof value + ' esModule=' + Object.prototype.hasOwnProperty.call(value, '__esModule') +
                ' [' + keys.join(' ') + ']';
        }
        var lines = [];
        modules.forEach(function (path) {
            try {
                var value = load(path);
                var line = path + ' ' + shape(value);
                if (path.indexOf('/rom/lib/') === 0 && path.indexOf('/internal/') < 0) {
                    line += ' bare=' + (loadBare(path.slice('/rom/lib/'.length)) === value);
                }
                lines.push(line);
            } catch (e) {
                lines.push(path + ' ERROR ' + (e && e.name) + ': ' + String(e && e.message).split('\\n')[0]);
            }
        });
        fs.writeFileSync('/shapes.txt', lines.join('\\n'));
        """;

    private static final String RHINO_LOADER = """
        function load(path) { return require(path); }
        function loadBare(name) { return require(name); }
        """;

    /**
     * Loads with {@code import()}: a module that throws while evaluating rejects it, where {@code require} cannot report
     * it yet (see {@code GraalJSModulesTest.a_module_that_throws_fails_each_require_of_it}).
     */
    private static final String GRAALJS_LOADER = """
        const values = new Map(), errors = new Map(), bare = new Map();
        for (const path of modules) {
            try {
                const ns = await import(path + '.js');
                values.set(path, 'module.exports' in ns ? ns['module.exports'] : ns);
            } catch (e) {
                errors.set(path, e);
            }
        }
        for (const [path, value] of values) {
            // require(esm) gives the same value.
            if (require(path) !== value) throw new Error('require(' + path + ') is not its import');
            if (path.startsWith('/rom/lib/') && !path.includes('/internal/')) {
                bare.set(path.slice('/rom/lib/'.length), (await import(path.slice('/rom/lib/'.length))).default);
            }
        }
        function load(path) {
            if (errors.has(path)) throw errors.get(path);
            return values.get(path);
        }
        function loadBare(name) { return bare.get(name); }
        """;

    /**
     * GraalJS has no {@code internal/async} / {@code internal/parallel} (Phase 18.5 removes them from the ROM), which
     * many ROM modules import. Stand-ins on {@code require.paths} let them load; loading calls none of their functions.
     */
    private static final String RHINO_ONLY_STAND_IN = """
        module.exports = new Proxy({}, {
            get: (target, key) => typeof key !== 'string' ? undefined : () => {
                throw new Error('Rhino only until Phase 18.5: ' + key);
            },
        });
        """;

    /** A link error: a missing module or export, or a syntax error. */
    private static final Pattern LINK_ERROR = Pattern.compile("^ERROR (SyntaxError|.*Cannot find module)");

    @Test
    void romModulesMeanTheSameOnBothEngines() throws IOException {
        var rhino = new MemoryMount().addFile("test.js", MODULES + RHINO_LOADER + SHAPES);
        ComputerBootstrap.run(rhino, x -> {
        }, 60);

        var graal = new MemoryMount().addFile("test.mjs", "require.paths.unshift('/stand-ins');\n" + MODULES + GRAALJS_LOADER + SHAPES);
        for (var module : List.of("async", "parallel", "parallel/promises")) {
            graal.addFile("stand-ins/internal/" + module + ".js", RHINO_ONLY_STAND_IN);
        }
        ComputerBootstrap.runGraal(graal, 60);

        var expected = read(rhino);
        var actual = read(graal);
        assertEquals(expected.keySet(), actual.keySet(), "the same modules");

        var loadedOnBoth = 0;
        var notYetOnGraal = new ArrayList<String>();
        for (var entry : expected.entrySet()) {
            var module = entry.getKey();
            var graalLine = actual.get(module);
            if (entry.getValue().startsWith("ERROR")) {
                // A device's module (turtle, pocket, commands): missing on a plain computer either way.
                assertTrue(graalLine.startsWith("ERROR"), module + " loads on GraalJS only: " + graalLine);
            } else if (graalLine.startsWith("ERROR")) {
                assertFalse(LINK_ERROR.matcher(graalLine).find(), module + " does not link on GraalJS: " + graalLine);
                notYetOnGraal.add(module + " " + graalLine);
            } else {
                assertEquals(entry.getValue(), graalLine, module);
                loadedOnBoth++;
            }
        }
        assertTrue(loadedOnBoth >= 100, "ROM modules loaded on both engines: " + loadedOnBoth + "; not yet on GraalJS: " + notYetOnGraal);
        // Modules whose value or lazy members changed shape for native ES modules (Phase 18.4).
        for (var module : List.of("events", "timers", "timers/promises", "readline", "readline/promises", "util", "dns", "system", "peripheral", "rednet")) {
            assertFalse(actual.get("/rom/lib/" + module).startsWith("ERROR"), module + " loads on GraalJS: " + actual.get("/rom/lib/" + module));
        }
    }

    private static Map<String, String> read(MemoryMount mount) throws IOException {
        String text;
        try (var channel = mount.openForRead("shapes.txt")) {
            text = new String(Channels.newInputStream(channel).readAllBytes(), StandardCharsets.UTF_8);
        }
        var lines = new LinkedHashMap<String, String>();
        for (var line : text.split("\n")) {
            var space = line.indexOf(' ');
            lines.put(line.substring(0, space), line.substring(space + 1));
        }
        return lines;
    }
}
