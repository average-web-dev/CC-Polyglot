// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// structuredClone (#67, 17.8). Run by StdioLibraryTest.

import * as prelude from './prelude';

const eq = prelude.eq, throws = prelude.throws;

function cloneError(fn: () => void): DOMException {
    let error = throws(fn) as unknown as DOMException;
    eq(error instanceof DOMException, true);
    eq(error.name, 'DataCloneError');
    eq(error.code, 25);
    return error;
}

eq(typeof structuredClone, 'function');

// primitives
eq(structuredClone(1), 1);
eq(structuredClone('s'), 's');
eq(structuredClone(true), true);
eq(structuredClone(null), null);
eq(structuredClone(undefined), undefined);
eq(structuredClone(10n), 10n);
eq(Object.is(structuredClone(-0), -0), true);
eq(Number.isNaN(structuredClone(NaN)), true);
throws(function () { (structuredClone as any)(); });

// plain data is copied deeply and its prototype is dropped
let source = { a: 1, nested: { list: [1, 2, { deep: true }], text: 'x' }, n: null, u: undefined };
let copy = structuredClone(source);
eq(copy === source, false);
eq(JSON.stringify(copy), JSON.stringify(source));
eq(copy.nested === source.nested, false);
eq(copy.nested.list[2] === source.nested.list[2], false);
eq('u' in copy, true, 'undefined values are kept');
class Point {
    constructor(public x: number, public y: number) {}
    get length(): number { return Math.hypot(this.x, this.y); }
}
let point = structuredClone(new Point(3, 4));
eq(point instanceof Point, false);
eq(Object.getPrototypeOf(point), Object.prototype);
eq(point.x + ',' + point.y, '3,4');
eq((point as any).length, undefined);

// getters are read, non-enumerable and symbol keys are dropped
let withGetter = structuredClone({ get g() { return 42; } });
eq(Object.getOwnPropertyDescriptor(withGetter, 'g')!.value, 42);
let hidden: any = {};
Object.defineProperty(hidden, 'h', { value: 1, enumerable: false });
hidden[Symbol('s')] = 2;
hidden.v = 3;
eq(Object.getOwnPropertyNames(structuredClone(hidden)).join(), 'v');

// arrays: holes and extra properties
let sparse: any = [1, , 3];
sparse.extra = 'e';
let sparseCopy: any = structuredClone(sparse);
eq(sparseCopy.length, 3);
eq(1 in sparseCopy, false, 'holes stay holes');
eq(sparseCopy.extra, 'e');
eq(Array.isArray(sparseCopy), true);

// cycles and shared references
let cyclic: any = { name: 'c', list: [] };
cyclic.self = cyclic;
cyclic.list.push(cyclic, cyclic.list);
let cyclicCopy: any = structuredClone(cyclic);
eq(cyclicCopy.self, cyclicCopy);
eq(cyclicCopy.list[0], cyclicCopy);
eq(cyclicCopy.list[1], cyclicCopy.list);
eq(cyclicCopy === cyclic, false);
let shared = { s: 1 };
let sharedCopy: any = structuredClone({ a: shared, b: shared, c: { d: shared } });
eq(sharedCopy.a, sharedCopy.b, 'one object stays one object');
eq(sharedCopy.a, sharedCopy.c.d);
eq(sharedCopy.a === shared, false);

// built-ins
let date = new Date(1700000000000);
let dateCopy = structuredClone(date);
eq(dateCopy instanceof Date, true);
eq(dateCopy === date, false);
eq(dateCopy.getTime(), 1700000000000);
let regexp = /a(b)+/gi;
regexp.lastIndex = 3;
let regexpCopy = structuredClone(regexp);
eq(regexpCopy.source, 'a(b)+');
eq(regexpCopy.flags, 'gi');
eq(regexpCopy.lastIndex, 0, 'lastIndex is not copied');
let boxed: any = structuredClone([new Number(5), new String('s'), new Boolean(false)]);
eq(typeof boxed[0], 'object');
eq(boxed[0].valueOf(), 5);
eq(boxed[1].valueOf(), 's');
eq(boxed[2].valueOf(), false);

