// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/repl.ts — the evaluator behind the `js` REPL (#42).
//
// Every input runs as the body of a `new Function` (never through eval, inside which Rhino cannot pause), so any
// statement may call blocking APIs. The REPL's variables live in a scope object of their own, not on the global
// object (which every program of the computer shares): the body runs inside `with (scope) { … }`, its top-level
// declarations are rewritten so that they land in the scope (`let` / `const` → `var` with the name created in the
// scope first, `function f() {}` → `f = function f() {};` at the start, hoisted), and globals that an assignment to
// an undeclared name created are moved into the scope after each input. The value of the last statement is returned when
// it is an expression. The input is not compiled by Babel: only what Rhino supports natively works (no `class`, no
// `async`). `const` becomes `var`, so it can be assigned again, and a redeclaration just assigns. On GraalJS an input
// with a top-level `await` runs as the body of an async function instead (its result is then a promise, which the REPL
// waits for). `import` declarations become declarations of the names they bind: on GraalJS from `await import(…)` (so
// the input is async), on Rhino from `require` (a namespace inheriting from the module, as the build's interop makes
// it); relative specifiers resolve against the working directory.

import fs from 'fs';
import { resolve } from '/rom/lib/resolve';
import { GRAAL } from '/rom/lib/internal/engine';

/** The parameter that holds the scope in a compiled input. */
const SCOPE = '__replScope__';
/** The parameter that holds the import function in a compiled input. */
const IMPORT = '__replImport__';

const evaluate = eval;
const globalObject = evaluate('this') as Record<string, unknown>;
/** GraalJS's native `AsyncFunction` constructor (through eval: Rhino cannot parse an async function). */
const AsyncFunction = (GRAAL ? evaluate('(async function () {}).constructor') : undefined) as FunctionConstructor | undefined;

interface Token {
    readonly type: 'name' | 'number' | 'string' | 'regex' | 'punct';
    readonly value: string;
    readonly start: number;
    readonly end: number;
    /** The bracket depth: an opening bracket and its closing one have that of the tokens around them. */
    readonly depth: number;
    /** Whether a line break comes before the token. */
    readonly newline: boolean;
}

const PUNCTUATION = /^(?:\.\.\.|>>>=|===|!==|\*\*=|<<=|>>=|>>>|&&=|\|\|=|\?\?=|=>|==|!=|<=|>=|&&|\|\||\?\?|\?\.|\+\+|--|[-+*/%&|^]=|<<|>>|\*\*|[\s\S])/;
/** Names after which a `/` starts a regular expression rather than a division. */
const BEFORE_EXPRESSION = new Set(['return', 'typeof', 'instanceof', 'in', 'of', 'new', 'delete', 'void', 'throw',
    'case', 'do', 'else', 'yield']);

function regexAllowed(previous: Token | undefined): boolean {
    if (previous === undefined) return true;
    if (previous.type === 'name') return BEFORE_EXPRESSION.has(previous.value);
    if (previous.type === 'punct') return previous.value !== ')' && previous.value !== ']' && previous.value !== '}';
    return false;
}

/** The end of the string or template literal starting at `i` (template substitutions are not looked into). */
function skipString(code: string, i: number): number {
    let quote = code.charAt(i++);
    while (i < code.length && code.charAt(i) !== quote) {
        if (code.charAt(i) === '\\') i++;
        else if (code.charAt(i) === '\n' && quote !== '`') return i;
        i++;
    }
    return i + 1;
}

/** The end of the regular expression literal starting at `i`, flags included. */
function skipRegex(code: string, i: number): number {
    let inClass = false;
    i++;
    while (i < code.length && code.charAt(i) !== '\n') {
        let ch = code.charAt(i);
        if (ch === '\\') i++;
        else if (ch === '[') inClass = true;
        else if (ch === ']') inClass = false;
        else if (ch === '/' && !inClass) break;
        i++;
    }
    i++;
    while (i < code.length && /[\w$]/.test(code.charAt(i))) i++;
    return i;
}

interface Lexed {
    readonly tokens: Token[];
    /** The brackets left open at the end. */
    readonly depth: number;
    /** Whether a template literal or a block comment is left open. */
    readonly open: boolean;
}

