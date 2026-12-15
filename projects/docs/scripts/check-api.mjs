// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The drift check of the API reference: the hand-written pages (src/api) and the language fragments (lang/<language>)
// must describe exactly the modules and members the languages have.
//
// Usage: node check-api.mjs <language model directory (build/api)> <api page directory> <fragment directory (lang)>
//     [<programs.json from extract-programs.mjs>]
//
// Errors: a public module without a page, a title whose id is a member section's, a member of any language without a
// section, a section or fragment for a member no language has, a man page without a program or builtin, a shape's
// section that misses one of its fields or lists a field the shape does not have. A section still marked `<!-- seed -->` is counted as a warning.

import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';
import { INTRO_ID, REFERENCE_SHAPES, TITLE_ID, listedFields, memberSections, moduleFile, moduleOfFile, pageTitle } from './api-pages.mjs';

const [modelDir, apiDir, langDir, programsFile] = process.argv.slice(2).map((p) => path.resolve(p));

/** Every Markdown file below `dir`, relative to it. */
function markdown(dir) {
    if (!fs.existsSync(dir)) return [];
    return fs.readdirSync(dir, { recursive: true, withFileTypes: true })
        .filter((entry) => entry.isFile() && entry.name.endsWith('.md'))
        .map((entry) => path.relative(dir, path.join(entry.parentPath, entry.name)).replace(/\\/g, '/'));
}

function frontmatter(text) {
    const match = /^---\n([\s\S]*?)\n---/.exec(text);
    return Object.fromEntries((match?.[1].split('\n') ?? [])
        .map((line) => /^(\w+):\s*(.*)$/.exec(line)).filter((pair) => pair !== null)
        .map((pair) => [pair[1], pair[2].startsWith('"') ? JSON.parse(pair[2]) : pair[2]]));
}

// module → member id → the languages that have it (members only inherited from another class are not their own).
const members = new Map();
// `module.id` of a data shape → its fields (of every language).
const shapeFields = new Map();
for (const file of fs.readdirSync(modelDir).filter((f) => f.endsWith('.json'))) {
    const model = JSON.parse(fs.readFileSync(path.join(modelDir, file), 'utf8'));
    for (const [module, { members: own }] of Object.entries(model.modules)) {
        if (!members.has(module)) members.set(module, new Map());
        for (const [id, member] of Object.entries(own)) {
            if (member.forms.every((form) => form.inherited !== undefined)) continue;
            const shape = member.forms.find((form) => form.kind === 'shape');
            if (shape !== undefined) {
                if (REFERENCE_SHAPES[id] !== undefined) continue;
                const fields = shapeFields.get(`${module}.${id}`) ?? new Set();
                for (const field of shape.fields) fields.add(field.name);
                shapeFields.set(`${module}.${id}`, fields);
            }
            const languages = members.get(module).get(id) ?? [];
            members.get(module).set(id, [...languages, model.language]);
        }
    }
}

const errors = [];
const described = new Map(); // module → Set of member ids with a section
let seeded = 0;
const where = (file, line) => `${path.relative(process.cwd(), file)}:${line}`;

for (const page of markdown(apiDir)) {
    if (page === 'index.md') continue;
    const file = path.join(apiDir, page);
    const text = fs.readFileSync(file, 'utf8');
    const { module } = frontmatter(text);
    if (module === undefined) {
        errors.push(`${where(file, 1)}: the page names no module (front matter \`module\`).`);
        continue;
    }
    if (!members.has(module)) {
        errors.push(`${where(file, 1)}: no language has a module \`${module}\`.`);
        continue;
    }
    if (!described.has(module)) described.set(module, new Set());
    const title = pageTitle(text);
    if (title !== undefined && memberSections(text).some((section) => section.id === title.id)) {
        errors.push(`${where(file, title.line)}: the title's id \`${title.id}\` is also a member section's (VitePress `
            + `refuses it): give the title \`{#${TITLE_ID}}\`.`);
    }
    for (const section of memberSections(text)) {
        if (section.seeded) seeded++;
        if (described.get(module).has(section.id)) {
            errors.push(`${where(file, section.line)}: \`${module}.${section.id}\` is described twice.`);
        } else if (!members.get(module).has(section.id)) {
            errors.push(`${where(file, section.line)}: no language has a member \`${section.id}\` in \`${module}\`.`);
        }
        described.get(module).add(section.id);
        const fields = shapeFields.get(`${module}.${section.id}`);
        if (fields === undefined) continue;
        const listed = listedFields(text, section);
        for (const field of listed) {
            if (!fields.has(field.name)) {
                errors.push(`${where(file, field.line)}: the shape \`${module}.${section.id}\` has no field \`${field.name}\`.`);
            }
        }
        for (const field of fields) {
            if (!listed.some((entry) => entry.name === field)) {
                errors.push(`${where(file, section.line)}: the field \`${field}\` of \`${module}.${section.id}\` is not in its field list.`);
            }
        }
    }
}

for (const [module, own] of members) {
    if (!described.has(module)) {
        errors.push(`${path.relative(process.cwd(), apiDir)}/${moduleFile(module)}: the module \`${module}\` has no page.`);
        continue;
    }
    for (const [id, languages] of own) {
        if (!described.get(module).has(id)) {
            errors.push(`\`${module}.${id}\` (${languages.join(', ')}) has no section on the pages of \`${module}\`.`);
        }
    }
}

for (const fragment of markdown(langDir)) {
    const [language, ...rest] = fragment.split('/');
    const module = moduleOfFile(rest.join('/'));
    const file = path.join(langDir, fragment);
    if (!members.has(module)) errors.push(`${where(file, 1)}: no language has a module \`${module}\`.`);
    for (const section of memberSections(fs.readFileSync(file, 'utf8'))) {
        if (section.id === INTRO_ID) continue;
        if (!members.get(module)?.get(section.id)?.includes(language)) {
            errors.push(`${where(file, section.line)}: ${language} has no member \`${section.id}\` in \`${module}\`.`);
        }
    }
}

if (programsFile !== undefined) {
    for (const orphan of JSON.parse(fs.readFileSync(programsFile, 'utf8')).orphans) {
        errors.push(`The man page ${orphan}.md belongs to no program or bash builtin.`);
    }
}

const total = [...described.values()].reduce((n, ids) => n + ids.size, 0);
if (seeded > 0) {
    console.log(`warning: ${seeded} of ${total} member sections are still seeded (marked <!-- seed -->) and need rewriting.`);
}
if (errors.length > 0) {
    console.error('The API pages do not match the languages\' modules:\n');
    for (const error of errors) console.error(error);
    process.exit(1);
}
console.log(`${members.size} modules, ${total} members described.`);
