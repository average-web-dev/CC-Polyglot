// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The Lua side of the API (Q31 of 20.L): reads the LuaLS stubs (`---@meta`), the generated ones of the native modules
// (`:common:generateLuaTypes`, checked in at projects/common/src/test/types/lua) and the hand-written ones of the ROM
// (projects/core/src/lua/types), and writes what a program sees in the shape of extract-ts.mjs's model.
//
// Usage: node extract-lua.mjs <output json> <stub directory>...
//
// Read: `---@meta <module>` files (internal modules are left out, as in the TS model), the functions of the table they
// return, and its fields; `---@class` blocks with `---@field`s and their methods (`function C:m()` / `function C.f()`);
// the alias `NativeEvent` (`events:native`); `PeripheralTypeMap` (a module `devices/<type>` per field, with the
// methods of its class and the classes it extends). A module function's id is its name without `Sync`, as in the TS
// model; a class's members are `<Class>.<member>`.

import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [outFile, ...dirs] = process.argv.slice(2).map((p) => path.resolve(p));

/** Class name → { supers, fields: [{ name, type, doc }], methods: [form] }. */
const classes = new Map();
/** Module id → { doc, table: the class its returned table has, local: the returned name }. */
const modules = new Map();
const events = {};

function luaFiles(dir) {
    return fs.readdirSync(dir, { recursive: true, withFileTypes: true })
        .filter((e) => e.isFile() && e.name.endsWith('.lua'))
        .map((e) => path.join(e.parentPath ?? e.path, e.name))
        .sort();
}

function classOf(name) {
    let entry = classes.get(name);
    if (entry === undefined) classes.set(name, entry = { supers: [], fields: [], methods: [] });
    return entry;
}

/** `name? type rest` of a `---@param` / `---@field`: name, optional, type (up to the first space at depth 0), rest. */
function splitTyped(text) {
    const space = text.indexOf(' ');
    let name = space < 0 ? text : text.slice(0, space);
    let rest = space < 0 ? '' : text.slice(space + 1).trim();
    const optional = name.endsWith('?');
    if (optional) name = name.slice(0, -1);
    let depth = 0;
    let end = rest.length;
    for (let i = 0; i < rest.length; i++) {
        const c = rest[i];
        if ('(<{['.includes(c)) depth++;
        else if (')>}]'.includes(c)) depth--;
        else if (c === ' ' && depth === 0 && rest[i - 1] !== ',' && rest[i - 1] !== ':') { end = i; break; }
    }
    return { name, optional, type: rest.slice(0, end), doc: rest.slice(end).trim() };
}