/** The tokens of `code`, without whitespace and comments: just enough of JavaScript to find its statements. */
export function tokenize(code: string): Token[] {
    return lex(code).tokens;
}

function lex(code: string): Lexed {
    let tokens: Token[] = [];
    let depth = 0;
    let newline = false;
    let open = false;
    let i = 0;
    while (i < code.length) {
        let ch = code.charAt(i);
        if (ch === '\n') {
            newline = true;
            i++;
            continue;
        }
        if (/\s/.test(ch)) {
            i++;
            continue;
        }
        if (ch === '/' && code.charAt(i + 1) === '/') {
            let end = code.indexOf('\n', i);
            i = end < 0 ? code.length : end;
            continue;
        }
        if (ch === '/' && code.charAt(i + 1) === '*') {
            let end = code.indexOf('*/', i + 2);
            if (end < 0) open = true;
            let stop = end < 0 ? code.length : end + 2;
            if (code.slice(i, stop).indexOf('\n') >= 0) newline = true;
            i = stop;
            continue;
        }
        let start = i;
        let type: Token['type'];
        if (ch === '"' || ch === "'" || ch === '`') {
            type = 'string';
            i = skipString(code, i);
            if (ch === '`' && i > code.length) open = true;
        } else if (/[A-Za-z_$\u0080-￿]/.test(ch)) {
            type = 'name';
            while (i < code.length && /[\w$\u0080-￿]/.test(code.charAt(i))) i++;
        } else if (/\d/.test(ch) || (ch === '.' && /\d/.test(code.charAt(i + 1)))) {
            type = 'number';
            i++;
            while (i < code.length && /[\w.]/.test(code.charAt(i))) i++;
        } else if (ch === '/' && regexAllowed(tokens[tokens.length - 1])) {
            type = 'regex';
            i = skipRegex(code, i);
        } else {
            type = 'punct';
            i += PUNCTUATION.exec(code.slice(i, i + 4))![0].length;
        }
        let value = code.slice(start, Math.min(i, code.length));
        let at = depth;
        if (type === 'punct') {
            if (value === '(' || value === '[' || value === '{') depth++;
            else if (value === ')' || value === ']' || value === '}') at = --depth;
        }
        tokens.push({ type, value, start, end: Math.min(i, code.length), depth: at, newline });
        newline = false;
    }
    return { tokens, depth, open };
}

/** Whether `code` is unfinished: open brackets, an open template literal or block comment. */
export function isIncomplete(code: string): boolean {
    let lexed = lex(code);
    return lexed.depth > 0 || lexed.open;
}

/** Whether a token ends an expression, so that a line break after it may end the statement. */
function endsExpression(token: Token): boolean {
    if (token.type !== 'punct') return true;
    return token.value === ')' || token.value === ']' || token.value === '}' || token.value === '++'
        || token.value === '--';
}

/** Whether a token on a new line goes on with the expression before it. */
function continuesExpression(token: Token): boolean {
    if (token.type === 'name') return token.value === 'in' || token.value === 'instanceof';
    if (token.type !== 'punct') return false;
    return ['{', '}', ';', '!', '~', '++', '--'].indexOf(token.value) < 0;
}

/** Whether the top-level token `k` starts a statement (a line that goes on with the expression before it does not). */
function startsStatement(tokens: Token[], k: number): boolean {
    let previous = tokens[k - 1];
    if (previous === undefined) return true;
    if (previous.type === 'punct' && previous.value === ';') return previous.depth === 0;
    let token = tokens[k]!;
    let continues = continuesExpression(token) || (token.type === 'string' && token.value.charAt(0) === '`');
    if (previous.type === 'punct' && previous.value === '}' && previous.depth === 0) return !continues;
    return token.newline && endsExpression(previous) && !continues;
}

/** The index after the bracket opened at `j` closes. */
function skipBracket(tokens: Token[], j: number): number {
    let depth = tokens[j]!.depth;
    for (let k = j + 1; k < tokens.length; k++) {
        let token = tokens[k]!;
        if (token.depth === depth && (token.value === ')' || token.value === ']' || token.value === '}')) return k + 1;
    }
    return tokens.length;
}

