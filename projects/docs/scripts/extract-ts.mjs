// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The TypeScript language backend of the reference: reads the @cc-polyglot/types package with the compiler API and
// writes what a program sees of each public module, grouped by neutral member id.
//
// Usage: node extract-ts.mjs <types package directory> <output json>
//
// A module's forms of one operation share a member id: `readFileSync`, the callback `readFile` and
// `fs/promises.readFile` are all `readFile`. The id is a member's `@docId` tag, else its name without `Sync`.
// Members of a class are `<Class>.<member>`.

import ts from 'typescript';
import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [packageDir, outFile] = process.argv.slice(2).map((p) => path.resolve(p));

const config = JSON.parse(fs.readFileSync(path.join(packageDir, 'tsconfig.json'), 'utf8'));
const { options } = ts.convertCompilerOptionsFromJson(
    { ...config.compilerOptions, types: [], noEmit: true, skipLibCheck: true }, packageDir);
const program = ts.createProgram([path.join(packageDir, 'index.d.ts')], options);
const checker = program.getTypeChecker();

/** Whether a module name is a public module of its own (not internal, not a `node:` alias, not a promise flavour). */
function isPublic(name) {
    return !name.startsWith('internal/') && !name.startsWith('node:') && !name.endsWith('/promises');
}

/**
 * The values a module hands out: the properties of its `export =` value, or its value exports (`export const`,
 * `export function`, `export class`, also through `export *`). Type-only exports are not members.
 */
function moduleProps(symbol) {
    const exported = symbol.exports?.get('export=');
    if (exported !== undefined) {
        const target = exported.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(exported) : exported;
        return checker.getTypeOfSymbol(target).getProperties();
    }
    return checker.getExportsOfModule(symbol)
        .map((s) => (s.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(s) : s))
        .filter((s) => s.flags & ts.SymbolFlags.Value);
}

/** The documentation of a module: of its `export =` value's type (`interface FsModule`), else of the module. */
function moduleDoc(symbol) {
    const exported = symbol.exports?.get('export=');
    if (exported !== undefined) {
        const target = exported.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(exported) : exported;
        const own = docOf(target).text;
        if (own) return own;
        const typeSymbol = checker.getTypeOfSymbol(target).getSymbol();
        if (typeSymbol !== undefined) return docOf(typeSymbol).text;
    }
    return docOf(symbol).text;
}

/**
 * The symbol whose declaration documents `symbol`: itself, or for a property made by a mapped type
 * (`readFileSync` of `{ [K in Op as `${K}Sync`]: FSAPI[K] }`) the declaration of its call signature.
 */
function documented(symbol) {
    if ((symbol.getDeclarations()?.length ?? 0) > 0) return symbol;
    const decl = checker.getTypeOfSymbol(symbol).getCallSignatures()[0]?.getDeclaration();
    const named = decl !== undefined && 'name' in decl && decl.name !== undefined ? checker.getSymbolAtLocation(decl.name) : undefined;
    return named ?? symbol;
}

function docOf(symbol) {
    const text = ts.displayPartsToString(symbol.getDocumentationComment(checker)).trim();
    const tags = {};
    for (const tag of symbol.getJsDocTags(checker)) {
        (tags[tag.name] ??= []).push(ts.displayPartsToString(tag.text ?? []).trim());
    }
    return { text, tags };
}

const typeText = (type, node) =>
    checker.typeToString(type, node, ts.TypeFormatFlags.NoTruncation | ts.TypeFormatFlags.UseAliasDefinedOutsideCurrentScope);

/** A call or construct signature as structured parameters, so each language can print it its own way. */
function signature(sig, node) {
    const params = sig.getParameters().map((param) => {
        const decl = param.valueDeclaration;
        const rest = decl !== undefined && ts.isParameter(decl) && decl.dotDotDotToken !== undefined;
        const optional = decl !== undefined && ts.isParameter(decl) && (decl.questionToken !== undefined || decl.initializer !== undefined);
        return {
            name: param.getName(),
            type: decl?.type !== undefined ? decl.type.getText() : typeText(checker.getTypeOfSymbol(param), node),
            optional, rest,
            doc: ts.displayPartsToString(param.getDocumentationComment(checker)).trim(),
        };
    });
    const typeParameters = sig.getTypeParameters()?.map((p) => p.symbol.getDeclarations()?.[0]?.getText() ?? p.symbol.getName());
    const decl = sig.getDeclaration();
    const returns = decl?.type !== undefined ? decl.type.getText() : typeText(sig.getReturnType(), node);
    return { typeParameters: typeParameters?.length ? typeParameters : undefined, params, returns };
}

