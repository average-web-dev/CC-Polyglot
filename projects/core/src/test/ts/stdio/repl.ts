// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The evaluator of the js REPL (/rom/lang/js/lib/internal/repl, #42): declarations that stay in the REPL's own scope, blocking
// calls in statements, the value of the last statement, `require` against the working directory, `.clear`, no globals
// left behind, completion. Run by StdioLibraryTest; the program itself is tested by StdioReplTest.

import * as prelude from './prelude';
import fs from 'fs';

const eq = prelude.eq;

// Module names are completed from require.paths, which the test bios leaves without /rom/lang/js/lib.
if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

/** The part of the (internal, untyped here) module the tests use. */
interface Repl {
    readonly scope: Record<string, unknown>;
    run(code: string): unknown;
    clear(): void;
    complete(line: string): [string[], string];
}

const replModule = require('/rom/lang/js/lib/internal/repl') as {
    Repl: new (options?: { cwd?: () => string }) => Repl;
    compile(code: string): { body: string; names: string[] };
    isIncomplete(code: string): boolean;
};

const globalObject = (0, eval)('this') as Record<string, unknown>;
const globalsBefore = Object.getOwnPropertyNames(globalObject).sort().join();

let cwd = '/work';
let repl = new replModule.Repl({ cwd: () => cwd });

// ── results: the value of the last statement, if it is an expression ──────────────────────────────────────────────

eq(repl.run('1 + 41'), 42);
eq(repl.run('1 + 41;'), 42, 'a trailing semicolon');
eq(repl.run('let a = 1; a + 1'), 2, 'statements, then an expression');
eq(repl.run('let b = 5'), undefined, 'a declaration has no value');
eq(repl.run('if (b > 1) { b = 6 }'), undefined, 'neither has an if');
eq(repl.run('b'), 6);
eq(repl.run('b\n+ 1'), 7, 'an expression over two lines');
eq(JSON.stringify(repl.run('{ x: 1 }')), '{"x":1}', 'braces alone are an object');
eq(repl.run('"a;b".length // a comment;'), 3, 'semicolons in strings and comments');
eq(repl.run('/[;(]/.test("(")'), true, 'brackets in a regular expression');

// A line that goes on with the expression before it is no statement of its own.
repl.run('let p = 2, q = 3, tag = function (s) { return s[0] + "!"; }');
eq(repl.run('let total = p\n  + q\ntotal'), 5, 'a binary operator on the next line');
eq(repl.run('let twiceOf = function (n) { return n * 2; }\nlet x = twiceOf\n(5)\nx'), 10, 'a call on the next line');
eq(repl.run('let arr = [1]\n[0]\narr'), 1, 'an index on the next line');
eq(repl.run('let t = tag\n`hi`\nt'), 'hi!', 'a tagged template on the next line');
eq(repl.run('let z = {a:1} + ""\nz'), '[object Object]', 'an object literal in an expression');
eq(repl.run('p\n+ q'), 5, 'the result spans both lines');

// ── declarations stay, in the REPL's scope ──────────────────────────────────────────────────────────────────────────

repl.run('const c = 3, d = c + 1');
eq(repl.run('c * d'), 12, 'const with two declarators');
repl.run('var { e, f: [g], ...rest } = { e: 1, f: [2], h: 3 }');
eq(repl.run('[e, g, rest.h].join()'), '1,2,3', 'destructuring');
repl.run('function twice(x) {\n  return x * 2;\n}');
eq(repl.run('twice(21)'), 42, 'a function declaration');
eq(repl.run('function noop() {}'), undefined, 'a function declaration has no value');
eq(repl.run('hoisted(); function hoisted() { return "early"; }'), 'early', 'a function is hoisted');
eq(repl.run('1 + 1\nfunction late() {}'), 2, 'a declaration last leaves the value before it (as in JavaScript)');
repl.run('let count = 0; function inc() { return ++count; }');
repl.run('inc(); inc()');
eq(repl.run('count'), 2, 'a function sees the variables of the scope, not copies');
repl.run('let c = 30');
eq(repl.run('c'), 30, 'declaring a name again assigns it');
repl.run('implicit = 9');
eq(repl.run('implicit'), 9, 'an assignment to an undeclared name');
eq(repl.scope.implicit, 9, 'lands in the scope');
eq(repl.run('for (let i = 0; i < 3; i++) { count += i }\ncount'), 5, 'a loop variable stays local');
eq(repl.scope.i, undefined);

