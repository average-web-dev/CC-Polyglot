// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Lua's language model of the API reference: Lua's API (extract-lua.mjs → build/lua/lua.json) laid out as the
// TypeScript model (build/api/ts.json) lays out the same members, so that one neutral section describes both.
//
// Usage: node lua-api.mjs <lua.json> <ts.json> <parity-exceptions.json> <output (build/api/lua.json)>
//
// The mapping rules are those of the parity check (check-parity.mjs):
// - a `x/async` module is the form of `x` that waits in a task: its members join `x`'s, as `form: 'async'`;
// - `C.new` is the constructor of the class `C`: its signatures go to the member `C`;
// - a member Lua names differently (`renamed` in the exceptions) gets JS's id and keeps Lua's name;
// - a data shape or object is placed on the module where TypeScript has it; a type that is a data shape in TypeScript
//   is one in Lua too (its methods become fields `name()`, as in TypeScript).
// What Lua does not have is listed under `missing` with the reason of its exception, for the site's notes; a member
// Lua gives in its own form (`mapped`) is listed there too, with the Lua members that give it.

import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [luaFile, tsFile, exceptionsFile, outFile] = process.argv.slice(2).map((p) => path.resolve(p));
const lua = JSON.parse(fs.readFileSync(luaFile, 'utf8')).modules;
const ts = JSON.parse(fs.readFileSync(tsFile, 'utf8')).modules;
const exceptions = JSON.parse(fs.readFileSync(exceptionsFile, 'utf8'));

const ASYNC = '/async';
const TYPE_KINDS = new Set(['shape', 'object', 'class']);

/** TypeScript's types: name → { module, kind }. */
const tsTypes = new Map();
for (const [module, { members }] of Object.entries(ts)) {
    for (const [id, member] of Object.entries(members)) {
        const kind = member.forms[0]?.kind;
        if (!id.includes('.') && TYPE_KINDS.has(kind) && !tsTypes.has(id)) tsTypes.set(id, { module, kind });
    }
}

const out = {};
const moduleOf = (id) => (out[id] ??= { doc: undefined, members: {} });
const add = (module, id, forms) => (moduleOf(module).members[id] ??= { forms: [] }).forms.push(...forms);

// 1. Modules: `x/async` joins `x`.
for (const [id, module] of Object.entries(lua)) {
    const target = id.endsWith(ASYNC) ? id.slice(0, -ASYNC.length) : id;
    if (!id.endsWith(ASYNC)) moduleOf(target).doc = module.doc;
    for (const [memberId, member] of Object.entries(module.members)) {
        add(target, memberId, member.forms.map((form) => ({
            ...form, module: form.module ?? id,
            ...(form.method ? { form: 'instance' } : id.endsWith(ASYNC) ? { form: 'async' } : {}),
        })));
    }
}

// 2. Constructors: `C.new` → `C`.
for (const module of Object.values(out)) {
    for (const [id, member] of Object.entries(module.members)) {
        if (!id.endsWith('.new')) continue;
        const cls = id.slice(0, -'.new'.length);
        const { doc, module: owner, signatures } = member.forms[0];
        module.members[cls] = { forms: [{ name: cls, kind: 'class', module: owner, doc, luaName: `${cls}.new`, signatures }] };
        delete module.members[id];
    }
}

// 3. Members Lua names differently.
for (const [key, { lua: luaName }] of Object.entries(exceptions.renamed ?? {})) {
    const [where, member] = key.split('#');
    const owner = where === 'types' ? member.split('.')[0] : undefined;
    const luaId = owner !== undefined ? `${owner}.${luaName}` : luaName;
    for (const module of Object.values(out)) {
        if (owner === undefined && module !== out[where]) continue;
        const found = module.members[luaId];
        if (found === undefined) continue;
        if (found.forms[0].kind === 'shape') continue;
        module.members[member] = found;
        delete module.members[luaId];
    }
}

