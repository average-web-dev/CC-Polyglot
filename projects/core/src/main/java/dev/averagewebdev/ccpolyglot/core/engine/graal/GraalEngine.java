// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.host.truffle.TruffleEngine;
import org.graalvm.polyglot.Context;

import java.io.OutputStream;

/**
 * The GraalJS options of a process's context, on top of the Truffle sandbox ({@link TruffleEngine}), and the JS
 * warm-up. Phase 19.4 moves it to {@code lang.js}.
 */
public final class GraalEngine {
    static final String LANGUAGE = "js";

    /**
     * The most arguments {@code apply}, {@code Reflect.apply} and spread calls take.
     */
    static final int MAX_APPLY_ARGUMENTS = 500_000;

    private GraalEngine() {
    }

    /**
     * Create the shared engine and run some modern JS in a throwaway context, so that Truffle's and GraalJS's classes
     * are loaded and initialised before the first process starts.
     */
    public static void warmUp() {
        try (var context = newContext(OutputStream.nullOutputStream(), org.graalvm.polyglot.io.FileSystem.newDenyIOFileSystem())) {
            context.eval(LANGUAGE, WARM_UP_SCRIPT);
        }
    }

    private static final String WARM_UP_SCRIPT = """
        class Counter { #n = 0; static of(n) { let c = new Counter(); c.#n = n; return c; } get n() { return this.#n; } }
        async function* count(n) { for (let i = 0; i < n; i++) yield Counter.of(i).n; }
        let seen = [];
        (async () => { for await (let n of count(3)) seen.push({ n, s: `${n}`.padStart(2, '0') }); })();
        JSON.stringify([...new Map([['a', 1]])].concat(seen, [/w(ar)m/.exec('warm')?.[1]]));
        """;

    /**
     * A new context for one process, with the sandbox's and GraalJS's options. {@code out} receives what GraalJS itself
     * prints; {@code modules} is the only file system it sees (the computer's mounts, read-only), for its module loader.
     */
    static Context newContext(OutputStream out, org.graalvm.polyglot.io.FileSystem modules) {
        return TruffleEngine.newContext(LANGUAGE, out, modules)
            // No extra globals beyond ECMAScript (print, load, console, Polyglot, Java packages, Atomics.wait).
            .option("js.print", "false")
            .option("js.load", "false")
            .option("js.console", "false")
            .option("js.polyglot-builtin", "false")
            .option("js.polyglot-evalfile", "false")
            .option("js.java-package-globals", "false")
            .option("js.agent-can-block", "false")
            // require() of an ES module evaluates a module whose result is the namespace (GraalJSBinding.importSync); off,
            // the evaluation throws the module's error there and then.
            .option("js.esm-eval-returns-exports", "false")
            // The runtime takes Graal.setUnhandledPromiseRejectionHandler and deletes Graal (runtime.js).
            .option("js.graal-builtin", "true")
            .option("js.unhandled-rejections", "handler")
            // The host's locale and time zone are not the script's business.
            .option("js.locale", "en-US")
            .option("js.timezone", "UTC")
            // A single operation must not allocate an arbitrary amount of memory (#19): longer strings, larger buffers
            // and apply with a huge array-like throw a catchable RangeError.
            .option("js.string-length-limit", Integer.toString(CoreConfig.jsMaxStringLength))
            .option("js.max-typed-array-length", Integer.toString(CoreConfig.jsMaxArrayBufferSize))
            .option("js.max-apply-argument-length", Integer.toString(MAX_APPLY_ARGUMENTS))
            .build();
    }
}
