// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import kernel from 'internal/kernel';
import { fail, reply } from './lib';

const expect = (what: string, actual: unknown, expected: unknown) => {
    if (actual !== expected) fail(`${what}: ${String(actual)}, expected ${String(expected)}`);
};

const bytes = new Uint8Array(3);
Object.defineProperty(bytes, 'byteLength', { value: 2e9 });
Object.defineProperty(Uint8Array.prototype, 'byteLength', { get: () => 2e9 });
expect('bytes', conformance.echo(bytes).length, 3);
Object.defineProperty(ArrayBuffer, Symbol.hasInstance, { value: () => true });
const fake = conformance.echo({ byteLength: 2e9 });
expect('fake', fake instanceof Uint8Array, false);
let ran = 0;
Array.isArray = ((_: unknown): _ is unknown[] => {
    ran++;
    return false;
});
Object.keys = () => {
    ran++;
    return [];
};
Object.defineProperty(Object.prototype, 'a', { set() { ran++; }, configurable: true });
const copy = conformance.echo({ b: [1, 2], c: 'x' });
expect('copy', JSON.stringify(copy), '{"b":[1,2],"c":"x"}');
expect('patches run', ran, 0);
WeakMap.prototype.has = () => true;
WeakMap.prototype.get = () => 0;
try {
    (kernel as unknown as { setOutput(stream: unknown): void }).setOutput({ write() {} });
    fail('a forged handle was taken');
} catch {
    // Refused.
}
reply('ok');
