// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// value.*: the value arrives as its JS rendering and goes back unchanged.
import { args, fail, receive, reply } from './lib';

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v)
    && !(v instanceof Uint8Array);
const checks: Record<string, (v: unknown) => boolean> = {
    // A message's data is a present entry: absent is rendered as null there, undefined only as a bare result.
    absent: v => v === null,
    bool: v => v === true,
    int: v => typeof v === 'number' && Number.isInteger(v),
    float: v => typeof v === 'number' && !Number.isInteger(v),
    text: v => typeof v === 'string',
    bytes: v => v instanceof Uint8Array,
    list: v => Array.isArray(v) && v.length === 3,
    map: v => isObject(v) && Object.keys(v).sort().join() === 'a,b',
    nested: v => isObject(v) && Array.isArray(v.list) && isObject(v.map),
};

const kind = args()[0];
const data = receive();
if (!checks[kind]?.(data)) fail(`${kind} arrived as ${typeof data}`);
reply(data);