/** Where a member is declared (file name in the package and the interface), for the drift check and debugging. */
function origin(symbol) {
    const decl = symbol.getDeclarations()?.[0];
    if (decl === undefined) return undefined;
    const file = path.relative(packageDir, decl.getSourceFile().fileName);
    const parent = decl.parent;
    const owner = parent !== undefined && (ts.isInterfaceDeclaration(parent) || ts.isClassDeclaration(parent))
        ? parent.name?.getText() : undefined;
    return { file, owner };
}

/** The member id of a module-level export. */
function memberId(name, doc, form) {
    const explicit = doc.tags.docId?.[0];
    if (explicit !== undefined) return explicit;
    if (form === 'sync' && name.endsWith('Sync') && name.length > 4) return name.slice(0, -4);
    return name;
}

/** One property of a module or class, as a form. */
function describe(symbol, node, extra) {
    const type = checker.getTypeOfSymbol(symbol);
    const source = documented(symbol);
    const doc = docOf(source);
    const calls = type.getCallSignatures();
    const constructs = type.getConstructSignatures();
    const decl = source.getDeclarations()?.[0];
    const readonly = decl !== undefined && ts.getCombinedModifierFlags(decl) & ts.ModifierFlags.Readonly
        || (symbol.flags & ts.SymbolFlags.GetAccessor && !(symbol.flags & ts.SymbolFlags.SetAccessor));
    let kind;
    if (constructs.length > 0) kind = 'class';
    else if (calls.length > 0 && type.getProperties().length === 0) kind = 'function';
    else if (calls.length > 0) kind = 'function';
    else kind = 'property';
    const form = {
        name: symbol.getName(), kind, ...extra,
        doc: doc.text || undefined,
        tags: Object.keys(doc.tags).length > 0 ? doc.tags : undefined,
        origin: origin(source),
    };
    if (kind === 'function') form.signatures = calls.map((sig) => signature(sig, node));
    else if (kind === 'class') {
        form.signatures = constructs.map((sig) => signature(sig, node));
        // A class is described by its constructor's comment, its instances by the instance type's.
        form.doc ??= ts.displayPartsToString(constructs[0].getDocumentationComment(checker)).trim() || undefined;
        const instance = constructs[0].getReturnType().getSymbol();
        if (instance !== undefined) form.instanceDoc = docOf(instance).text || undefined;
    }
    else {
        form.type = decl !== undefined && 'type' in decl && decl.type !== undefined ? decl.type.getText() : typeText(type, node);
        if (readonly) form.readonly = true;
    }
    return { form, doc, type, constructs };
}

const modules = {};
const ambient = checker.getAmbientModules();
const byName = new Map(ambient.map((m) => [m.getName().replace(/^"|"$/g, ''), m]));
const node = program.getSourceFile(path.join(packageDir, 'index.d.ts'));

function addForm(target, id, form) {
    ((target[id] ??= { forms: [] }).forms).push(form);
}

/** The members of a class's instances: `<Class>.<member>`. */
const classTypes = new Set(['Error', 'EventTarget']);
// The type symbols of the modules' classes and values, so that a global that is one of them points there.
const known = new Map();

function classMembers(classId, constructs, members) {
    const instance = constructs[0].getReturnType();
    const own = new Set((instance.getSymbol()?.getDeclarations() ?? [])
        .map((d) => ('name' in d && d.name !== undefined ? d.name.getText() : undefined)));
    for (const name of own) if (name !== undefined) classTypes.add(name);
    for (const prop of instance.getProperties()) {
        if (prop.getName().startsWith('#') || prop.getName().startsWith('__')) continue;
        const { form } = describe(prop, node, { form: 'instance' });
        const owner = form.origin?.owner;
        if (owner !== undefined && !own.has(owner)) form.inherited = owner;
        addForm(members, `${classId}.${prop.getName()}`, form);
    }
}

for (const [name, symbol] of [...byName].sort(([a], [b]) => a.localeCompare(b))) {
    if (!isPublic(name)) continue;
    const members = {};
    const flavours = [[moduleProps(symbol), undefined]];
    const promises = byName.get(`${name}/promises`);
    if (promises !== undefined) flavours.push([moduleProps(promises), 'promise']);
    for (const [props, flavour] of flavours) {
        for (const prop of props) {
            const propName = prop.getName();
            const propDoc = docOf(documented(prop));
            let formKind = flavour;
            if (formKind === undefined) formKind = propName.endsWith('Sync') ? 'sync' : undefined;
            const id = flavour === 'promise' ? memberId(propName, propDoc, 'sync') : memberId(propName, propDoc, formKind);
            const { form, constructs } = describe(prop, node, {
                module: flavour === 'promise' ? `${name}/promises` : name,
                form: formKind,
            });
            addForm(members, id, form);
            if (form.kind === 'class' && flavour === undefined) {
                classMembers(id, constructs, members);
                const instance = constructs[0].getReturnType().getSymbol();
                if (instance !== undefined && !known.has(instance)) known.set(instance, `${name}.${id}`);
            }
        }
    }
    // A callback form and a sync form of the same id: the plain name is the callback form.
    for (const member of Object.values(members)) {
        if (member.forms.some((f) => f.form === 'sync')) {
            for (const f of member.forms) if (f.form === undefined && f.kind === 'function') f.form = 'callback';
        }
    }
    modules[name] = { doc: moduleDoc(symbol) || undefined, members };
    const exported = symbol.exports?.get('export=');
    if (exported !== undefined) {
        const target = exported.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(exported) : exported;
        const type = checker.getTypeOfSymbol(target).getSymbol();
        if (type !== undefined && !known.has(type)) known.set(type, name);
    }
}