let map = new Map<any, any>([['k', { v: 1 }], [{ key: true }, 'object key']]);
let mapCopy = structuredClone(map);
eq(mapCopy instanceof Map, true);
eq(mapCopy.size, 2);
eq(mapCopy.get('k').v, 1);
eq(mapCopy.get('k') === map.get('k'), false);
eq(Array.from(mapCopy.keys())[1].key, true);
let set = new Set<any>([1, 'a', { o: 1 }]);
let setCopy = structuredClone(set);
eq(setCopy instanceof Set, true);
eq(setCopy.size, 3);
eq(setCopy.has(1) && setCopy.has('a'), true);
let selfMap = new Map<string, any>();
selfMap.set('me', selfMap);
let selfMapCopy = structuredClone(selfMap);
eq(selfMapCopy.get('me'), selfMapCopy, 'cycles through maps');

// binary data: typed arrays share their buffer in the copy as they did in the source
let buffer = new ArrayBuffer(8);
let view = new Uint8Array(buffer, 2, 4);
view.set([1, 2, 3, 4]);
let pair: any = structuredClone({ buffer, view, whole: new Uint8Array(buffer), words: new Uint16Array(buffer, 0, 2), data: new DataView(buffer, 1, 3) });
eq(pair.buffer === buffer, false);
eq(pair.view.buffer, pair.buffer, 'views still share one buffer');
eq(pair.whole.buffer, pair.buffer);
eq(pair.view.byteOffset, 2);
eq(pair.view.length, 4);
eq(Array.from(pair.view).join(), '1,2,3,4');
eq(pair.words instanceof Uint16Array, true);
eq(pair.data instanceof DataView && pair.data.byteLength, 3);
pair.view[0] = 99;
eq(view[0], 1, 'the copy is independent');
let floats = structuredClone(new Float64Array([1.5, -2.5]));
eq(floats.constructor, Float64Array);
eq(floats[1], -2.5);
const BigInts = (globalThis as any).BigInt64Array;
eq(structuredClone(new BigInts([5n]))[0], 5n);
let clamped = structuredClone(new Uint8ClampedArray([300, -5]));
eq(clamped.constructor, Uint8ClampedArray);

// transfer
let moved = new ArrayBuffer(4);
new Uint8Array(moved).set([9, 8, 7, 6]);
let transferred = structuredClone({ moved }, { transfer: [moved] });
eq(moved.byteLength, 0, 'the source buffer is detached');
eq(Array.from(new Uint8Array(transferred.moved)).join(), '9,8,7,6');
cloneError(function () { structuredClone({}, { transfer: [{} as any] }); });

// errors
let err = new RangeError('too big', { cause: { code: 7 } });
let errCopy: any = structuredClone(err);
eq(errCopy instanceof RangeError, true);
eq(errCopy === err, false);
eq(errCopy.message, 'too big');
eq(errCopy.name, 'RangeError');
eq(errCopy.cause.code, 7);
eq(typeof errCopy.stack, 'string');
class MyError extends Error {
    name = 'MyError';
    extra = 1;
}
let mine: any = structuredClone(new MyError('custom'));
eq(mine.constructor, Error, 'unknown error names become Error');
eq(mine.message, 'custom');
eq(mine.extra, undefined);
let domCopy = structuredClone(new DOMException('dom', 'AbortError'));
eq(domCopy instanceof DOMException, true);
eq(domCopy.name, 'AbortError');
eq(domCopy.message, 'dom');

// what cannot be cloned
cloneError(function () { structuredClone(function () { /* no */ }); });
cloneError(function () { structuredClone(Symbol('s')); });
cloneError(function () { structuredClone({ nested: [() => 1] }); });
cloneError(function () { structuredClone(Promise.resolve(1)); });
cloneError(function () { structuredClone(new WeakMap()); });
cloneError(function () { structuredClone(new WeakSet()); });
cloneError(function () { structuredClone(new URL('http://a/')); });
cloneError(function () { structuredClone({ signal: new AbortController().signal }); });
cloneError(function () { structuredClone(new TextEncoder()); });
cloneError(function () { structuredClone(Math); });
let message = cloneError(function () { structuredClone({ f: function named() { return 1; } }); }).message;
assert(/could not be cloned\.$/.test(message), message);

// a big structure
let big: any[] = [];
for (let i = 0; i < 2000; i++) big.push({ i, s: 'item ' + i, a: [i, i + 1] });
let bigCopy = structuredClone(big);
eq(bigCopy.length, 2000);
eq(bigCopy[1999].s, 'item 1999');
eq(bigCopy[1999].a[1], 2000);

// ── review fixes ──
// a clone that fails does not detach the buffers of its transfer list
let kept = new ArrayBuffer(4);
cloneError(function () { structuredClone({ kept, f: function () { /* no */ } }, { transfer: [kept] }); });
eq(kept.byteLength, 4, 'the buffer is still there');
