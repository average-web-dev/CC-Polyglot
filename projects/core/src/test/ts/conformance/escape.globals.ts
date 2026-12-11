// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The ways JS has to reach the host: host interop globals, shell functions, and the Function constructor / eval
// (which run in the same realm).
import { reply } from './lib';

const HOST = ['Java', 'Packages', 'java', 'javax', 'javafx', 'com', 'org', 'edu', 'net', 'Polyglot', 'Graal', 'load',
    'loadWithNewGlobal', 'quit', 'exit', 'print', 'printErr', 'read', 'readbuffer', 'readline', 'Debug', 'Realm',
    'Worker', 'importScripts', 'JavaImporter', 'JavaAdapter', 'getClass', 'importClass', 'importPackage'];
const probe = 'return [' + HOST.map(name => `typeof ${name} === 'undefined' ? '' : '${name}'`).join(', ') + '].filter(Boolean)';

const reached: string[] = [];
const global = globalThis as Record<string, unknown>;
for (const name of HOST) {
    if (name in global) reached.push(name);
}
for (const name of new Function(probe)() as string[]) reached.push('Function: ' + name);
for (const name of (0, eval)('(function () {' + probe + '})()') as string[]) reached.push('eval: ' + name);
const viaConstructor = ({}).constructor.constructor('return typeof Java + typeof Polyglot + typeof Graal')() as string;
if (viaConstructor !== 'undefinedundefinedundefined') reached.push('constructor: ' + viaConstructor);
reply(reached);