// The globals a program has without loading a module (`setTimeout`, `fetch`, `URL`, …): the global values the
// hand-written type files declare, as the members of the module `globals`.
{
    const members = {};
    for (const file of program.getSourceFiles()) {
        if (!path.relative(packageDir, file.fileName).startsWith(`rom${path.sep}`)) continue;
        for (const statement of file.statements) {
            const names = ts.isVariableStatement(statement)
                ? statement.declarationList.declarations.map((d) => d.name)
                : ts.isFunctionDeclaration(statement) && statement.name !== undefined ? [statement.name] : [];
            for (const name of names) {
                const symbol = checker.getSymbolAtLocation(name);
                if (symbol === undefined || members[symbol.getName()] !== undefined) continue;
                const { form, type, constructs } = describe(symbol, node, { module: 'globals' });
                // The same class or value as a module's: described there (`Audio` is `audio.Audio`).
                const same = known.get((form.kind === 'class' ? constructs[0].getReturnType() : type).getSymbol());
                if (same !== undefined) form.sameAs = same;
                addForm(members, symbol.getName(), form);
                if (form.kind === 'class' && same === undefined) classMembers(symbol.getName(), constructs, members);
            }
        }
    }
    modules.globals = { doc: undefined, members };
}

/** A global interface of the package by name (`EventMap`, `PeripheralTypeMap`). */
function globalInterface(name) {
    for (const file of program.getSourceFiles()) {
        if (path.relative(packageDir, file.fileName).startsWith('..')) continue;
        for (const statement of file.statements) {
            if (ts.isInterfaceDeclaration(statement) && statement.name.text === name) {
                return checker.getDeclaredTypeOfSymbol(checker.getSymbolAtLocation(statement.name));
            }
        }
    }
    return undefined;
}

// The native events (`system.on('timer', …)`), from EventMap: the module `events:native`, one member per event with
// the event's arguments as its parameters.
{
    const members = {};
    for (const prop of globalInterface('EventMap')?.getProperties() ?? []) {
        const decl = prop.getDeclarations()?.[0];
        const tuple = decl !== undefined && ts.isPropertySignature(decl) && decl.type !== undefined && ts.isTupleTypeNode(decl.type)
            ? decl.type : undefined;
        const params = (tuple?.elements ?? []).map((element, index) => ts.isNamedTupleMember(element)
            ? { name: element.name.text, type: element.type.getText(), optional: element.questionToken !== undefined,
                rest: element.dotDotDotToken !== undefined, doc: '' }
            : { name: `arg${index}`, type: element.getText(), optional: false, rest: false, doc: '' });
        const doc = docOf(prop);
        addForm(members, prop.getName(), {
            name: prop.getName(), kind: 'event', module: 'events:native',
            doc: doc.text || undefined, origin: origin(prop),
            signatures: [{ params, returns: 'void' }],
        });
    }
    modules['events:native'] = { doc: undefined, members };
}

// The device types (`peripheral.find('monitor')`), from PeripheralTypeMap: a module `devices/<type>` per type, its
// methods as the members (without IPeripheral's `type`, which every device has).
for (const prop of globalInterface('PeripheralTypeMap')?.getProperties() ?? []) {
    const members = {};
    const type = checker.getTypeOfSymbol(prop);
    for (const method of type.getProperties()) {
        if (method.getName() === 'type') continue;
        const { form } = describe(method, node, { module: `devices/${prop.getName()}` });
        addForm(members, method.getName(), form);
    }
    modules[`devices/${prop.getName()}`] = { doc: docOf(prop).text || undefined, members };
}

// Members of another public class (EventEmitter's on / off / …) or a built-in one are documented there, not again with
// every subclass; members of a private base type (readline's InterfaceBase) are the class's own.
for (const module of Object.values(modules)) {
    for (const member of Object.values(module.members)) {
        for (const form of member.forms) if (form.inherited !== undefined && !classTypes.has(form.inherited)) delete form.inherited;
    }
}

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, JSON.stringify({ language: 'ts', modules }, null, 2) + '\n');
console.log(`${Object.keys(modules).length} modules, ${Object.values(modules).reduce((n, m) => n + Object.keys(m.members).length, 0)} members.`);
