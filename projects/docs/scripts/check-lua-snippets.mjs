// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Checks the Lua code blocks of the pages and fragments: each must parse as Lua 5.2 (Cobalt's dialect), and what it
// takes from our modules must exist in Lua's API (build/lua/lua.json, from the LuaLS stubs): `require('x')` names a
// module of ours or Lua's own, and `m.member` / `m:member` of a module bound with `local m = require('x')` (or
// `require('x').member`) is a member of it. Values a call returns are not followed.
//
// The tutorials (pages under `tutorials/`) give every TypeScript block a Lua twin. A page that cannot have one yet is
// listed with the reason in the twin exceptions (`{ "lua": { "tutorials/<page>.md": reason } }`); the list may only
// shrink: a listed page whose blocks all have twins fails too.
//
// Usage: node check-lua-snippets.mjs <lua.json> <twin-exceptions.json> <pages directory>...
//
// A block is skipped with `no-check` in its info string (```lua no-check), with the reason next to it in the page.

import luaparse from 'luaparse';
import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [modelFile, twinFile, ...pageDirs] = process.argv.slice(2).map((p) => path.resolve(p));
const model = JSON.parse(fs.readFileSync(modelFile, 'utf8'));
const twinExceptions = JSON.parse(fs.readFileSync(twinFile, 'utf8')).lua ?? {};

/** Lua's own modules, which `require` loads too. */
const LUA_MODULES = new Set(['string', 'table', 'math', 'coroutine', 'utf8', 'bit32', 'debug', 'io']);

/** The names Lua code may use on each of our modules: every form's name and the class of a `C.new`. */
const MODULES = new Map(Object.entries(model.modules).map(([name, { members }]) => {
    const names = new Set();
    for (const member of Object.values(members)) {
        for (const form of member.forms) names.add(form.name.split(/[.:]/)[0]);
    }
    return [name, names];
}));

/** Every Markdown file below `dir`. */
function pages(dir) {
    return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
        const file = path.join(dir, entry.name);
        if (entry.isDirectory()) return entry.name.startsWith('.') || entry.name === 'public' ? [] : pages(file);
        return entry.name.endsWith('.md') ? [file] : [];
    });
}

const FENCE = /^(\s*)(`{3,}|~{3,})\s*(\w*)(.*)$/;
const unindent = (indent) => (line) => (line.startsWith(indent) ? line.slice(indent.length) : line);

/**
 * The checked Lua blocks of a page ({ code, line: the 1-based line of the first code line }), and the lines of its
 * TypeScript blocks that no Lua block follows.
 */
function blocks(text) {
    const lines = text.split('\n');
    const lua = [];
    const withoutTwin = [];
    for (let i = 0; i < lines.length; i++) {
        const open = FENCE.exec(lines[i]);
        if (open === null) continue;
        const [, indent, fence, lang, info] = open;
        let end = i + 1;
        while (end < lines.length && !lines[end].trimStart().startsWith(fence)) end++;
        if (lang === 'lua' && !info.trim().split(/\s+/).includes('no-check')) {
            const code = lines.slice(i + 1, end).map(unindent(indent));
            lua.push({ code: code.join('\n'), line: i + 2 });
        } else if (lang === 'ts') {
            let next = end + 1;
            while (next < lines.length && lines[next].trim() === '') next++;
            if (FENCE.exec(lines[next] ?? '')?.[3] !== 'lua') withoutTwin.push(i + 1);
        }
        i = end;
    }
    return { lua, withoutTwin };
}

/** The module a `require('x')` call names, or undefined for anything else. */
function requiredModule(node) {
    if (node?.type !== 'CallExpression' && node?.type !== 'StringCallExpression') return undefined;
    if (node.base.type !== 'Identifier' || node.base.name !== 'require') return undefined;
    const argument = node.type === 'StringCallExpression' ? node.argument : node.arguments[0];
    if (argument?.type !== 'StringLiteral') return undefined;
    return argument.raw.slice(1, -1);
}

/** Visit every node of a syntax tree. */
function walk(node, visit) {
    if (node === null || typeof node !== 'object') return;
    if (Array.isArray(node)) return node.forEach((child) => walk(child, visit));
    if (typeof node.type === 'string') visit(node);
    for (const [key, value] of Object.entries(node)) if (key !== 'loc' && key !== 'range') walk(value, visit);
}

const errors = [];
let count = 0;
const excused = new Set();
for (const pagesDir of pageDirs) for (const page of fs.existsSync(pagesDir) ? pages(pagesDir) : []) {
    const where = path.relative(process.cwd(), page);
    const name = path.relative(pagesDir, page).split(path.sep).join('/');
    const { lua, withoutTwin } = blocks(fs.readFileSync(page, 'utf8'));
    if (name.startsWith('tutorials/')) {
        if (Object.hasOwn(twinExceptions, name)) {
            excused.add(name);
            if (withoutTwin.length === 0) errors.push(`${where}: all blocks have Lua twins: drop it from the list.`);
        } else {
            for (const line of withoutTwin) errors.push(`${where}:${line}: no Lua twin follows this TypeScript block.`);
        }
    }
    for (const block of lua) {
        count++;
        const at = (loc) => `${where}:${block.line + (loc?.start.line ?? 1) - 1}`;
        let tree;
        try {
            tree = luaparse.parse(block.code, { luaVersion: '5.2', locations: true });
        } catch (error) {
            const message = error.message.replace(/^\[\d+:\d+\] /, '');
            errors.push(`${where}:${block.line + (error.line ?? 1) - 1}: ${message}`);
            continue;
        }

        const bound = new Map(); // local name → module
        const checkRequire = (node) => {
            const module = requiredModule(node);
            if (module !== undefined && !MODULES.has(module) && !LUA_MODULES.has(module)) {
                errors.push(`${at(node.loc)}: require('${module}'): Lua has no such module.`);
            }
            return module;
        };
        walk(tree, (node) => {
            if (node.type === 'LocalStatement') {
                node.variables.forEach((variable, index) => {
                    const module = checkRequire(node.init[index]);
                    if (module !== undefined && MODULES.has(module)) bound.set(variable.name, module);
                    else bound.delete(variable.name);
                });
            } else if (node.type === 'MemberExpression') {
                const module = node.base.type === 'Identifier' ? bound.get(node.base.name) : checkRequire(node.base);
                const names = module === undefined ? undefined : MODULES.get(module);
                if (names !== undefined && !names.has(node.identifier.name)) {
                    errors.push(`${at(node.loc)}: ${module} has no member ${node.identifier.name} in Lua.`);
                }
            } else if (node.type === 'CallExpression' || node.type === 'StringCallExpression') {
                checkRequire(node);
            }
        });
    }
}

for (const name of Object.keys(twinExceptions)) {
    if (!excused.has(name)) errors.push(`${name}: no such tutorial page: remove it from the twin exceptions.`);
}

if (errors.length > 0) {
    console.error('The Lua code blocks of the pages are not valid (mark a block not meant to be checked no-check):\n');
    for (const error of [...new Set(errors)]) console.error(error);
    process.exit(1);
}
const missing = Object.keys(twinExceptions).length;
console.log(`${count} Lua code blocks parse and use Lua's API; ${missing} tutorial pages still lack Lua twins.`);
