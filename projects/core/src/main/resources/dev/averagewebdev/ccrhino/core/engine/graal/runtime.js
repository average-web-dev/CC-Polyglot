// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The runtime of one GraalJS process (Phase 18.2): the globals (require, process, console, the timers) and the entry
// points the process's loop (GraalProcess) calls. `host` holds the process's host functions; it never leaves this
// closure, and every host function a script can reach is wrapped in a JS function by makeObject.
(function (host) {
    'use strict';

    const setUnhandledRejectionHandler = globalThis.Graal && globalThis.Graal.setUnhandledPromiseRejectionHandler;
    // GraalJS's non-standard globals: none of them reaches Java without host access, but scripts should not see them.
    for (const name of ['Java', 'Packages', 'java', 'javax', 'javafx', 'com', 'org', 'edu', 'net', 'Polyglot', 'Graal',
        'load', 'loadWithNewGlobal', 'print', 'printErr', 'console', 'quit', 'read', 'readbuffer', 'readline',
        'arguments']) {
        delete globalThis[name];
    }

    const defineValue = (target, name, value) =>
        Object.defineProperty(target, name, { value, writable: true, configurable: true, enumerable: false });

    // ── Host values ─────────────────────────────────────────────────────────────────────

    // The Java objects behind objects made by makeObject (their ids), so a handle passed back to Java (e.g. a TTY's
    // stream as a child's stdout) can be found again.
    const handles = new WeakMap();

    /** A plain object of JS functions around host functions (natives, returned objects), plus read-only properties. */
    function makeObject(names, fns, props, handle) {
        // Native modules have no prototype, as on Rhino (a getter on Object.prototype never sees one).
        const object = handle >= 0 ? {} : Object.create(null);
        if (handle >= 0) handles.set(object, handle);
        for (let i = 0; i < names.length; i++) {
            const fn = fns[i];
            const wrapper = (...args) => fn(...args);
            Object.defineProperty(wrapper, 'name', { value: names[i] });
            object[names[i]] = wrapper;
        }
        if (props) {
            for (const key of Object.keys(props)) {
                Object.defineProperty(object, key, { value: props[key], enumerable: true, writable: false, configurable: false });
            }
        }
        return object;
    }

    function nullProto(members) {
        return Object.assign(Object.create(null), members);
    }

    /** A JS function around one host function (an IFunction). */
    function makeFunction(name, fn) {
        const wrapper = (...args) => fn(...args);
        Object.defineProperty(wrapper, 'name', { value: name });
        return wrapper;
    }

    function bytesFromLatin1(text) {
        const length = text.length;
        const bytes = new Uint8Array(length);
        for (let i = 0; i < length; i++) bytes[i] = text.charCodeAt(i);
        return bytes;
    }

    // The kinds GraalValues converts: 0 nothing, 1 boolean, 2 number, 3 string, 4 array, 5 binary, 6 function, 7 object,
    // 8 a value that cannot be converted (symbol, bigint).
    function kindOf(value) {
        if (value === null || value === undefined) return 0;
        switch (typeof value) {
            case 'boolean': return 1;
            case 'number': return 2;
            case 'string': return 3;
            case 'function': return 6;
            case 'object':
                if (Array.isArray(value)) return 4;
                if (value instanceof ArrayBuffer || ArrayBuffer.isView(value)) return 5;
                if (typeof SharedArrayBuffer === 'function' && value instanceof SharedArrayBuffer) return 5;
                return 7;
            default: return 8;
        }
    }

    /** [buffer, offset, length] of binary data (an ArrayBuffer, a typed array or a DataView). */
    function binaryOf(value) {
        if (ArrayBuffer.isView(value)) return [value.buffer, value.byteOffset, value.byteLength];
        return [value, 0, value.byteLength];
    }

    /**
     * The own enumerable data properties of an object or array, as [key, value, key, value, …]: accessors are skipped,
     * so no user code runs while a value is converted. Array indices are numbers, the length comes first for arrays.
     */
    function entriesOf(value) {
        const array = Array.isArray(value);
        const out = array ? [value.length] : [];
        for (const key of Object.keys(value)) {
            if (array && !(String(key >>> 0) === key && (key >>> 0) < value.length)) continue;
            const descriptor = Object.getOwnPropertyDescriptor(value, key);
            if (!descriptor || !('value' in descriptor)) continue;
            out.push(key, descriptor.value);
        }
        return out;
    }

    function makeError(message, props, name) {
        const Type = name === 'RangeError' ? RangeError : name === 'TypeError' ? TypeError : Error;
        const error = new Type(message);
        if (name && name !== 'RangeError' && name !== 'TypeError' && name !== 'Error') {
            Object.defineProperty(error, 'name', { value: name, writable: true, configurable: true, enumerable: false });
        }
        if (props) Object.assign(error, props);
        return error;
    }

    function describe(error) {
        try {
            if (error instanceof Error) {
                const stack = typeof error.stack === 'string' ? error.stack : '';
                return stack.length > 0 ? stack : String(error);
            }
            return String(error);
        } catch (e) {
            return 'Error';
        }
    }

    // ── Promises of /promises calls ───────────────────────────────────────────────────

    const pending = new Map();

    function deferred(id) {
        return new Promise((resolve, reject) => pending.set(id, { resolve, reject }));
    }

    function settle(id, ok, value) {
        const entry = pending.get(id);
        if (!entry) return;
        pending.delete(id);
        if (ok) entry.resolve(value); else entry.reject(value);
    }

    // ── Events (internal/events) ──────────────────────────────────────────────────────

    const listeners = new Map();

    function addListener(event, fn, once) {
        if (typeof fn !== 'function') throw makeError(`The "listener" argument must be of type function`, { code: 'ERR_INVALID_ARG_TYPE' }, 'TypeError');
        event = String(event);
        let list = listeners.get(event);
        if (!list) listeners.set(event, list = []);
        list.push({ fn, once });
        if (list.length === 1) host.listen(event, true);
    }

    function removeListener(event, fn) {
        event = String(event);
        const list = listeners.get(event);
        if (!list) return;
        const index = list.findLastIndex(entry => entry.fn === fn);
        if (index < 0) return;
        list.splice(index, 1);
        if (list.length === 0) {
            listeners.delete(event);
            host.listen(event, false);
        }
    }

    function callListeners(event, args) {
        const list = listeners.get(event);
        if (!list) return false;
        for (const entry of list.slice()) {
            if (entry.once) removeListener(event, entry.fn);
            entry.fn(...args);
        }
        return true;
    }

    function emit(event, ...args) {
        event = String(event);
        if (host.isNativeEvent(event)) {
            throw makeError(`Cannot emit the native event '${event}'`, { code: 'ERR_RESERVED_EVENT' }, 'Error');
        }
        // Other processes get copies, made before any listener runs (an uncloneable value throws here).
        const others = host.emitOthers(event, args);
        const local = callListeners(event, args);
        return local || others;
    }

    const immediates = new Map();

    function setImmediateCallback(fn, args) {
        if (typeof fn !== 'function') throw makeError(`The "callback" argument must be of type function`, { code: 'ERR_INVALID_ARG_TYPE' }, 'TypeError');
        const id = host.immediate();
        immediates.set(id, { fn, args });
        return id;
    }

    function clearImmediateCallback(id) {
        if (immediates.delete(id)) host.clearImmediate(id);
    }

    function queueMicrotaskCallback(fn) {
        if (typeof fn !== 'function') throw makeError(`The "callback" argument must be of type function`, { code: 'ERR_INVALID_ARG_TYPE' }, 'TypeError');
        // A throw in a microtask is an uncaught exception, not a rejection.
        Promise.resolve().then(() => {
            try {
                fn();
            } catch (e) {
                host.uncaught(e);
            }
        });
    }

    const events = nullProto({
        on: (event, fn) => { addListener(event, fn, false); },
        once: (event, fn) => { addListener(event, fn, true); },
        off: (event, fn) => { removeListener(event, fn); },
        listenerCount: event => { const list = listeners.get(String(event)); return list ? list.length : 0; },
        emit,
        queueMicrotask: queueMicrotaskCallback,
        setImmediate: fn => setImmediateCallback(fn, []),
        clearImmediate: clearImmediateCallback,
    });
    const eventsPromises = Object.assign(Object.create(null), events, { emit: (event, ...args) => {
        try {
            return Promise.resolve(emit(event, ...args));
        } catch (e) {
            return Promise.reject(e);
        }
    } });

    // ── Timers (internal/loop) ───────────────────────────────────────────────────────

    const timers = new Map();

    const loop = nullProto({
        schedule(fn, ticks, repeat, ref, reuse) {
            if (typeof fn !== 'function') throw makeError('bad argument #1 (function expected, got ' + typeof fn + ')', null, 'TypeError');
            const id = host.timerStart(Math.max(1, Math.min(2147483647, Math.ceil(Number(ticks) || 1))), !!repeat, ref !== false, reuse | 0);
            timers.set(id, fn);
            return id;
        },
        cancel(id) {
            timers.delete(id);
            return host.timerCancel(id);
        },
        refresh: id => host.timerRefresh(id),
        ref: (id, flag) => { host.timerRef(id, !!flag); },
        handle: () => host.handle(),
        handleRef: (id, flag) => { host.handleRef(id, !!flag); },
        handleClose: id => { host.handleClose(id); },
    });

    const MS_PER_TICK = 50;

    class Timeout {
        #id;
        #fn;
        #ref = true;
        #repeat;
        #ticks;

        constructor(fn, ms, args, repeat) {
            if (typeof fn !== 'function') throw makeError(`The "callback" argument must be of type function`, { code: 'ERR_INVALID_ARG_TYPE' }, 'TypeError');
            const delay = Number(ms);
            this.#ticks = Number.isFinite(delay) && delay > 0 ? Math.ceil(delay / MS_PER_TICK) : 1;
            this.#repeat = repeat;
            this.#fn = () => fn(...args);
            this.#id = loop.schedule(this.#fn, this.#ticks, repeat, true, 0);
            if (!repeat) {
                // A one-shot timer is gone once it ran.
                const run = this.#fn;
                timers.set(this.#id, () => run());
            }
        }

        ref() { this.#ref = true; loop.ref(this.#id, true); return this; }
        unref() { this.#ref = false; loop.ref(this.#id, false); return this; }
        hasRef() { return this.#ref; }
        refresh() {
            if (!host.timerRefresh(this.#id)) {
                this.#id = loop.schedule(this.#fn, this.#ticks, this.#repeat, this.#ref, this.#id);
            }
            return this;
        }
        close() { loop.cancel(this.#id); return this; }
        [Symbol.toPrimitive]() { return this.#id; }
    }

    class Immediate {
        #id;
        constructor(id) { this.#id = id; }
        ref() { return this; }
        unref() { return this; }
        hasRef() { return true; }
        [Symbol.toPrimitive]() { return this.#id; }
    }

    const timerId = timer => (timer instanceof Timeout || timer instanceof Immediate) ? +timer : Number(timer);

    defineValue(globalThis, 'setTimeout', (fn, ms, ...args) => new Timeout(fn, ms, args, false));
    defineValue(globalThis, 'setInterval', (fn, ms, ...args) => new Timeout(fn, ms, args, true));
    defineValue(globalThis, 'clearTimeout', timer => { if (timer != null) loop.cancel(timerId(timer)); });
    defineValue(globalThis, 'clearInterval', timer => { if (timer != null) loop.cancel(timerId(timer)); });
    defineValue(globalThis, 'setImmediate', (fn, ...args) => new Immediate(setImmediateCallback(fn, args)));
    defineValue(globalThis, 'clearImmediate', immediate => { if (immediate != null) clearImmediateCallback(timerId(immediate)); });
    defineValue(globalThis, 'queueMicrotask', queueMicrotaskCallback);

    // ── Modules (the smallest loader; Phase 18.3 decides between CommonJS and ES modules) ──────

    const cache = new Map();
    let paths = ['/rom/lib'];
    const engineModules = new Map([
        ['internal/events', events],
        ['internal/events/promises', eventsPromises],
        ['internal/loop', loop],
    ]);

    function execute(resolved, cached) {
        const module = { exports: {}, id: resolved.path, filename: resolved.path, loaded: false };
        if (cached) cache.set(resolved.path, module);
        try {
            const fn = host.compile(resolved.path);
            fn.call(module.exports, module, module.exports, makeRequire(resolved.dir), resolved.path, resolved.dir);
        } catch (e) {
            if (cached) cache.delete(resolved.path);
            throw e;
        }
        module.loaded = true;
        return module.exports;
    }

    function load(id, dir, uncached) {
        id = String(id);
        const engine = engineModules.get(id);
        if (engine !== undefined) return engine;
        const resolved = host.resolve(id, dir, paths.map(String));
        if (resolved.native !== undefined) return host.native(resolved.native);
        if (!uncached) {
            const cached = cache.get(resolved.path);
            if (cached) return cached.exports;
        }
        return execute(resolved, !uncached);
    }

    function makeRequire(dir) {
        const require = id => load(id, dir, false);
        require.uncached = id => load(id, dir, true);
        require.resolve = id => {
            const resolved = host.resolve(String(id), dir, paths.map(String));
            // As on Rhino: the file system's path, without the leading slash.
            return resolved.native !== undefined ? resolved.native : resolved.path.substring(1);
        };
        Object.defineProperty(require, 'paths', {
            get: () => paths,
            set: value => { paths = value; },
            enumerable: true, configurable: true,
        });
        Object.defineProperty(require, 'cache', { get: () => cache, enumerable: false, configurable: true });
        return require;
    }

    defineValue(globalThis, 'require', makeRequire(''));

    // ── process and console ───────────────────────────────────────────────────────────

    const info = JSON.parse(host.info());
    const processListeners = new Map();
    let exiting = false;

    function addProcessListener(event, fn, once) {
        if (typeof fn !== 'function') throw makeError(`The "listener" argument must be of type function`, { code: 'ERR_INVALID_ARG_TYPE' }, 'TypeError');
        event = String(event);
        let list = processListeners.get(event);
        if (!list) processListeners.set(event, list = []);
        list.push({ fn, once });
        if (list.length === 1 && event.startsWith('SIG')) host.catchSignal(event, true);
        return process;
    }

    function removeProcessListener(event, fn) {
        event = String(event);
        const list = processListeners.get(event);
        if (!list) return process;
        const index = list.findLastIndex(entry => entry.fn === fn);
        if (index >= 0) list.splice(index, 1);
        if (list.length === 0) {
            processListeners.delete(event);
            if (event.startsWith('SIG')) host.catchSignal(event, false);
        }
        return process;
    }

    function emitProcess(event, args) {
        const list = processListeners.get(event);
        if (!list) return false;
        for (const entry of list.slice()) {
            if (entry.once) removeProcessListener(event, entry.fn);
            entry.fn(...args);
        }
        return true;
    }

    const stream = fd => ({
        fd,
        isTTY: false,
        write(chunk, encoding, callback) {
            if (typeof encoding === 'function') callback = encoding;
            host.write(fd, typeof chunk === 'string' ? chunk : String(chunk));
            if (typeof callback === 'function') queueMicrotaskCallback(callback);
            return true;
        },
    });

    const process = {
        pid: info.pid,
        ppid: info.ppid,
        argv: Array.from(info.argv),
        argv0: info.argv.length > 0 ? info.argv[0] : '',
        env: Object.assign({}, info.env),
        platform: 'computercraft',
        exitCode: undefined,
        stdout: stream(1),
        stderr: stream(2),
        cwd: () => info.cwd,
        exit(code) {
            if (code !== undefined) process.exitCode = code;
            exitNow();
        },
        kill(pid, signal) {
            return host.kill(Number(pid), signal === undefined ? 'SIGTERM' : signal);
        },
        nextTick(fn, ...args) {
            queueMicrotaskCallback(() => fn(...args));
        },
        on: (event, fn) => addProcessListener(event, fn, false),
        addListener: (event, fn) => addProcessListener(event, fn, false),
        once: (event, fn) => addProcessListener(event, fn, true),
        off: (event, fn) => removeProcessListener(event, fn),
        removeListener: (event, fn) => removeProcessListener(event, fn),
        emit: (event, ...args) => emitProcess(String(event), args),
        listenerCount: event => { const list = processListeners.get(String(event)); return list ? list.length : 0; },
    };
    defineValue(globalThis, 'process', process);

    function exitCode() {
        const code = Number(process.exitCode);
        return Number.isInteger(code) ? code : 0;
    }

    /** process.exit: the 'exit' listeners run now, then the process ends without returning (Node). */
    function exitNow() {
        if (!exiting) {
            exiting = true;
            host.exiting();
            runExitListeners(exitCode());
        }
        host.exitNow(exitCode());
    }

    function runExitListeners(code) {
        const list = processListeners.get('exit');
        if (!list) return;
        for (const entry of list.slice()) {
            try {
                entry.fn(code);
            } catch (e) {
                host.write(2, describe(e) + '\n');
                process.exitCode = 1;
            }
        }
    }

    const format = value => {
        if (typeof value === 'string') return value;
        if (value instanceof Error) return describe(value);
        try {
            const json = JSON.stringify(value);
            return json === undefined ? String(value) : json;
        } catch (e) {
            return String(value);
        }
    };
    const log = fd => (...args) => { host.write(fd, args.map(format).join(' ') + '\n'); };
    defineValue(globalThis, 'console', {
        log: log(1), info: log(1), debug: log(1), warn: log(2), error: log(2),
    });

    if (typeof setUnhandledRejectionHandler === 'function') {
        setUnhandledRejectionHandler(reason => host.unhandled(reason));
    }

    // ── Entry points of the loop ──────────────────────────────────────────────────────

    return {
        makeObject, makeFunction, bytesFromLatin1, kindOf, binaryOf, entriesOf, makeError, describe, deferred,
        // Taken before any script runs: scripts may replace the global one.
        freeze: Object.freeze,
        newObject: () => ({}),
        newArray: length => new Array(length),
        undefined: undefined,
        handleOf: value => (value !== null && typeof value === 'object' && handles.has(value)) ? handles.get(value) : -1,
        resolved: value => Promise.resolve(value),
        rejected: error => Promise.reject(error),
        /** Run a script (the bios) in the global scope. */
        script: fn => { fn(); },

        /** Run a program: its module, then its exported main(args, cwd) (which may return a promise). */
        main(path) {
            const exports = require.uncached(path);
            const main = exports && typeof exports === 'object' || typeof exports === 'function' ? exports.main : undefined;
            if (typeof main !== 'function') return;
            const result = main(process.argv.slice(2), process.cwd());
            if (result && typeof result.then === 'function') {
                const handle = loop.handle();
                result.then(() => loop.handleClose(handle), e => { loop.handleClose(handle); host.uncaught(e); });
            }
        },
        event(name, args) { callListeners(name, args); },
        timer(id) {
            const fn = timers.get(id);
            if (fn === undefined) return;
            if (!host.timerPending(id)) timers.delete(id);
            fn();
        },
        immediate(id) {
            const entry = immediates.get(id);
            if (!entry) return;
            immediates.delete(id);
            entry.fn(...entry.args);
        },
        settle,
        signal(name, number) { emitProcess(name, [name, number]); },
        /**
         * The process is ending with `code` (negative: its natural end, with process.exitCode): run the 'exit'
         * listeners once; the final exit code.
         */
        exit(code) {
            if (!exiting) {
                exiting = true;
                if (code >= 0) process.exitCode = code;
                runExitListeners(exitCode());
            }
            return exitCode();
        },
        exitCode,
        engineModule: name => engineModules.get(name),
    };
})