/** The index after the expression starting at `j` (a declarator's initializer or a default value). */
function skipExpression(tokens: Token[], j: number, depth: number, close?: string): number {
    let start = j;
    for (; j < tokens.length; j++) {
        let token = tokens[j]!;
        if (token.depth < depth) return j;
        if (token.depth === depth && (token.value === ',' || token.value === ';' || token.value === close)) return j;
        if (token.depth === depth && token.newline && j > start && endsExpression(tokens[j - 1]!)
            && !continuesExpression(token)) return j;
    }
    return j;
}

/** Collect the names bound by the destructuring pattern opened at `j`; returns the index after it. */
function patternNames(tokens: Token[], j: number, names: string[]): number {
    let open = tokens[j]!;
    let object = open.value === '{';
    let close = object ? '}' : ']';
    let inner = open.depth + 1;
    j++;
    while (j < tokens.length) {
        let token = tokens[j]!;
        if (token.depth === open.depth && token.value === close) return j + 1;
        if (token.depth !== inner || token.value === ',' || token.value === '...') {
            j++;
            continue;
        }
        if (object && (token.value === '[' || tokens[j + 1]?.value === ':')) {
            // A key (maybe computed) before the ':' and the target.
            j = token.value === '[' ? skipBracket(tokens, j) : j + 1;
            if (tokens[j]?.value === ':') j++;
        }
        let target = tokens[j];
        if (target === undefined) return j;
        if (target.value === '{' || target.value === '[') {
            j = patternNames(tokens, j, names);
        } else {
            if (target.type === 'name') names.push(target.value);
            j++;
        }
        if (tokens[j]?.value === '=') j = skipExpression(tokens, j + 1, inner, close);
    }
    return j;
}

/** Collect the names a `var` / `let` / `const` declaration binds, from its first declarator at `j`; returns its end. */
function declaratorNames(tokens: Token[], j: number, names: string[]): number {
    while (j < tokens.length) {
        let token = tokens[j]!;
        if (token.type === 'name') {
            names.push(token.value);
            j++;
        } else if (token.value === '{' || token.value === '[') {
            j = patternNames(tokens, j, names);
        } else {
            return j;
        }
        if (tokens[j]?.value === '=') j = skipExpression(tokens, j + 1, 0);
        if (tokens[j]?.value !== ',' || tokens[j]!.depth !== 0) return j;
        j++;
    }
    return j;
}

interface Edit {
    readonly at: number;
    readonly remove: number;
    readonly insert: string;
}

function applyEdits(code: string, edits: Edit[]): string {
    for (let edit of edits.slice().sort((a, b) => b.at - a.at)) {
        code = code.slice(0, edit.at) + edit.insert + code.slice(edit.at + edit.remove);
    }
    return code;
}

/** Whether `code` is a single expression. */
function isExpression(code: string, Ctor: FunctionConstructor = Function): boolean {
    if (code.trim() === '') return false;
    try {
        new Ctor(`return (${code}\n);`);
        return true;
    } catch {
        return false;
    }
}

export interface Compiled {
    /** The function body: `with (scope) { … }`, returning the value of a last expression. */
    readonly body: string;
    /** The names the input declares at its top level, which the scope must hold before it runs. */
    readonly names: string[];
    /** Whether the body is that of an async function (a top-level `await`, GraalJS only). */
    readonly async: boolean;
}

/**
 * The `import` declaration whose `import` keyword is the top-level token `k`, as a `var` declaration of the names it
 * binds (a side-effect import: just the call); `undefined` if it is none (`import(…)`, `import.meta`). `end` is the
 * index after it.
 */