for (const file of dirs.flatMap(luaFiles)) {
    const lines = fs.readFileSync(file, 'utf8').split('\n');
    let meta;
    /** local name → class name. */
    const locals = new Map();
    let pending = { doc: [], params: [], returns: [], overloads: [] };
    let currentClass;
    let alias;
    let returned;

    for (const raw of lines) {
        const line = raw.trimEnd();
        let match;
        if ((match = /^---@meta(?:\s+(\S+))?$/.exec(line))) {
            meta = match[1];
        } else if ((match = /^---@class\s+([\w.]+)(?:\s*:\s*(.+))?$/.exec(line))) {
            currentClass = match[1];
            const entry = classOf(currentClass);
            if (match[2]) entry.supers.push(...match[2].split(',').map((s) => s.trim()));
            entry.doc ??= pending.doc.join('\n') || undefined;
            pending.doc = [];
            alias = undefined;
        } else if ((match = /^---@field\s+(.+)$/.exec(line)) && currentClass !== undefined) {
            // An index field (`[string] any`, the open fields of details) is no member, as a TS index signature is not.
            if (match[1].startsWith('[')) continue;
            const field = splitTyped(match[1]);
            classOf(currentClass).fields.push(field);
        } else if ((match = /^---@alias\s+(\S+)(?:\s+(.+))?$/.exec(line))) {
            alias = match[1];
            currentClass = undefined;
        } else if ((match = /^---\|\s+"([^"]+)"(?:\s+#\s*(.*))?$/.exec(line)) && alias === 'NativeEvent') {
            events[match[1]] = { forms: [{ name: match[1], kind: 'event', module: 'events:native', doc: match[2] || undefined }] };
        } else if ((match = /^---@param\s+(.+)$/.exec(line))) {
            const param = splitTyped(match[1]);
            pending.params.push({ name: param.name, type: param.type, optional: param.optional, rest: param.name === '...', doc: param.doc });
        } else if ((match = /^---@return\s+(.+)$/.exec(line))) {
            pending.returns.push(splitTyped(`_ ${match[1]}`).type);
        } else if ((match = /^---@overload\s+(.+)$/.exec(line))) {
            pending.overloads.push(match[1]);
        } else if ((match = /^---@\w+/.exec(line))) {
            // Other annotations say nothing the model keeps.
        } else if ((match = /^---(?!-)\s?(.*)$/.exec(line))) {
            pending.doc.push(match[1]);
        } else if ((match = /^local\s+(\w+)\s*=\s*\{\s*\}$/.exec(line))) {
            if (currentClass !== undefined) locals.set(match[1], currentClass);
            currentClass = undefined;
        } else if ((match = /^function\s+(\w+)([.:])(\w+)\s*\(/.exec(line))) {
            const owner = locals.get(match[1]);
            if (owner !== undefined) {
                classOf(owner).methods.push({
                    name: match[3], kind: 'function', method: match[2] === ':',
                    doc: pending.doc.join('\n') || undefined,
                    origin: { file: path.basename(file), owner },
                    signatures: [{ params: pending.params, returns: pending.returns.join(', ') || 'nil' }],
                    overloads: pending.overloads,
                });
            }
            pending = { doc: [], params: [], returns: [], overloads: [] };
        } else if ((match = /^return\s+(\w+)$/.exec(line))) {
            returned = match[1];
        } else if (line === '') {
            if (currentClass === undefined) pending.doc = [];
        }
    }
    if (meta !== undefined && returned !== undefined && locals.has(returned)) {
        modules.set(meta, { table: locals.get(returned) });
    }
}

/** A member id: a module function's name without `Sync`, as in the TS model (a class keeps its methods' names). */
const memberId = (name, prefix) => (prefix === '' && name.endsWith('Sync') && name.length > 4 ? name.slice(0, -4) : name);

function addForm(members, id, form) {
    (members[id] ??= { forms: [] }).forms.push(form);
}

/** Whether a class is `IPeripheral` or extends it: its `type` field is the device type, not a member. */
function isPeripheral(name, seen = new Set()) {
    if (name === 'IPeripheral') return true;
    if (seen.has(name)) return false;
    seen.add(name);
    return (classes.get(name)?.supers ?? []).some((parent) => isPeripheral(parent, seen));
}

/** Whether a class is a module's public class (`events.EventEmitter`: declared under a module's name, with `new`). */
const isPublicClass = (name) => [...modules.keys()].some((id) => name.startsWith(`${id}.`))
    && (classes.get(name)?.methods ?? []).some((method) => method.name === 'new' && !method.method);

/**
 * A class's own members and those of the classes it extends (not a device's `type`). Members of another public class
 * are marked `inherited` (documented there, not again with every subclass), as in the TS model.
 */
function classMembers(name, members, module, prefix = '', seen = new Set(), inherited = undefined) {
    const entry = classes.get(name);
    if (entry === undefined || seen.has(name)) return;
    seen.add(name);
    const mark = (form) => (inherited === undefined ? form : { ...form, inherited });
    for (const method of entry.methods) {
        addForm(members, prefix + memberId(method.name, prefix), mark({ ...method, module }));
    }
    for (const field of entry.fields) {
        if (field.name === 'type' && isPeripheral(name)) continue;
        addForm(members, prefix + field.name, mark({ name: field.name, kind: 'property', module, type: field.type, doc: field.doc || undefined }));
    }
    for (const parent of entry.supers) {
        classMembers(parent, members, module, prefix, seen, inherited ?? (isPublicClass(parent) ? parent : undefined));
    }
}

