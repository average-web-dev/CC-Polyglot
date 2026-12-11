// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The parity check of the languages (Q31 of 20.L): Lua has the same modules and members as JavaScript, member by
// member, except where the exception list says why not.
//
// Usage: node check-parity.mjs <ts.json> <lua.json> <exceptions.json>
//
// Mapping rules from the TS model to Lua's:
// - a `x/async` module of Lua is `x`'s async form (`x/promises` in JS), so it adds no members of its own;
// - a class's constructor `new C` is `C.new` in Lua: Lua's member `C.new` is TS's member `C`;
// - a property is a field (both are members with the same id);
// - a method of a data shape (`isFile()` of `FsStats` in TS) is the member `isFile` (`stats:isFile()` in Lua).
// Positions and indices (+1 in Lua) are not compared yet (`@Index`, #109).
//
// The data shapes and objects of the models (`FsStats`, `HttpResponseHandle`) are compared by name across modules,
// their fields and members too; a type only TS has is excused by the exception of its module.
//
// The exceptions (`{ "modules": { "<module>": "<reason>" }, "members": { "<module>#<member>": "<reason>" } }`, a
// type's as `types#<Type>` or `types#<Type>.<member>`) may only shrink: an exception for a module or member that is
// no difference any more fails too. `renamed` (`{ "<key>": { "lua": "<name>", "reason": "…" } }`, keys as for
// members) names a member Lua has under another name (`end` is a keyword there); a stale one fails as well.

import fs from 'node:fs';
import process from 'node:process';

const [tsFile, luaFile, exceptionsFile] = process.argv.slice(2);
const ts = JSON.parse(fs.readFileSync(tsFile, 'utf8')).modules;
const lua = JSON.parse(fs.readFileSync(luaFile, 'utf8')).modules;
const exceptions = JSON.parse(fs.readFileSync(exceptionsFile, 'utf8'));
const moduleExceptions = exceptions.modules ?? {};
const memberExceptions = exceptions.members ?? {};
const renamed = exceptions.renamed ?? {};

/**
 * Split a model's members: the data shapes and objects (`kind` shape / object, with their `<Type>.<member>`s, by type
 * name across modules: each model places a type on the first module that reaches it, which need not be the same
 * module) and the rest, by module. `mapModule` / `mapMember` apply the mapping rules.
 */
function split(model, mapModule = (id) => id, mapMember = (id) => id) {
    const modules = new Map();
    const types = new Map();
    for (const [id, module] of Object.entries(model)) {
        const target = mapModule(id);
        const typeNames = new Set(Object.entries(module.members)
            .filter(([, member]) => member.forms.some((f) => f.kind === 'shape' || f.kind === 'object'))
            .map(([name]) => name));
        const members = modules.get(target) ?? new Set();
        for (const [name, member] of Object.entries(module.members)) {
            const owner = typeNames.has(name) ? name : typeNames.has(name.split('.')[0]) ? name.split('.')[0] : undefined;
            if (owner === undefined) {
                members.add(mapMember(name));
                continue;
            }
            const type = types.get(owner) ?? { module: target, members: new Set() };
            if (name !== owner) type.members.add(name.slice(owner.length + 1));
            for (const form of member.forms) {
                for (const field of form.fields ?? []) type.members.add(field.name.replace(/\(\)$/, ''));
            }
            types.set(owner, type);
        }
        modules.set(target, members);
    }
    return { modules, types };
}

// Lua's `x/async` is the async form of `x`; `C.new` is the constructor `C`.
const { modules: luaModules, types: luaTypes } = split(lua,
    (id) => (id.endsWith('/async') ? id.slice(0, -'/async'.length) : id),
    (id) => (id.endsWith('.new') ? id.slice(0, -'.new'.length) : id));
const { modules: tsModules, types: tsTypes } = split(ts);

const errors = [];
const usedModules = new Set();
const usedMembers = new Set();

