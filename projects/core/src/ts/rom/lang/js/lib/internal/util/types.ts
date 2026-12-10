// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/util/types.ts — Node's util.types: type checks by the built-in tag of a value (so they also work
// across realms and for subclasses), as structuredClone and inspect need them.
//
// Scripts cannot tell a Proxy from its target, and there are no external values: isProxy / isExternal are always false.

function tag(value: unknown): string {
    return Object.prototype.toString.call(value).slice(8, -1);
}

function isObject(value: unknown): value is object {
    return (typeof value === 'object' && value !== null) || typeof value === 'function';
}

function tagged(name: string): (value: unknown) => boolean {
    return (value) => isObject(value) && tag(value) === name;
}

const TYPED_ARRAYS = new Set(['Int8Array', 'Uint8Array', 'Uint8ClampedArray', 'Int16Array', 'Uint16Array',
    'Int32Array', 'Uint32Array', 'Float32Array', 'Float64Array', 'BigInt64Array', 'BigUint64Array']);

/** Wraps a primitive in its object (`new Number(1)`): the primitive's type name, else undefined. */
function boxedType(value: unknown): string | undefined {
    if (typeof value !== 'object' || value === null) return undefined;
    let name = tag(value);
    if (name !== 'Number' && name !== 'String' && name !== 'Boolean' && name !== 'Symbol' && name !== 'BigInt') {
        return undefined;
    }
    // A class instance tagged with Symbol.toStringTag is no boxed primitive: valueOf must give the primitive.
    try {
        let constructor = (globalThis as any)[name];
        return typeof constructor.prototype.valueOf.call(value) === name.toLowerCase() ? name : undefined;
    } catch {
        return undefined;
    }
}

export function isTypedArray(value: unknown): value is ArrayBufferView {
    return ArrayBuffer.isView(value) && TYPED_ARRAYS.has(tag(value));
}

export const isUint8Array = tagged('Uint8Array') as (value: unknown) => value is Uint8Array;
export const isUint8ClampedArray = tagged('Uint8ClampedArray') as (value: unknown) => value is Uint8ClampedArray;
export const isUint16Array = tagged('Uint16Array') as (value: unknown) => value is Uint16Array;
export const isUint32Array = tagged('Uint32Array') as (value: unknown) => value is Uint32Array;
export const isInt8Array = tagged('Int8Array') as (value: unknown) => value is Int8Array;
export const isInt16Array = tagged('Int16Array') as (value: unknown) => value is Int16Array;
export const isInt32Array = tagged('Int32Array') as (value: unknown) => value is Int32Array;
export const isFloat32Array = tagged('Float32Array') as (value: unknown) => value is Float32Array;
export const isFloat64Array = tagged('Float64Array') as (value: unknown) => value is Float64Array;
export const isBigInt64Array = tagged('BigInt64Array');
export const isBigUint64Array = tagged('BigUint64Array');
export const isDataView = tagged('DataView') as (value: unknown) => value is DataView;
export const isArrayBuffer = tagged('ArrayBuffer') as (value: unknown) => value is ArrayBuffer;
export const isSharedArrayBuffer = tagged('SharedArrayBuffer');
export function isAnyArrayBuffer(value: unknown): value is ArrayBuffer {
    return isArrayBuffer(value) || isSharedArrayBuffer(value);
}
export function isArrayBufferView(value: unknown): value is ArrayBufferView {
    return ArrayBuffer.isView(value);
}

export const isDate = tagged('Date') as (value: unknown) => value is Date;
export const isRegExp = tagged('RegExp') as (value: unknown) => value is RegExp;
export const isMap = tagged('Map') as (value: unknown) => value is Map<unknown, unknown>;
export const isSet = tagged('Set') as (value: unknown) => value is Set<unknown>;
export const isWeakMap = tagged('WeakMap') as (value: unknown) => value is WeakMap<object, unknown>;
export const isWeakSet = tagged('WeakSet') as (value: unknown) => value is WeakSet<object>;
export const isMapIterator = tagged('Map Iterator');
export const isSetIterator = tagged('Set Iterator');
export const isArgumentsObject = tagged('Arguments');
export const isGeneratorObject = tagged('Generator');
export const isModuleNamespaceObject = tagged('Module');

export function isPromise(value: unknown): value is Promise<unknown> {
    return isObject(value) && (value instanceof Promise || tag(value) === 'Promise');
}

export function isNativeError(value: unknown): value is Error {
    return isObject(value) && (value instanceof Error || tag(value) === 'Error');
}

export function isGeneratorFunction(value: unknown): boolean {
    return typeof value === 'function' && /GeneratorFunction/.test(tag(value) + String(value.constructor?.name));
}

export function isAsyncFunction(value: unknown): boolean {
    return typeof value === 'function' && /^Async/.test(tag(value));
}

export function isBoxedPrimitive(value: unknown): boolean {
    return boxedType(value) !== undefined;
}
export const isNumberObject = (value: unknown): value is Number => boxedType(value) === 'Number';
export const isStringObject = (value: unknown): value is String => boxedType(value) === 'String';
export const isBooleanObject = (value: unknown): value is Boolean => boxedType(value) === 'Boolean';
export const isSymbolObject = (value: unknown): value is Symbol => boxedType(value) === 'Symbol';
export const isBigIntObject = (value: unknown): boolean => boxedType(value) === 'BigInt';

export function isProxy(_value: unknown): boolean {
    return false;
}

export function isExternal(_value: unknown): boolean {
    return false;
}

export function isKeyObject(_value: unknown): boolean {
    return false;
}

export function isCryptoKey(_value: unknown): boolean {
    return false;
}