/** The classes that are not data: module tables, device classes and what they extend. */
const notData = new Set(['IPeripheral', 'PeripheralTypeMap']);
for (const module of modules.values()) notData.add(module.table);
for (const field of classes.get('PeripheralTypeMap')?.fields ?? []) notData.add(field.type);
for (const name of [...notData]) for (const parent of classes.get(name)?.supers ?? []) notData.add(parent);
// What every device type extends is a data shape of `peripheral` (what `wrap` gives), as in the TS model.
notData.delete('IPeripheral');

/** Whether a module declares the class under its name (`tty.ReadStream`): it is that module's, wherever it is used. */
const declaredByModule = (name) => [...modules.keys()].some((id) => name.startsWith(`${id}.`));

/** Classes already a member of some module: each is one, of the first module that reaches it. */
const placed = new Set();

/** The class names in a type (`Foo[]|nil`, `table<string, Bar>`, `fun(value: Baz)`). */
function typeNames(type) {
    return (type?.match(/[A-Za-z_][\w.]*/g) ?? []).filter((name) => classes.has(name));
}

/**
 * The data shapes (classes with fields only) and objects (classes with methods) the members of a module take or
 * return, transitively: members of kind `shape` (with their fields) and `object` (with `<Class>.<member>`s), as in the
 * TS model.
 */
function addTypes(members, module) {
    const queue = [];
    const scan = (forms) => {
        for (const form of forms) {
            for (const signature of form.signatures ?? []) {
                for (const param of signature.params) queue.push(...typeNames(param.type));
                queue.push(...typeNames(signature.returns));
            }
            for (const overload of form.overloads ?? []) queue.push(...typeNames(overload));
            if (form.type !== undefined) queue.push(...typeNames(form.type));
            if (form.doc !== undefined && form.kind === 'event') queue.push(...typeNames(form.doc.replace(/^[^(]*/, '')));
            for (const field of form.fields ?? []) queue.push(...typeNames(field.type));
        }
    };
    for (const member of Object.values(members)) scan(member.forms);
    while (queue.length > 0) {
        const name = queue.shift();
        if (notData.has(name) || placed.has(name) || declaredByModule(name)) continue;
        placed.add(name);
        const entry = classes.get(name);
        if (entry.methods.length === 0) {
            const form = { name, kind: 'shape', module, doc: entry.doc, fields: entry.fields.map(({ name: field, type, doc }) => ({ name: field, type, doc })) };
            addForm(members, name, form);
            scan([form]);
        } else {
            addForm(members, name, { name, kind: 'object', module, doc: entry.doc });
            const own = {};
            classMembers(name, own, module, `${name}.`);
            for (const [id, member] of Object.entries(own)) {
                for (const form of member.forms) addForm(members, id, form);
                scan(member.forms);
            }
        }
    }
}

const out = {};
for (const [id, module] of [...modules].sort(([a], [b]) => a.localeCompare(b))) {
    if (id.startsWith('internal/')) continue;
    const members = {};
    classMembers(module.table, members, id);
    // The classes a module declares under its name (`async.Task`) are members `<Class>.<member>`; one with a
    // constructor `new` is a class, as in the TS model.
    for (const [name, entry] of classes) {
        if (!name.startsWith(`${id}.`)) continue;
        const short = name.slice(id.length + 1);
        const kind = entry.methods.some((method) => method.name === 'new' && !method.method) ? 'class' : 'object';
        addForm(members, short, { name: short, kind, module: id });
        classMembers(name, members, id, `${short}.`);
    }
    addTypes(members, id);
    out[id] = { doc: classes.get(module.table)?.doc, members };
}
if (Object.keys(events).length > 0) {
    addTypes(events, 'events:native');
    out['events:native'] = { doc: undefined, members: events };
}
for (const field of classes.get('PeripheralTypeMap')?.fields ?? []) {
    const members = {};
    classMembers(field.type, members, `devices/${field.name}`);
    addTypes(members, `devices/${field.name}`);
    out[`devices/${field.name}`] = { doc: classes.get(field.type)?.doc, members };
}

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, `${JSON.stringify({ language: 'lua', modules: out }, null, 1)}\n`);