function importDeclaration(tokens: Token[], k: number, wait: string, names: string[]): { text: string; end: number } | undefined {
    let j = k + 1;
    let next = tokens[j];
    if (next === undefined || next.value === '(' || next.value === '.') return undefined;
    let parts: string[] = [];
    let namespace: string | undefined;
    if (next.type === 'name' && next.value !== 'from') {
        parts.push(`default: ${next.value}`);
        names.push(next.value);
        j++;
        if (tokens[j]?.value === ',') j++;
    }
    if (tokens[j]?.value === '*' && tokens[j + 1]?.value === 'as' && tokens[j + 2]?.type === 'name') {
        namespace = tokens[j + 2]!.value;
        names.push(namespace);
        j += 3;
    } else if (tokens[j]?.value === '{') {
        let close = skipBracket(tokens, j);
        for (let i = j + 1; i < close - 1; i++) {
            let token = tokens[i]!;
            if (token.value === ',') continue;
            let local = token.value;
            let imported = token.type === 'string' ? token.value : local;
            if (tokens[i + 1]?.value === 'as' && tokens[i + 2] !== undefined) {
                local = tokens[i + 2]!.value;
                i += 2;
            }
            parts.push(`${imported}: ${local}`);
            names.push(local);
        }
        j = close;
    }
    if (parts.length > 0 || namespace !== undefined) {
        if (tokens[j]?.value !== 'from') return undefined;
        j++;
    }
    let specifier = tokens[j];
    if (specifier?.type !== 'string') return undefined;
    j++;
    // Import attributes (`with { type: 'json' }`) are left to the module loader's defaults.
    if ((tokens[j]?.value === 'with' || tokens[j]?.value === 'assert') && tokens[j + 1]?.value === '{') j = skipBracket(tokens, j + 1);
    let module = `${wait}${IMPORT}(${specifier.value})`;
    let text: string;
    if (namespace === undefined && parts.length === 0) text = `void ${module};`;
    else if (namespace === undefined) text = `var { ${parts.join(', ')} } = ${module};`;
    else if (parts.length === 0) text = `var ${namespace} = ${module};`;
    else text = `var ${namespace} = ${module}, { ${parts.join(', ')} } = ${namespace};`;
    return { text, end: j };
}

/** Rewrite an input for the REPL's scope (see the top of this file). */
export function compile(code: string): Compiled {
    let tokens = tokenize(code);
    let topLevel = (value: string): boolean => tokens.some((token, k) => token.depth === 0 && token.type === 'name'
        && token.value === value && (value !== 'import' || (startsStatement(tokens, k) && tokens[k + 1]?.value !== '('
            && tokens[k + 1]?.value !== '.')));
    let async = AsyncFunction !== undefined && (topLevel('await') || topLevel('import'));
    let Ctor = async ? AsyncFunction! : Function;
    let names: string[] = [];
    let edits: Edit[] = [];
    let hoisted: string[] = [];
    for (let k = 0; k < tokens.length; k++) {
        let token = tokens[k]!;
        if (token.depth !== 0 || token.type !== 'name' || !startsStatement(tokens, k)) continue;
        let next = tokens[k + 1];
        if (token.value === 'import') {
            let declaration = importDeclaration(tokens, k, async ? 'await ' : '', names);
            if (declaration === undefined) continue;
            let stop = tokens[declaration.end - 1]!.end;
            if (tokens[declaration.end]?.value === ';') stop = tokens[declaration.end]!.end;
            edits.push({ at: token.start, remove: stop - token.start, insert: declaration.text });
            k = declaration.end - 1;
            continue;
        }
        if (token.value === 'var' || token.value === 'const'
            || (token.value === 'let' && next !== undefined && (next.type === 'name' || next.value === '['
                || next.value === '{'))) {
            if (token.value !== 'var') edits.push({ at: token.start, remove: token.value.length, insert: 'var' });
            k = declaratorNames(tokens, k + 1, names) - 1;
        } else if (token.value === 'function') {
            let j = k + 1;
            if (tokens[j]?.value === '*') j++;
            let name = tokens[j];
            if (name?.type !== 'name' || tokens[j + 1]?.value !== '(') continue;
            let body = skipBracket(tokens, j + 1);
            if (tokens[body]?.value !== '{') continue;
            let end = skipBracket(tokens, body);
            names.push(name.value);
            // Hoisted like a declaration: assigned before the other statements, an empty statement in its place.
            let stop = tokens[end - 1]!.end;
            hoisted.push(`${name.value} = ${code.slice(token.start, stop)};`);
            edits.push({ at: token.start, remove: stop - token.start, insert: ';' });
            k = end - 1;
        }
    }
    let source = applyEdits(code, edits);

    // The last statement, if it is an expression, is the result: the longest such tail of the top-level statements.
    let rewritten = tokenize(source);
    let last = rewritten.length;
    while (last > 0 && rewritten[last - 1]!.value === ';' && rewritten[last - 1]!.depth === 0) last--;
    let end = last > 0 ? rewritten[last - 1]!.end : 0;
    let split = -1;
    for (let k = last - 1; k >= 0; k--) {
        if (rewritten[k]!.depth !== 0 || !startsStatement(rewritten, k)) continue;
        if (isExpression(source.slice(rewritten[k]!.start, end), Ctor)) split = rewritten[k]!.start;
        else if (split >= 0) break;
    }
    // No line breaks of its own before the input's text, so that errors name the lines as typed. The text before the
    // split ends with the line break before the last statement, if there is one, so `return` may follow it directly.
    let start = `with (${SCOPE}) {${hoisted.join(' ')}`;
    let statements = `${start}${source}\n}`;
    let body = statements;
    if (split >= 0) {
        body = `${start}${source.slice(0, split)}return (${source.slice(split, end)}\n);\n}`;
        // The statements before the split may not stand on their own (a misjudged statement start): no result then.
        try {
            new Ctor(SCOPE, body);
        } catch {
            body = statements;
        }
    }
    return { body, names: names.filter((name, i) => names.indexOf(name) === i), async };
}

