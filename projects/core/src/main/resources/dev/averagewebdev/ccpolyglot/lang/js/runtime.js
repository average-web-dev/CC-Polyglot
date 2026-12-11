// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The runtime of one GraalJS process (Phase 18.2): the globals (require, process, console, the timers) and the entry
// points the process's loop (HostProcess) calls. `host` holds the process's host functions; it never leaves this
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

    // The intrinsics the runtime relies on, taken before any script runs: scripts may replace the globals and patch
    // the prototypes, and none of that may run during a conversion or forge a handle.
    const { apply } = Reflect;
    const { isArray } = Array;
    const { create, defineProperty, freeze, getOwnPropertyDescriptor, keys: objectKeys } = Object;
    const PromiseIntrinsic = Promise;
    const promiseThen = Promise.prototype.then;
    const promiseResolve = value => apply(Promise.resolve, PromiseIntrinsic, [value]);
    const promiseReject = value => apply(Promise.reject, PromiseIntrinsic, [value]);
    const MapIntrinsic = Map;
    const mapGet = Map.prototype.get, mapSet = Map.prototype.set, mapDelete = Map.prototype.delete;
    const mapForEach = Map.prototype.forEach, mapSize = getOwnPropertyDescriptor(Map.prototype, 'size').get;
    const SetIntrinsic = Set;
    const setAdd = Set.prototype.add, setForEach = Set.prototype.forEach;
    const setSize = getOwnPropertyDescriptor(Set.prototype, 'size').get;
    const WeakMapIntrinsic = WeakMap;
    const weakMapGet = WeakMap.prototype.get, weakMapSet = WeakMap.prototype.set, weakMapHas = WeakMap.prototype.has;
    const Uint8ArrayIntrinsic = Uint8Array;
    const fromBase64 = typeof Uint8Array.fromBase64 === 'function' ? Uint8Array.fromBase64 : null;
    const stringCharCodeAt = String.prototype.charCodeAt;
    // Views are read through the engine's own getters (they check the internal slots), never through properties.
    const { isView } = ArrayBuffer;
    const typedArrayProto = Object.getPrototypeOf(Uint8Array.prototype);
    const getter = (proto, name) => getOwnPropertyDescriptor(proto, name).get;
    const typedArrayTag = getter(typedArrayProto, Symbol.toStringTag);
    const typedArrayBuffer = getter(typedArrayProto, 'buffer');
    const typedArrayOffset = getter(typedArrayProto, 'byteOffset');
    const typedArrayLength = getter(typedArrayProto, 'byteLength');
    const dataViewBuffer = getter(DataView.prototype, 'buffer');
    const dataViewOffset = getter(DataView.prototype, 'byteOffset');
    const dataViewLength = getter(DataView.prototype, 'byteLength');

    const defineValue = (target, name, value) =>
        defineProperty(target, name, { value, writable: true, configurable: true, enumerable: false });
    const defineData = (target, name, value) =>
        defineProperty(target, name, { value, writable: true, configurable: true, enumerable: true });

    // ── BigInt conversions under the string length limit ────────────────────────────────

    // GraalJS checks js.string-length-limit where it builds strings from strings, but not where it turns a BigInt into
    // digits: `(2n ** 10000000n).toString()` would return 3 M of them past a 1 Mi limit. The two methods throw the
    // engine's RangeError instead, before converting when the digits are sure to be too many. Implicit conversions
    // (String(big), property keys) never reach a JS function, so they stay unchecked (JS_MIGRATION.md 18.6).
    {
        const maxLength = host.stringLengthLimit;
        const BigIntIntrinsic = BigInt;
        const bigIntValueOf = BigInt.prototype.valueOf;
        const bigIntToString = BigInt.prototype.toString;
        const bigIntToLocaleString = BigInt.prototype.toLocaleString;
        const { floor, log2, trunc } = Math;
        // A BigInt within ±2 ** safeBits has at most maxLength characters in any radix, sign included.
        const safeBits = BigIntIntrinsic(maxLength - 2);
        const invalidLength = () => new RangeError('Invalid string length');

        /** The bit length of `value` > 0n, known to have more than `low` bits. */
        const bitLength = (value, low) => {
            let high = low * 2;
            while ((value >> BigIntIntrinsic(high)) !== 0n) {
                low = high;
                high *= 2;
            }
            while (high - low > 1) {
                const middle = floor((low + high) / 2);
                if ((value >> BigIntIntrinsic(middle)) !== 0n) low = middle; else high = middle;
            }
            return high;
        };

        /** Whether `value` outside ±2 ** safeBits surely has more than maxLength characters in `radix` (2–36). */
        const surelyTooLong = (value, radix) => {
            const sign = value < 0n ? 1 : 0;
            // |value| >= 2 ** (bits - 1), so it has at least this many digits; the margin absorbs rounding.
            return floor((bitLength(sign ? -value : value, maxLength - 2) - 1) / log2(radix)) + 1 + sign > maxLength + 1;
        };

        /** The BigInt behind `self`, or null when it is none. */
        const thisBigInt = self => {
            if (typeof self === 'bigint') return self;
            try {
                return apply(bigIntValueOf, self, []);
            } catch {
                return null;
            }
        };

        const methods = {
            toString() {
                const value = thisBigInt(this);
                // Not a BigInt: the builtin throws its own TypeError.
                if (value === null) return apply(bigIntToString, this, arguments);
                const high = value >> safeBits;
                if (high === 0n || high === -1n) return apply(bigIntToString, value, arguments);

                const radix = arguments[0] === undefined ? 10 : trunc(+arguments[0]);
                if (radix >= 2 && radix <= 36 && surelyTooLong(value, radix)) throw invalidLength();
                const text = apply(bigIntToString, value, [radix]);
                if (text.length > maxLength) throw invalidLength();
                return text;
            },
            toLocaleString() {
                // Without options every decimal digit is written, so a value with too many fails before ICU formats it
                // (seconds for 100 000 digits). Options may ask for a short notation: those are formatted and checked.
                if (arguments[1] === undefined) {
                    const value = thisBigInt(this);
                    if (value !== null) {
                        const high = value >> safeBits;
                        if (high !== 0n && high !== -1n && surelyTooLong(value, 10)) throw invalidLength();
                    }
                }
                const text = apply(bigIntToLocaleString, this, arguments);
                if (text.length > maxLength) throw invalidLength();
                return text;
            },
        };
        defineValue(BigInt.prototype, 'toString', methods.toString);
        defineValue(BigInt.prototype, 'toLocaleString', methods.toLocaleString);
    }

    // ── Host values ─────────────────────────────────────────────────────────────────────

    // The Java objects behind objects made by makeObject (their ids), so a handle passed back to Java (e.g. a TTY's
    // stream as a child's stdout) can be found again.
    const handles = new WeakMapIntrinsic();

    /** A plain object of JS functions around host functions (natives, returned objects), plus read-only properties. */
    function makeObject(names, fns, props, handle) {
        // Native modules have no prototype (a getter on Object.prototype never sees one).
        const object = handle >= 0 ? {} : create(null);
        if (handle >= 0) apply(weakMapSet, handles, [object, handle]);
        for (let i = 0; i < names.length; i++) {
            const fn = fns[i];
            const wrapper = (...args) => fn(...args);
            defineProperty(wrapper, 'name', { value: names[i] });
            defineData(object, names[i], wrapper);
        }
        if (props) {
            const names = objectKeys(props);
            for (let i = 0; i < names.length; i++) {
                defineProperty(object, names[i], { value: props[names[i]], enumerable: true, writable: false, configurable: false });
            }
        }
        return object;
    }

    function nullProto(members) {
        return Object.assign(create(null), members);
    }

    /** Own data properties, defined rather than set: no setter on Object.prototype runs, `__proto__` is a key. */
    function defineAll(object, names, values) {
        for (let i = 0; i < names.length; i++) defineData(object, names[i], values[i]);
        return object;
    }

    function fillArray(array, values, length) {
        for (let i = 0; i < values.length; i++) {
            if (values[i] !== undefined) defineData(array, i, values[i]);
        }
        array.length = length;
        return array;
    }

    /** A JS function around one host function (an IFunction). */
    function makeFunction(name, fn) {
        const wrapper = (...args) => fn(...args);
        defineProperty(wrapper, 'name', { value: name });
        return wrapper;
    }

    /** Binary data from Java: base64 (decoded by a builtin), or Latin-1 where the builtin is missing. */
    function bytesFrom(text, base64) {
        if (base64) return apply(fromBase64, Uint8ArrayIntrinsic, [text]);
        const length = text.length;
        const bytes = new Uint8ArrayIntrinsic(length);
        for (let i = 0; i < length; i++) bytes[i] = apply(stringCharCodeAt, text, [i]);
        return bytes;
    }

    // The kinds JsValues converts: 0 nothing, 1 boolean, 2 number, 3 string, 4 array, 5 a typed array or DataView,
    // 6 function, 7 object, 8 a value that cannot be converted (symbol, bigint), 9 a native object (makeObject with a
    // handle), 10 a Map, 11 a Set. Binary data is recognised in Java (its interop buffer).
    /** Whether `value` is a Map (its brand, not its prototype: a subclass or another prototype does not matter). */
    function isMap(value) {
        try {
            apply(mapSize, value, []);
            return true;
        } catch {
            return false;
        }
    }

    function isSet(value) {
        try {
            apply(setSize, value, []);
            return true;
        } catch {
            return false;
        }
    }

    /** The entries of a Map as [key, value, key, value, …]. */
    function mapEntriesOf(value) {
        const out = [];
        apply(mapForEach, value, [(item, key) => {
            defineData(out, out.length, key);
            defineData(out, out.length, item);
        }]);
        return out;
    }

    /** The items of a Set. */
    function setItemsOf(value) {
        const out = [];
        apply(setForEach, value, [item => defineData(out, out.length, item)]);
        return out;
    }

    function newMap(keys, values) {
        const map = new MapIntrinsic();
        for (let i = 0; i < keys.length; i++) apply(mapSet, map, [keys[i], values[i]]);
        return map;
    }

    function newSet(items) {
        const set = new SetIntrinsic();
        for (let i = 0; i < items.length; i++) apply(setAdd, set, [items[i]]);
        return set;
    }

    /** [buffer, byteOffset, byteLength] of a typed array or DataView. */
    function viewOf(value) {
        return apply(typedArrayTag, value, []) !== undefined
            ? [apply(typedArrayBuffer, value, []), apply(typedArrayOffset, value, []), apply(typedArrayLength, value, [])]
            : [apply(dataViewBuffer, value, []), apply(dataViewOffset, value, []), apply(dataViewLength, value, [])];
    }

    function kindOf(value) {
        if (value === null || value === undefined) return 0;
        switch (typeof value) {
            case 'boolean': return 1;
            case 'number': return 2;
            case 'string': return 3;
            case 'function': return 6;
            case 'object':
                return isArray(value) ? 4 : isView(value) ? 5 : apply(weakMapHas, handles, [value]) ? 9
                    : isMap(value) ? 10 : isSet(value) ? 11 : 7;
            default: return 8;
        }
    }

    /**
     * The own enumerable data properties of an object or array, as [key, value, key, value, …]: accessors are skipped,
     * so no user code runs while a value is converted. Array indices are numbers, the length comes first for arrays.
     */
    function entriesOf(value) {
        const array = isArray(value);
        const length = array ? getOwnPropertyDescriptor(value, 'length').value : 0;
        const out = array ? [length] : [];
        const names = objectKeys(value);
        for (let i = 0; i < names.length; i++) {
            const key = names[i];
            if (array && !(String(key >>> 0) === key && (key >>> 0) < length)) continue;
            const descriptor = getOwnPropertyDescriptor(value, key);
            if (!descriptor || !('value' in descriptor)) continue;
            defineData(out, out.length, key);
            defineData(out, out.length, descriptor.value);
        }
        return out;
    }

    function makeError(message, props, name) {
        const Type = name === 'RangeError' ? RangeError : name === 'TypeError' ? TypeError : Error;
        const error = new Type(message);
        if (name && name !== 'RangeError' && name !== 'TypeError' && name !== 'Error') {
            Object.defineProperty(error, 'name', { value: name, writable: true, configurable: true, enumerable: false });
        }
        if (props) {
            const names = objectKeys(props);
            for (let i = 0; i < names.length; i++) defineValue(error, names[i], props[names[i]]);
        }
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

    const pending = new MapIntrinsic();

    function deferred(id) {
        return new PromiseIntrinsic((resolve, reject) => apply(mapSet, pending, [id, { resolve, reject }]));
    }

    function settle(id, ok, value) {
        const entry = apply(mapGet, pending, [id]);
        if (!entry) return;
        apply(mapDelete, pending, [id]);
        if (ok) entry.resolve(value); else entry.reject(value);
    }

    // ── Hooks of the ROM (internal/process, Phase 18.5) ───────────────────────────────
    // The ROM's process model runs a program's 'exit' and signal listeners and reports its uncaught errors itself.

    const hooks = { exit: null, signal: null, uncaught: null };

    /** An uncaught error: the ROM reports it (the host ends the process quietly), else the host does. */
    function reportUncaught(e) {
        const hook = hooks.uncaught;
        if (hook !== null) {
            try {
                hook(e);
                host.uncaught(e, true);
                return;
            } catch (inner) {
                e = inner;
            }
        }
        host.uncaught(e, false);
    }

    /** Run `fn` as an entry point of the loop: what it throws is uncaught. */
    function entry(fn) {
        try {
            fn();
        } catch (e) {
            reportUncaught(e);
        }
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
        if (host.isNativeEvent(event) || event.startsWith('cc:')) {
            throw makeError(`Cannot emit '${event}': it is a native event, only the computer can fire it`, { code: 'ERR_RESERVED_EVENT' }, 'Error');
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
        apply(promiseThen, promiseResolve(undefined), [() => {
            try {
                fn();
            } catch (e) {
                reportUncaught(e);
            }
        }]);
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
            return promiseResolve(emit(event, ...args));
        } catch (e) {
            return promiseReject(e);
        }
    } });

    // ── Timers (internal/loop) ───────────────────────────────────────────────────────

    const timers = new Map();
    // What a keep-alive handle asks to be done when its process ends before the handle was closed (stop the speakers of
    // a program that was interrupted, abort its HTTP requests): run by the process itself, on its way out.
    const ownerDead = new MapIntrinsic();

    function runOwnerDead() {
        const pending = Array.from(ownerDead.values());
        ownerDead.clear();
        for (const fn of pending) {
            try {
                fn();
            } catch (e) {
                host.write(2, describe(e) + '\n');
            }
        }
    }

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
        handle: onOwnerDead => {
            const id = host.handle();
            if (typeof onOwnerDead === 'function') apply(mapSet, ownerDead, [id, onOwnerDead]);
            return id;
        },
        handleRef: (id, flag) => { host.handleRef(id, !!flag); },
        handleClose: id => {
            apply(mapDelete, ownerDead, [id]);
            host.handleClose(id);
        },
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

    // ── Modules (Phase 18.3) ────────────────────────────────────────────────────────────
    // `import` is GraalJS's own ES module loader (the host's file system resolves the specifiers, JsGuest);
    // `require` is the CommonJS loader below. Each reaches the other: an ES module through host.importSync, a
    // CommonJS module or a native one through the ES module face the host makes up, which calls back through the
    // loader symbol.

    const cache = new Map();
    let paths = ['/rom/lib'];
    const asyncModule = freeze(nullProto({
        /** Drive a generator with promises (yield = await): the promise of its result. */
        run(fn, ...args) {
            return new PromiseIntrinsic((resolve, reject) => {
                const gen = fn(...args);
                const step = (method, value) => {
                    let next;
                    try {
                        next = gen[method](value);
                    } catch (e) {
                        reject(e);
                        return;
                    }
                    if (next.done) resolve(next.value);
                    else apply(promiseThen, promiseResolve(next.value), [v => step('next', v), e => step('throw', e)]);
                };
                step('next', undefined);
            });
        },
    }));
    const internalProcess = freeze(nullProto({
        setHooks(given) {
            for (const name of ['exit', 'signal', 'uncaught']) {
                if (typeof given[name] === 'function') hooks[name] = given[name];
            }
        },
        exit: code => exitNow(code === undefined || code === null ? undefined : Number(code)),
        fail: e => reportUncaught(e),
    }));
    const engineModules = new Map([
        ['internal/events', events],
        ['internal/events/promises', eventsPromises],
        ['internal/loop', loop],
        ['internal/process', internalProcess],
        ['internal/async', asyncModule],
    ]);

    function nativeModule(id) {
        const engine = engineModules.get(id);
        return engine !== undefined ? engine : host.native(id);
    }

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

    // `dir` is the requiring module's directory; the global require has none.
    function load(id, dir, uncached) {
        const resolved = host.resolve(String(id), dir, paths.map(String));
        if (resolved.native !== undefined) return nativeModule(resolved.native);
        if (!uncached) {
            const cached = cache.get(resolved.path);
            if (cached) return cached.exports;
        }
        // An ES module: its namespace (Node's require(esm)), or its "module.exports" export (Node's convention for a
        // module whose value is one object, such as the ROM's console); uncached, a fresh instance of it.
        if (host.isEsm(resolved.path)) {
            const ns = host.importSync(resolved.path, uncached);
            return 'module.exports' in ns ? ns['module.exports'] : ns;
        }
        return execute(resolved, !uncached);
    }

    function makeRequire(dir) {
        const require = id => load(id, dir, false);
        require.uncached = id => load(id, dir, true);
        require.resolve = id => {
            const resolved = host.resolve(String(id), dir, paths.map(String));
            // The file system's path, without the leading slash.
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

    // What the made-up ES modules call (ModuleFormat): fixed, so that no script can redirect them.
    defineProperty(globalThis, Symbol.for('cc-polyglot.modules'), {
        value: freeze(nullProto({
            commonjs: path => load(path, '', false),
            native: id => nativeModule(id),
        })),
        writable: false, enumerable: false, configurable: false,
    });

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
            exitNow(code);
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

    let finalCode;

    /** The process ends with `code` (undefined: process.exitCode): the 'exit' listeners run; the final code. */
    function runExit(code) {
        let final;
        if (hooks.exit !== null) {
            final = hooks.exit(code);
        } else {
            if (code !== undefined) process.exitCode = code;
            runExitListeners(exitCode());
            final = exitCode();
        }
        runOwnerDead();
        return final;
    }

    /** process.exit: the 'exit' listeners run now, then the process ends without returning (Node). */
    function exitNow(code) {
        if (!exiting) {
            exiting = true;
            host.exiting();
            finalCode = runExit(code);
        }
        host.exitNow(finalCode !== undefined ? finalCode : code !== undefined ? code : exitCode());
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
        setUnhandledRejectionHandler(reason => {
            if (hooks.uncaught === null) {
                host.unhandled(reason);
                return;
            }
            const error = reason instanceof Error ? reason : new Error('Unhandled promise rejection: ' + describe(reason));
            if (error === reason) {
                try {
                    error.message = 'Unhandled promise rejection: ' + error.message;
                } catch (e) {
                    // A frozen error: reported as it is.
                }
            }
            reportUncaught(error);
        });
    }

    // ── Entry points of the loop ──────────────────────────────────────────────────────

    return {
        makeObject, makeFunction, bytesFrom, kindOf, viewOf, entriesOf, defineAll, fillArray, makeError, describe, deferred,
        mapEntriesOf, setItemsOf, newMap, newSet,
        freeze,
        newObject: () => ({}),
        newArray: () => [],
        base64: fromBase64 !== null,
        undefined: undefined,
        handleOf: value => (value !== null && typeof value === 'object' && apply(weakMapHas, handles, [value]))
            ? apply(weakMapGet, handles, [value]) : -1,
        resolved: value => promiseResolve(value),
        rejected: error => promiseReject(error),
        /** The directories of require.paths, which bare specifiers of `import` are looked up on too. */
        paths: () => paths.map(String),
        /** A native module, also one this runtime implements itself (`internal/events`, `internal/loop`). */
        nativeModule: id => nativeModule(id),

        /**
         * Run a program: import its module (an ES module, or a CommonJS one through its face; the process is new, so
         * it is loaded afresh), then call its exported main(args, cwd), which may return a promise. The process stays
         * alive while either is pending (top-level await included).
         */
        main(path) {
            const resolved = host.resolve(String(path), '', paths.map(String));
            const handle = loop.handle();
            const fail = e => { loop.handleClose(handle); reportUncaught(e); };
            apply(promiseThen, import(resolved.path), [ns => {
                const exports = ns.default;
                const main = typeof ns.main === 'function' ? ns.main
                    : exports !== null && (typeof exports === 'object' || typeof exports === 'function') ? exports.main : undefined;
                if (typeof main !== 'function') {
                    loop.handleClose(handle);
                    return;
                }
                const result = main(process.argv.slice(2), process.cwd());
                if (result && typeof result.then === 'function') {
                    apply(promiseThen, result, [() => loop.handleClose(handle), fail]);
                } else {
                    loop.handleClose(handle);
                }
            }, fail]);
        },
        event(name, args) { entry(() => callListeners(name, args)); },
        timer(id) {
            const fn = timers.get(id);
            if (fn === undefined) return;
            if (!host.timerPending(id)) timers.delete(id);
            entry(fn);
        },
        immediate(id) {
            const found = immediates.get(id);
            if (!found) return;
            immediates.delete(id);
            entry(() => found.fn(...found.args));
        },
        settle,
        /** A function native code was handed (a ScriptCallback): call it with one value, as a task of the loop. */
        call(fn, value) { entry(() => fn(value)); },
        signal(name, number) {
            entry(() => {
                if (hooks.signal !== null) hooks.signal(name, number); else emitProcess(name, [name, number]);
            });
        },
        /**
         * The process is ending with `code` (negative: its natural end, with process.exitCode): run the 'exit'
         * listeners once; the final exit code.
         */
        exit(code) {
            if (!exiting) {
                exiting = true;
                finalCode = runExit(code >= 0 ? code : undefined);
            }
            return finalCode !== undefined ? finalCode : exitCode();
        },
        exitCode,
        engineModule: name => engineModules.get(name),
    };
})
