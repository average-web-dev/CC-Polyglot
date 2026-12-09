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
 * Phase 18.4: GraalJS's build of the ROM (native ES modules, {@code data/cc_rhino/js-graal}) loads. Every ROM module and
 * every program with a {@code main} is imported: each must link (its imports exist) and evaluate, except the device
 * modules, which are missing on a plain computer. A bare ROM module name gives the same object as its path: the default
 * import, which is also what {@code require} returns.
 *
 * <p>Until 18.7b this compared the shapes with Rhino's build; since the ROM dropped its Rhino paths, Rhino's build no
 * longer boots and only GraalJS's is checked.
 */
class GraalJSRomTest {
    /** Lists the modules: {@code modules}, paths without {@code .js}. */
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

    /** The device modules' failure on a plain computer: their native module is missing. */
    private static final Pattern DEVICE_MISSING = Pattern.compile("^ERROR .*(turtle|pocket|commands)");

    @Test
    void romModulesLoadOnGraalJS() throws IOException {
        var graal = new MemoryMount().addFile("test.mjs", MODULES + GRAALJS_LOADER + SHAPES);
        ComputerBootstrap.runGraal(graal, 60);

        var loaded = 0;
        var failed = new ArrayList<String>();
        for (var entry : read(graal).entrySet()) {
            var line = entry.getValue();
            if (line.startsWith("ERROR")) {
                if (!DEVICE_MISSING.matcher(line).find()) failed.add(entry.getKey() + " " + line);
            } else {
                assertFalse(line.endsWith("bare=false"), entry.getKey() + " by name is not the module: " + line);
                loaded++;
            }
        }
        assertEquals(List.of(), failed, "ROM modules that do not load on GraalJS");
        assertTrue(loaded >= 100, "ROM modules loaded: " + loaded);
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