// ── blocking calls work in statements too ───────────────────────────────────────────────────────────────────────────

eq(repl.run('const system = require("system"); system.sleep(1); "slept"'), 'slept');

// ── errors are thrown; the REPL goes on ─────────────────────────────────────────────────────────────────────────────

prelude.throws(() => repl.run('missing + 1'));
prelude.throws(() => repl.run('let = ;'));
eq(repl.run('c'), 30, 'the scope survives errors');

// ── require resolves against the working directory ──────────────────────────────────────────────────────────────────

fs.mkdirSync('/work', { recursive: true });
fs.writeFileSync('/work/answer.js', 'module.exports = 42;\n');
eq(repl.run('require("./answer")'), 42);
eq(repl.run('require.resolve("./answer.js")'), 'work/answer.js', 'require.resolve');
cwd = '/';
eq(repl.run('require("./work/answer")'), 42, 'the directory of the moment');
eq(typeof repl.run('require("fs").readFileSync'), 'function', 'modules on require.paths');

// ── import declarations (a promise, as imports load asynchronously) ─────────────────────────────────────────────────

fs.writeFileSync('/work/named.js', 'exports.x = 1; exports.y = 2;\n');
cwd = '/work';
eq(await repl.run('import answer from "./answer"; answer'), 42, 'a default import of CommonJS is module.exports');
eq(await repl.run('import { x, y as why } from "./named.js"\nx + why'), 3, 'named imports, renamed');
eq(await repl.run('import * as named from "./named.js"; named.y'), 2, 'a namespace import');
eq(await repl.run('import def, { x as ex } from "./named.js"; def.x + ex'), 2, 'default and named together');
eq(await repl.run('import "./answer"'), undefined, 'a side-effect import');
eq(typeof await repl.run("import { readFileSync } from 'fs'; readFileSync"), 'function', 'a module on require.paths');
eq(repl.scope.why, 2, 'imported names land in the scope');
cwd = '/';

// The REPL's require is the root one; it finds the native modules like every require (Phase 18.3 dropped #78).
eq(repl.run('require("internal/fs")') === requireInternal('internal/fs'), true, 'require');
eq(repl.run('require.resolve("internal/fs")'), 'internal/fs', 'resolve');
let fresh = new replModule.Repl().scope.require as (id: string) => unknown;
eq(fresh('internal/fs') === requireInternal('internal/fs'), true, 'the require of a REPL a program made');

// ── no globals left behind ──────────────────────────────────────────────────────────────────────────────────────────

eq(Object.getOwnPropertyNames(globalObject).sort().join(), globalsBefore, 'the global object is untouched');

// A global another program set before an input is none of the REPL's.
globalObject.otherProgram = 1;
repl.run('1');
eq(globalObject.otherProgram, 1, 'a global set before the input stays');
eq(repl.scope.otherProgram, undefined);
delete globalObject.otherProgram;

// ── .clear ──────────────────────────────────────────────────────────────────────────────────────────────────────────

repl.clear();
eq(repl.run('typeof c'), 'undefined', 'the variables are gone');
eq(repl.run('typeof require'), 'function', 'require stays');

// ── completion ──────────────────────────────────────────────────────────────────────────────────────────────────────

repl.run('let longName = { alpha: 1, beta: 2 }');
eq(repl.complete('long')[0].join(), 'longName', 'a variable of the scope');
eq(repl.complete('longName.al').join('|'), 'alpha|al', 'a property');
assert(repl.complete('Math.fl')[0].indexOf('floor') >= 0, 'a property of a global');
assert(repl.complete("require('rea")[0].indexOf('readline') >= 0, 'a module name');

// ── unfinished input ────────────────────────────────────────────────────────────────────────────────────────────────

eq(replModule.isIncomplete('function f() {'), true);
eq(replModule.isIncomplete('`a\n'), true, 'an open template literal');
eq(replModule.isIncomplete('"{"'), false, 'a bracket in a string');
eq(replModule.isIncomplete('/[(]/.test("(")'), false, 'a bracket in a regular expression');
eq(replModule.isIncomplete('/* open'), true, 'an open comment');
eq(replModule.compile('let x = 1, y\nfunction z() {}').names.join(), 'x,y,z', 'the declared names');