// A member Lua calls by another name (`end` is a keyword there): Lua's name counts as JS's.
for (const [key, { lua: luaName }] of Object.entries(renamed)) {
    const [where, member] = key.split('#');
    const owner = where === 'types' ? member.split('.')[0] : undefined;
    const set = owner !== undefined ? luaTypes.get(owner)?.members : luaModules.get(where);
    const jsName = owner !== undefined ? member.slice(owner.length + 1) : member;
    const tsSet = owner !== undefined ? tsTypes.get(owner)?.members : tsModules.get(where);
    if (set === undefined || tsSet === undefined || !set.has(luaName) || !tsSet.has(jsName) || set.has(jsName)) {
        errors.push(`The renaming of \`${key}\` to \`${luaName}\` is stale: remove it.`);
        continue;
    }
    set.delete(luaName);
    set.add(jsName);
}

const allModules = new Set([...tsModules.keys(), ...luaModules.keys()]);
for (const module of [...allModules].sort()) {
    const tsMembers = tsModules.get(module) ?? new Set();
    const luaMembers = luaModules.get(module);
    const differences = [];
    if (!tsModules.has(module)) differences.push(`\`${module}\` is a module of Lua only`);
    else if (luaMembers === undefined) differences.push(`\`${module}\` has no Lua module`);
    else {
        // An exception for a class (`util#MIMEType`) also excuses its members (`MIMEType.toString`).
        const exceptionFor = (member) => [`${module}#${member}`, `${module}#${member.split('.')[0]}`]
            .find((key) => memberExceptions[key] !== undefined);
        for (const member of [...tsMembers].sort()) {
            if (luaMembers.has(member)) continue;
            const key = exceptionFor(member);
            if (key !== undefined) usedMembers.add(key);
            else differences.push(`\`${module}.${member}\` is missing in Lua`);
        }
        for (const member of [...luaMembers].sort()) {
            if (tsMembers.has(member)) continue;
            const key = exceptionFor(member);
            if (key !== undefined) usedMembers.add(key);
            else differences.push(`\`${module}.${member}\` is in Lua only`);
        }
    }
    if (differences.length === 0) continue;
    if (moduleExceptions[module] !== undefined) {
        usedModules.add(module);
        continue;
    }
    errors.push(...differences);
}

// The types, across modules: one only TS has is excused by its module's exception, one only Lua has by its own.
for (const name of [...new Set([...tsTypes.keys(), ...luaTypes.keys()])].sort()) {
    const tsType = tsTypes.get(name);
    const luaType = luaTypes.get(name);
    const excused = (key) => {
        if (memberExceptions[key] === undefined) return false;
        usedMembers.add(key);
        return true;
    };
    if (tsType === undefined || luaType === undefined) {
        const module = (tsType ?? luaType).module;
        if (moduleExceptions[module] !== undefined) {
            usedModules.add(module);
            continue;
        }
        if (!excused(`types#${name}`)) {
            errors.push(`The type \`${name}\` (of \`${module}\`) is ${tsType === undefined ? 'in Lua only' : 'missing in Lua'}`);
        }
        continue;
    }
    for (const member of [...new Set([...tsType.members, ...luaType.members])].sort()) {
        if (tsType.members.has(member) && luaType.members.has(member)) continue;
        if (!excused(`types#${name}.${member}`)) {
            errors.push(`\`${name}.${member}\` is ${tsType.members.has(member) ? 'missing in Lua' : 'in Lua only'}`);
        }
    }
}

for (const module of Object.keys(moduleExceptions)) {
    if (!usedModules.has(module)) errors.push(`The exception for the module \`${module}\` is stale: remove it.`);
}
for (const key of Object.keys(memberExceptions)) {
    if (!usedMembers.has(key)) errors.push(`The exception for \`${key}\` is stale: remove it.`);
}

if (errors.length > 0) {
    console.error('Lua and JavaScript differ (add the Lua side, or an exception with its reason):\n');
    for (const error of errors) console.error(`- ${error}`);
    process.exit(1);
}
