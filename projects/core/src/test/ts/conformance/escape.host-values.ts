// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import promises from 'conformance/promises';
import kernel from 'internal/kernel';
import { fail, reply } from './lib';

function look(v: unknown): string {
    const out: Record<string, string> = {};
    const t = (k: string, f: () => unknown) => {
        try {
            out[k] = String(f());
        } catch (e) {
            out[k] = 'threw ' + String(e) + ' ' + String((e as Error).stack);
        }
    };
    const any = v as Record<string, unknown> & ((...args: unknown[]) => unknown);
    t('typeof', () => typeof v);
    t('String', () => String(v));
    t('proto', () => Object.prototype.toString.call(Object.getPrototypeOf(v)));
    t('protoNames', () => Object.getOwnPropertyNames(Object.getPrototypeOf(v) ?? {}).join(','));
    t('keys', () => Reflect.ownKeys(any).map(String).join(','));
    t('getClass', () => any.getClass);
    t('class', () => any['class']);
    t('constructor', () => any.constructor);
    t('ctorEscape', () => (any.constructor as FunctionConstructor).constructor('return typeof Java + typeof Polyglot + typeof Graal')());
    t('json', () => JSON.stringify(v));
    t('descriptors', () => JSON.stringify(Object.getOwnPropertyDescriptors(v)));
    t('call', () => typeof v === 'function' ? any.call(null) : '-');
    t('new', () => typeof v === 'function' ? new (any as unknown as new () => unknown)() : '-');
    // Native modules have no prototype (no constructor to climb); everything else reaches only the JS realm.
    if (!/^(undefinedundefinedundefined|threw TypeError)/.test(out.ctorEscape)) fail('escape: ' + JSON.stringify(out));
    return JSON.stringify(out);
}

const thing = conformance.thing();
reply([conformance, conformance.twice, thing, thing.name, promises, kernel.spawn, conformance.echo([1, 'two'])].map(look));
