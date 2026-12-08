// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package bench;

/** One JS engine under test. Every engine runs the same JS loader, ROM files and workloads. */
public interface Engine extends AutoCloseable {
    /** A fresh context (a computer, or a process in design (b)) with the module loader installed. */
    Ctx newContext();

    /** The suspend/resume mechanisms this engine supports (see {@link Ctx#suspendResume}). */
    java.util.List<String> suspendModes();

    @Override
    void close();

    interface Ctx extends AutoCloseable {
        /** {@code require(id)} through the shared JS loader; returns the module's exports (engine-specific handle). */
        Object require(String id);

        /** {@code require.uncached(id)}: loads the module afresh without caching it (how bash starts a program). */
        Object requireUncached(String id);

        /**
         * Call {@code module.run()} once and drain the microtasks. A result object with a {@code done} property
         * (async workloads) must be done afterwards.
         */
        double run(Object module);

        /**
         * Perform {@code n} suspend/resume round trips with the given mechanism and return the elapsed nanoseconds.
         * A round trip is: JS calls a host operation that does not complete immediately, the host completes it later
         * (from a later call, or from another thread), and the JS code continues with the result.
         */
        long suspendResume(String mode, int n) throws Exception;

        /**
         * Design (b): runs {@link #BLOCKING_LOOP_JS} for {@code module} on a virtual thread of its own. The script blocks
         * in a host call ({@code __wait()}) until {@link Blocked#step} hands it the next event; returns once it waits.
         */
        Blocked startBlocking(Object module) throws InterruptedException;

        @Override
        void close();
    }

    /** A program that waits for an event in a blocking host call and handles it (the tick workload's {@code run}). */
    String BLOCKING_LOOP_JS = "(function (m) { var n = 0; while (__wait()) n += m.run(); return n; })";

    /** A context running {@link #BLOCKING_LOOP_JS} on its own virtual thread. */
    final class Blocked {
        private final Thread thread;
        private final java.util.concurrent.SynchronousQueue<Object> ready;
        private final java.util.concurrent.SynchronousQueue<Boolean> go;

        private Blocked(Thread thread, java.util.concurrent.SynchronousQueue<Object> ready, java.util.concurrent.SynchronousQueue<Boolean> go) {
            this.thread = thread;
            this.ready = ready;
            this.go = go;
        }

        /** Waits until the script blocks for the first time. */
        static Blocked start(Thread thread, java.util.concurrent.SynchronousQueue<Object> ready,
                             java.util.concurrent.SynchronousQueue<Boolean> go) throws InterruptedException {
            ready.take();
            return new Blocked(thread, ready, go);
        }

        /** Delivers one event and waits until the script blocks again. */
        public void step() throws InterruptedException {
            go.put(Boolean.TRUE);
            ready.take();
        }

        /** Ends the loop and waits for the thread. */
        public void stop() throws InterruptedException {
            go.put(Boolean.FALSE);
            thread.join();
        }
    }

    /** The JS {@code require} implementation shared by all engines (a simplified {@code JSMachine.REQUIRE_SETUP_JS}). */
    String LOADER_JS = """
        (function (read, compile) {
            var stubs = {
                process: { cwd: function () { return '/home'; }, env: { HOME: '/home', PATH: '/rom/bin' }, platform: 'cc',
                           argv: ['js', 'bench'], emitWarning: function () {} },
                fs: {}, peripheral: {}, tty: {}, 'internal/codec': {}, 'internal/events': {}, 'internal/system': {},
                'internal/loop': {}
            };
            var cache = {};
            function dirname(p) { var i = p.lastIndexOf('/'); return i <= 0 ? '/' : p.substring(0, i); }
            function require(id) {
                if (id.indexOf('node:') === 0) id = id.substring(5);
                if (Object.prototype.hasOwnProperty.call(stubs, id)) return stubs[id];
                var path = id === 'babel-helpers' ? '/babel-helpers' : id.charAt(0) === '/' ? id : '/rom/lib/' + id;
                var cached = cache[path];
                if (cached) return cached.exports;
                var src = read(path);
                // Native modules the bench has no implementation for (e.g. internal/pty): an empty stub.
                if (src == null && id.indexOf('internal/') === 0) return stubs[id] = {};
                if (src == null) throw new Error("Cannot find module '" + id + "'");
                var module = { exports: {}, id: path, filename: path };
                cache[path] = module;
                try {
                    compile(String(src), path)(module, module.exports, require, path, dirname(path));
                } catch (e) {
                    delete cache[path];
                    throw e;
                }
                return module.exports;
            }
            // How bash loads a program: fresh every run, its own dependencies from the cache.
            require.uncached = function (id) {
                var path = id.charAt(0) === '/' ? id : '/rom/lib/' + id;
                var src = read(path);
                if (src == null) throw new Error("Cannot find module '" + id + "'");
                var module = { exports: {}, id: path, filename: path };
                compile(String(src), path)(module, module.exports, require, path, dirname(path));
                return module.exports;
            };
            return require;
        })
        """;

    /** The module wrapper, as {@code JSRequire} compiles modules (Rhino compiles it as a function instead). */
    String WRAP_PREFIX = "(function (module, exports, require, __filename, __dirname) {";
    String WRAP_SUFFIX = "\n})";
}