/** A function that runs a compiled input in a scope. */
type Runner = (scope: Record<string, unknown>, importer?: (specifier: string) => unknown) => unknown;

/** The names a value offers: its properties and those of its prototypes. */
function namesOf(value: unknown): string[] {
    let names = new Set<string>();
    let object: unknown = value;
    if (object === null || object === undefined) return [];
    if (typeof object !== 'object' && typeof object !== 'function') object = Object(object);
    while (object !== null && object !== undefined) {
        for (let name of Object.getOwnPropertyNames(object)) names.add(name);
        object = Object.getPrototypeOf(object);
    }
    return Array.from(names);
}

const IDENTIFIER = /^[A-Za-z_$][\w$]*$/;

/**
 * The engine's root `require`, which belongs to no module: what the REPL loads gets no more rights than a program has
 * (this module's own `require` is a ROM library's).
 */
const globalRequire = globalObject.require as typeof require;

/** `require` for code typed into the REPL: relative ids resolve against the working directory. */
function makeRequire(cwd: () => string): typeof require {
    let map = (id: string): string => (id === '.' || id === '..' || id.startsWith('./') || id.startsWith('../')
        ? resolve(cwd(), id) : id);
    let replRequire = ((id: string) => globalRequire(map(id))) as typeof require;
    Object.defineProperties(replRequire, {
        resolve: { value: (id: string) => globalRequire.resolve(map(id)) },
        uncached: { value: (id: string) => globalRequire.uncached(map(id)) },
        paths: {
            get: () => globalRequire.paths,
            set: (paths: string[]) => { globalRequire.paths = paths; },
            enumerable: true,
        },
        cache: { get: () => globalRequire.cache, enumerable: true },
    });
    return replRequire;
}

/** A namespace for a CommonJS module, as `import * as` sees it: the module's members and `default` = the module. */
function namespaceOf(module: unknown): unknown {
    if (module === null || (typeof module !== 'object' && typeof module !== 'function')) return { default: module };
    let esModule = (module as { __esModule?: unknown }).__esModule === true;
    return Object.create(module as object, { default: { value: esModule ? (module as { default?: unknown }).default : module } });
}

/** `import` for code typed into the REPL; relative specifiers resolve against the working directory. */
function makeImport(cwd: () => string, replRequire: typeof require): (specifier: string) => unknown {
    let map = (id: string): string => (id === '.' || id === '..' || id.startsWith('./') || id.startsWith('../')
        ? resolve(cwd(), id) : id);
    if (GRAAL) {
        // Through eval: the ROM is compiled for Rhino too, which cannot parse import().
        let dynamicImport = evaluate('(specifier) => import(specifier)') as (specifier: string) => Promise<unknown>;
        return (specifier) => dynamicImport(map(specifier));
    }
    return (specifier) => namespaceOf(replRequire(specifier));
}

export interface ReplOptions {
    /** The working directory relative `require` ids resolve against (default: process.cwd()). */
    readonly cwd?: () => string;
}