// 4. Types: on TypeScript's module, in TypeScript's kind.
const typeMembers = (module, name) => Object.keys(module.members).filter((id) => id === name || id.startsWith(`${name}.`));
for (const module of Object.values(out)) {
    const names = Object.entries(module.members)
        .filter(([id, member]) => !id.includes('.') && TYPE_KINDS.has(member.forms[0].kind)).map(([id]) => id);
    for (const name of names) {
        const tsType = tsTypes.get(name);
        if (tsType === undefined) continue;
        const ids = typeMembers(module, name);
        const moved = Object.fromEntries(ids.map((id) => [id, module.members[id]]));
        for (const id of ids) delete module.members[id];
        if (tsType.kind === 'shape' && moved[name].forms[0].kind !== 'shape') {
            // An object of Lua (with methods) that TypeScript declares as data: its fields and methods as fields.
            const fields = Object.entries(moved).filter(([id]) => id !== name).map(([id, member]) => {
                const form = member.forms[0];
                const field = id.slice(name.length + 1);
                return form.kind === 'function'
                    ? { name: `${field}()`, type: form.signatures?.[0]?.returns ?? 'nil', method: true, doc: form.doc }
                    : { name: field, type: form.type, doc: form.doc };
            });
            for (const id of Object.keys(moved)) if (id !== name) delete moved[id];
            moved[name] = { forms: [{ ...moved[name].forms[0], kind: 'shape', fields }] };
        }
        const target = moduleOf(tsType.module);
        for (const [id, member] of Object.entries(moved)) {
            target.members[id] = { forms: member.forms.map((form) => ({ ...form, module: tsType.module })) };
        }
    }
}

// 5. The native events: their arguments are written after the description, `… (id: number, url: string)`.
for (const member of Object.values(out['events:native']?.members ?? {})) {
    const form = member.forms[0];
    const match = form.kind === 'event' ? /^(.*?)\s*\(([^()]*)\)$/s.exec(form.doc ?? '') : null;
    if (match === null) continue;
    const params = match[2].split(',').map((part) => part.trim()).filter((part) => part !== '').map((part) => {
        const [name, type = 'any'] = part.split(/:\s*/);
        return { name: name.replace(/\?$/, ''), type, optional: name.endsWith('?'), rest: false, doc: '' };
    });
    member.forms[0] = { ...form, doc: match[1] || undefined, signatures: [{ params, returns: 'nil' }] };
}

// 6. Which forms a member has when it has several: blocking, with a callback, in a task.
for (const module of Object.values(out)) {
    for (const member of Object.values(module.members)) {
        if (member.forms.length < 2) continue;
        for (const form of member.forms) {
            if (form.form !== undefined) continue;
            const params = form.signatures?.[0]?.params ?? [];
            if (form.name.endsWith('Sync')) form.form = 'sync';
            else if (params.at(-1)?.name === 'callback') form.form = 'callback';
        }
    }
}

/**
 * An exception's reason in the reader's words, without the plan's references (`L4:`, `(Q22 of 20.L)`), and whether
 * it is planned for a later stage.
 */
function note(reason, what) {
    const planned = /^L\d+\b/.test(reason);
    if (/^L\d+: not written in Lua yet\.?$/.test(reason)) return { note: `Lua does not have this ${what} yet.`, planned };
    const text = reason
        .replace(/^L\d+(?:\s*\(Q\d+\))?:\s*/, '')
        .replace(/\b(?:wait for|comes? with) L\d+\b/g, 'come later')
        .replace(/\s*\((?:Q\d+(?: of 20\.L)?|L\d+|the user's decision[^)]*)\)/g, '');
    return { note: text.charAt(0).toUpperCase() + text.slice(1), planned };
}

const missing = { modules: {}, members: {} };
// A module Lua does not have may still be where TypeScript places a type Lua has (`TtyHandle` on `tty`).
const luaModules = new Set(Object.keys(lua).map((id) => (id.endsWith(ASYNC) ? id.slice(0, -ASYNC.length) : id)));
for (const [module, reason] of Object.entries(exceptions.modules ?? {})) {
    if (!luaModules.has(module)) missing.modules[module] = note(reason, 'module');
}
for (const [key, reason] of Object.entries(exceptions.members ?? {})) {
    const [where, member] = key.split('#');
    if (where === 'types') {
        const type = member.split('.')[0];
        const module = tsTypes.get(type)?.module;
        if (module !== undefined) missing.members[`${module}#${member}`] = note(reason, 'member');
    } else {
        missing.members[key] = note(reason, 'member');
    }
}

// A capability Lua gives in its own form (`mapped`, L6 Q5): the member's note names the Lua members.
const luaName = (target) => {
    const [where, member] = target.split('#');
    return where === 'types' ? member : `${where}.${member}`;
};
for (const [key, { lua: targets, reason }] of Object.entries(exceptions.mapped ?? {})) {
    const [where, member] = key.split('#');
    const module = where === 'types' ? tsTypes.get(member.split('.')[0])?.module : where;
    if (module === undefined) continue;
    missing.members[`${module}#${member}`] = { ...note(reason, 'member'), mapped: targets.map(luaName) };
}

fs.mkdirSync(path.dirname(outFile), { recursive: true });
const sorted = Object.fromEntries(Object.entries(out).sort(([a], [b]) => a.localeCompare(b)));
fs.writeFileSync(outFile, `${JSON.stringify({ language: 'lua', label: 'Lua', modules: sorted, missing }, null, 1)}\n`);
