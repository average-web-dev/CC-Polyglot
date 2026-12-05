// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/structured_clone.ts — HTML's `structuredClone`: a deep copy of plain data that keeps shared
// references and cycles. Supported: primitives (also boxed), `Date`, `RegExp`, `ArrayBuffer`, typed arrays and
// `DataView` (sharing their buffer as in the source), `Map`, `Set`, arrays, plain objects (own enumerable string
// keys, getters are read) and the standard error types. Everything else (functions, symbols, promises, platform
// objects such as `URL`) fails with a `DataCloneError`. Installed lazily by /rom/lib/internal/globals.

import { DOMException } from '/rom/lib/internal/dom';
import { ERR_INVALID_ARG_TYPE, ERR_MISSING_ARGS } from '/rom/lib/internal/errors';

export interface StructuredSerializeOptions {
    /** `ArrayBuffer`s to move instead of copy: the source buffer is detached. */
    transfer?: ArrayBuffer[];
}

type TypedArrayConstructor = new (buffer: ArrayBuffer, byteOffset: number, length: number) => ArrayBufferView;

const TYPED_ARRAYS: Record<string, TypedArrayConstructor> = {
    Int8Array, Uint8Array, Uint8ClampedArray, Int16Array, Uint16Array, Int32Array, Uint32Array, Float32Array,
    Float64Array, BigInt64Array: (globalThis as any).BigInt64Array, BigUint64Array: (globalThis as any).BigUint64Array,
} as unknown as Record<string, TypedArrayConstructor>;

const ERROR_NAMES = ['Error', 'EvalError', 'RangeError', 'ReferenceError', 'SyntaxError', 'TypeError', 'URIError'];
const ERROR_CONSTRUCTORS: Record<string, ErrorConstructor> = {
    Error, EvalError, RangeError, ReferenceError, SyntaxError, TypeError, URIError,
} as unknown as Record<string, ErrorConstructor>;

function cloneError(what: string): DOMException {
    return new DOMException(`${what} could not be cloned.`, 'DataCloneError');
}

function describe(value: unknown): string {
    if (typeof value === 'function') {
        let source = String(value);
        return source.length > 60 ? source.slice(0, 57) + '...' : source;
    }
    return String(value);
}

function tagOf(value: object): string {
    return Object.prototype.toString.call(value).slice(8, -1);
}

class Cloner {
    readonly memory = new Map<object, unknown>();
    readonly transfer: Set<unknown>;

    constructor(transfer: Set<unknown>) {
        this.transfer = transfer;
    }

    clone(value: unknown): unknown {
        switch (typeof value) {
            case 'undefined': case 'boolean': case 'number': case 'string': case 'bigint':
                return value;
            case 'symbol': case 'function':
                throw cloneError(describe(value));
        }
        if (value === null) return null;
        let object = value as object;
        if (this.memory.has(object)) return this.memory.get(object);

        let tag = tagOf(object);
        switch (tag) {
            case 'Boolean': case 'Number': case 'String': case 'BigInt':
                return this.remember(object, Object((object as { valueOf(): unknown }).valueOf()));
            case 'Date':
                return this.remember(object, new Date((object as Date).getTime()));
            case 'RegExp':
                return this.remember(object, new RegExp((object as RegExp).source, (object as RegExp).flags));
            case 'ArrayBuffer':
                return this.cloneBuffer(object as ArrayBuffer);
            case 'DataView': {
                let view = object as DataView;
                let offset = view.byteOffset, length = view.byteLength;
                return this.remember(object, new DataView(this.cloneBuffer(view.buffer as ArrayBuffer), offset, length));
            }
            case 'Map': {
                let copy = new Map<unknown, unknown>();
                this.remember(object, copy);
                for (let [key, item] of object as Map<unknown, unknown>) copy.set(this.clone(key), this.clone(item));
                return copy;
            }
            case 'Set': {
                let copy = new Set<unknown>();
                this.remember(object, copy);
                for (let item of object as Set<unknown>) copy.add(this.clone(item));
                return copy;
            }
            case 'Array': {
                let source = object as unknown[];
                let copy: unknown[] = new Array(source.length);
                this.remember(object, copy);
                for (let key of Object.keys(source)) (copy as any)[key] = this.clone((source as any)[key]);
                return copy;
            }
            case 'Error':
                return this.cloneErrorObject(object as Error);
            case 'Object': case 'Arguments': {
                let copy: Record<string, unknown> = {};
                this.remember(object, copy);
                for (let key of Object.keys(object)) copy[key] = this.clone((object as Record<string, unknown>)[key]);
                return copy;
            }
        }
        let typed = TYPED_ARRAYS[tag];
        if (typed !== undefined) {
            let view = object as unknown as { byteOffset: number; length: number; buffer: ArrayBuffer };
            let offset = view.byteOffset, length = view.length;
            return this.remember(object, new typed(this.cloneBuffer(view.buffer), offset, length));
        }
        throw cloneError(tag === 'Object' ? '#<Object>' : `#<${tag}>`);
    }

    private remember<T>(source: object, copy: T): T {
        this.memory.set(source, copy);
        return copy;
    }

    private cloneBuffer(buffer: ArrayBuffer): ArrayBuffer {
        let known = this.memory.get(buffer);
        if (known !== undefined) return known as ArrayBuffer;
        let copy = this.transfer.has(buffer) ? (buffer as any).transfer() as ArrayBuffer : buffer.slice(0);
        return this.remember(buffer, copy);
    }

    private cloneErrorObject(error: Error): unknown {
        if (error instanceof DOMException) {
            let copy = new DOMException(error.message, error.name);
            this.remember(error, copy);
            return copy;
        }
        let name = ERROR_NAMES.includes(error.name) ? error.name : 'Error';
        let copy = new ERROR_CONSTRUCTORS[name](typeof error.message === 'string' ? error.message : '');
        this.remember(error, copy);
        // The message is an own property only when it was given; an Error without one has none to copy.
        if (!Object.prototype.hasOwnProperty.call(error, 'message')) delete (copy as { message?: string }).message;
        if (typeof error.stack === 'string') copy.stack = error.stack;
        if (Object.prototype.hasOwnProperty.call(error, 'cause')) {
            Object.defineProperty(copy, 'cause', {
                value: this.clone((error as { cause?: unknown }).cause), writable: true, configurable: true,
            });
        }
        return copy;
    }
}

export function structuredClone<T>(value: T, options?: StructuredSerializeOptions): T {
    if (arguments.length === 0) throw new ERR_MISSING_ARGS('value');
    let transfer = new Set<unknown>();
    if (options !== undefined && options !== null) {
        if (typeof options !== 'object' && typeof options !== 'function') throw new ERR_INVALID_ARG_TYPE('options', 'Object', options);
        if (options.transfer !== undefined) {
            if (options.transfer === null || typeof (options.transfer as any)[Symbol.iterator] !== 'function') {
                throw new ERR_INVALID_ARG_TYPE('options.transfer', 'Iterable', options.transfer);
            }
            for (let item of options.transfer) {
                if (tagOf(item as object) !== 'ArrayBuffer') throw cloneError(describe(item));
                if (transfer.has(item)) throw cloneError('ArrayBuffer (duplicate in transfer list)');
                transfer.add(item);
            }
        }
    }
    let cloner = new Cloner(transfer);
    let result = cloner.clone(value);
    // Transferred buffers nothing referenced are still moved.
    for (let buffer of transfer) {
        if (!cloner.memory.has(buffer as object)) (buffer as any).transfer();
    }
    return result as T;
}