/** A REPL context: the scope of the inputs, run one by one. */
export class Repl {
    #scope!: Record<string, unknown>;
    readonly #require: typeof require;
    /** The global names before the running input, until its new globals have been adopted. */
    #before: Set<string> | undefined;

    /** What an `import` declaration loads: a promise of the namespace on GraalJS, else the namespace. */
    readonly #import: (specifier: string) => unknown;

    constructor(options: ReplOptions = {}) {
        let cwd = options.cwd ?? (() => process.cwd());
        this.#require = makeRequire(cwd);
        this.#import = makeImport(cwd, this.#require);
        this.clear();
    }

    /** The REPL's variables (`_` and `_error` included). */
    get scope(): Record<string, unknown> {
        return this.#scope;
    }

    /** Forget every variable. */
    clear(): void {
        this.#scope = Object.create(null) as Record<string, unknown>;
        this.#scope.require = this.#require;
    }

    /** Run one input; returns the value of its last statement if that is an expression. It may block. */
    run(code: string): unknown {
        // An input that was stopped (Ctrl+C) never got to adopt its globals.
        this.settle();
        let compiled = compile(code);
        let fn = new (compiled.async ? AsyncFunction! : Function)(SCOPE, IMPORT, compiled.body) as Runner;
        let scope = this.#scope;
        for (let name of compiled.names) if (!(name in scope)) scope[name] = undefined;
        this.#before = new Set(Object.getOwnPropertyNames(globalObject));
        try {
            return fn(scope, this.#import);
        } finally {
            this.settle();
        }
    }

    /**
     * Move the globals that the last input created by assigning to an undeclared name into the scope, so they don't
     * leak to other programs. Called by `run`; call it after stopping an input.
     */
    settle(): void {
        let before = this.#before;
        if (before === undefined) return;
        this.#before = undefined;
        for (let name of Object.getOwnPropertyNames(globalObject)) {
            if (before.has(name)) continue;
            let descriptor = Object.getOwnPropertyDescriptor(globalObject, name);
            if (descriptor === undefined || !descriptor.configurable || !('value' in descriptor)) continue;
            this.#scope[name] = descriptor.value;
            delete globalObject[name];
        }
    }

    /** readline completer: names, properties after a `.`, module names in `require('…`. */
    complete(line: string): [string[], string] {
        let module = /\brequire\(\s*(['"])([^'"]*)$/.exec(line);
        if (module !== null) return [this.#modules(module[2]!), module[2]!];
        let match = /([A-Za-z_$][\w$]*(?:\.[A-Za-z_$][\w$]*)*)?(\.)?([A-Za-z_$][\w$]*)?$/.exec(line);
        let path = match?.[1] ?? '';
        let dot = match?.[2] === '.';
        let partial = match?.[3] ?? '';
        if (!dot && path !== '') {
            // `Math` without a dot: complete the last name of the path itself.
            let last = path.lastIndexOf('.');
            partial = path.slice(last + 1);
            path = last < 0 ? '' : path.slice(0, last);
            dot = last >= 0;
        }
        let names: string[];
        if (!dot) {
            names = Object.keys(this.#scope).concat(namesOf(globalObject));
        } else {
            try {
                let target = (new Function(SCOPE, `with (${SCOPE}) { return (${path}\n); }`) as Runner)(this.#scope);
                names = namesOf(target);
            } catch {
                return [[], partial];
            }
        }
        let hits = names.filter((name, i) => name.startsWith(partial) && IDENTIFIER.test(name)
            && names.indexOf(name) === i).sort();
        return [hits, partial];
    }

    /** The modules on require.paths starting with `partial` (the ROM's own internals left out). */
    #modules(partial: string): string[] {
        if (partial.startsWith('.') || partial.startsWith('/')) return [];
        let found = new Set<string>();
        for (let dir of globalRequire.paths) {
            let entries: string[];
            try {
                entries = fs.readdirSync(dir);
            } catch {
                continue;
            }
            for (let entry of entries) {
                let name = entry.replace(/\.js$/, '');
                if (name !== 'internal' && name.startsWith(partial)) found.add(name);
            }
        }
        return Array.from(found).sort();
    }
}
