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
// no difference any more fails too; a module Lua has no counterpart of (`globals`) needs a member exception or a
// mapping for each of its members. `renamed` (`{ "<key>": { "lua": "<name>", "reason": "…" } }`, keys as for
// members) names a member Lua has under another name (`end` is a keyword there); a stale one fails as well.
//
// `mapped` (`{ "<key>": { "lua": ["<module>#<member>", "types#<Type>.<member>", …], "reason": "…" } }`, 20.L L6 Q5)
// says which Lua members give a JS member's capability in Lua's form (`globals#fetch` → `http#request`): the JS member
// counts as present, the Lua members as JS's. A key or target naming a class or type (`globals#URL`, `types#Task`)
// covers its members too. A Lua module whose members are all targets needs no exception of its own. Every target
// must exist, so the capability stays checked; an entry whose JS member or a target is gone is stale.

import fs from 'node:fs';
import process from 'node:process';

const [tsFile, luaFile, exceptionsFile] = process.argv.slice(2);
const ts = JSON.parse(fs.readFileSync(tsFile, 'utf8')).modules;
const lua = JSON.parse(fs.readFileSync(luaFile, 'utf8')).modules;
const exceptions = JSON.parse(fs.readFileSync(exceptionsFile, 'utf8'));
const moduleExceptions = exceptions.modules ?? {};
const memberExceptions = exceptions.members ?? {};
const renamed = exceptions.renamed ?? {};
const mapped = exceptions.mapped ?? {};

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

// Capabilities Lua has in its own form: the JS members they cover and the Lua members that give them.
const coveredTs = new Set();
const coveredLua = new Set();
/** Whether `module#member` (or `types#Type.member`) of a model exists: as a member, a type or a type's member. */
function exists(modules, types, key) {
    const [where, member] = key.split('#');
    if (where === 'types') {
        const [type, ...rest] = member.split('.');
        const found = types.get(type);
        return found !== undefined && (rest.length === 0 || found.members.has(rest.join('.')));
    }
    const module = where.endsWith('/async') ? where.slice(0, -'/async'.length) : where;
    return modules.get(module)?.has(member) === true || (types.get(member.split('.')[0])?.module === module);
}
for (const [key, { lua: targets }] of Object.entries(mapped)) {
    const missing = [key, ...targets].filter((k, i) => !exists(i === 0 ? tsModules : luaModules, i === 0 ? tsTypes : luaTypes, k));
    if (missing.length > 0) {
        errors.push(`The mapping of \`${key}\` is stale (${missing.map((k) => `\`${k}\``).join(', ')} not found): fix or remove it.`);
        continue;
    }
    coveredTs.add(key);
    for (const target of targets) {
        const [where, member] = target.split('#');
        coveredLua.add(`${where.endsWith('/async') ? where.slice(0, -'/async'.length) : where}#${member}`);
    }
}
/** Whether a set of mapping keys covers `module#member`, itself or through its class / type. */
const covers = (set, module, member) => set.has(`${module}#${member}`) || set.has(`${module}#${member.split('.')[0]}`);

/** The exception that excuses `module#member`: its own, or its class's (`util#MIMEType` excuses `MIMEType.toString`). */
const exceptionFor = (module, member) => [`${module}#${member}`, `${module}#${member.split('.')[0]}`]
    .find((key) => memberExceptions[key] !== undefined);

const allModules = new Set([...tsModules.keys(), ...luaModules.keys()]);
for (const module of [...allModules].sort()) {
    const tsMembers = tsModules.get(module) ?? new Set();
    const luaMembers = luaModules.get(module);
    const differences = [];
    if (!tsModules.has(module)) {
        if ([...luaMembers].some((member) => !covers(coveredLua, module, member))) {
            differences.push(`\`${module}\` is a module of Lua only`);
        }
    } else if (luaMembers === undefined) {
        // A module Lua has no counterpart of (`globals`): each member mapped or excused on its own.
        for (const member of [...tsMembers].sort()) {
            if (covers(coveredTs, module, member)) continue;
            const key = exceptionFor(module, member);
            if (key !== undefined) usedMembers.add(key);
            else differences.push(`\`${module}.${member}\` has no Lua counterpart`);
        }
    }
    else {
        for (const member of [...tsMembers].sort()) {
            if (luaMembers.has(member) || covers(coveredTs, module, member)) continue;
            const key = exceptionFor(module, member);
            if (key !== undefined) usedMembers.add(key);
            else differences.push(`\`${module}.${member}\` is missing in Lua`);
        }
        for (const member of [...luaMembers].sort()) {
            if (tsMembers.has(member) || covers(coveredLua, module, member)) continue;
            const key = exceptionFor(module, member);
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
        if (tsType === undefined ? coveredLua.has(`types#${name}`) : coveredTs.has(`types#${name}`)) continue;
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
        const covering = tsType.members.has(member) ? coveredTs : coveredLua;
        if (covering.has(`types#${name}`) || covering.has(`types#${name}.${member}`)) continue;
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
