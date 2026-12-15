// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Writes a first version of the hand-written, language-neutral API pages: a file for every module that has none and a
// section for every member that has none, filled from the documentation that already exists (the module's man page,
// the members' Javadoc / JSDoc). Every seeded part is marked `<!-- seed -->`: it still has to be rewritten so that it
// says what happens without the syntax of one language. Existing text is never changed.
//
// Code blocks are language-specific: they go to the TypeScript fragments (lang/ts/<module>.md), those of the module's
// introduction to the section `{#_intro}`. With `--refresh`, a file nobody has edited yet (every part still seeded) is
// written anew, e.g. after the documentation it was seeded from changed.
//
// Usage: node seed-api.mjs [--refresh] <ts.json from extract-ts.mjs> <man page directory (rom/man/lib)>
//     <api page directory> <fragment directory (lang/ts)>

import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';
import { INTRO_ID, REFERENCE_SHAPES, SEED_MARKER, TITLE_ID, groupOf, headingSlug, memberSections, moduleFile, onlySeeded, pageOf, splitCode, titleOf } from './api-pages.mjs';

const args = process.argv.slice(2);
const refresh = args[0] === '--refresh';
const [modelFile, manDir, apiDir, fragmentDir] = args.slice(refresh ? 1 : 0).map((p) => path.resolve(p));
const model = JSON.parse(fs.readFileSync(modelFile, 'utf8'));

const header = '<!--\nSPDX-FileCopyrightText: 2026 average-web-dev\n\nSPDX-License-Identifier: MPL-2.0\n-->\n';

/** The man page's text without its title and its "See also" section. */
function manIntro(module) {
    const file = path.join(manDir, `${module}.md`);
    if (!fs.existsSync(file)) return undefined;
    let text = fs.readFileSync(file, 'utf8').replace(/^# .*\n+/, '');
    const seeAlso = text.search(/^## See also/m);
    if (seeAlso >= 0) text = text.slice(0, seeAlso);
    return text.replace(/^## /gm, '### ').trim();
}

/** The best existing description of a member: the native function's Javadoc first, then the first form with text. */
function seedText(member) {
    const forms = member.forms.filter((form) => form.doc !== undefined);
    const native = forms.find((form) => form.origin?.file.startsWith('api/'));
    return (native ?? forms[0])?.doc;
}

/** A field's type in words where that is plain (`number`, `string[]`), else the type itself in code font. */
function typeWords(type) {
    const words = { number: 'number', string: 'string', boolean: 'boolean', 'Uint8Array': 'bytes' };
    const list = /^(\w+)\[\]$/.exec(type);
    if (words[type] !== undefined) return words[type];
    if (list !== null && words[list[1]] !== undefined) return `list of ${words[list[1]]}s`;
    return `\`${type}\``;
}

/** The seeded text of a data shape's section: its description and the list of its fields. */
function shapeText(form) {
    const fields = form.fields.map((field) =>
        `- \`${field.name}\` (${typeWords(field.type)}${field.optional ? ', optional' : ''})${field.doc !== undefined ? `: ${field.doc.replace(/\n/g, ' ')}` : ''}`);
    return `${form.doc ?? ''}\n\n${fields.join('\n')}`.trim();
}

const fragments = new Map(); // file → text, written at the end
/** Adds code blocks to a member's section of the module's TypeScript fragment (new sections only). */
function addFragment(module, id, name, code) {
    const file = path.join(fragmentDir, `${module}.md`);
    let text = fragments.get(file);
    if (text === undefined) {
        const existing = fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : undefined;
        text = existing !== undefined && !(refresh && onlySeeded(existing)) ? existing : `${header}\n# ${module}\n`;
    }
    if (memberSections(text).some((section) => section.id === id)) return;
    fragments.set(file, `${text.replace(/\n*$/, '\n')}\n## ${name} {#${id}}\n\n${SEED_MARKER}\n${code.join('\n\n')}\n`);
}

const yaml = (value) => (/^[\w ./-]*$/.test(value) ? value : JSON.stringify(value));

let files = 0;
let sections = 0;
for (const [module, { doc, members }] of Object.entries(model.modules)) {
    const pages = new Map();
    for (const [id, member] of Object.entries(members)) {
        if (member.forms.every((form) => form.inherited !== undefined)) continue;
        if (member.forms[0].kind === 'shape' && REFERENCE_SHAPES[id] !== undefined) continue;
        const page = pageOf(module, id, members);
        if (!pages.has(page.file)) pages.set(page.file, { ...page, ids: [] });
        pages.get(page.file).ids.push(id);
    }
    if (pages.size === 0) pages.set(moduleFile(module), { file: moduleFile(module), ids: [] });

    for (const page of pages.values()) {
        const file = path.join(apiDir, page.file);
        let text;
        if (fs.existsSync(file) && !(refresh && onlySeeded(fs.readFileSync(file, 'utf8')))) {
            text = fs.readFileSync(file, 'utf8');
        } else {
            const title = page.class ?? titleOf(module);
            const { prose: intro, code } = splitCode(page.class !== undefined
                ? members[page.class].forms[0].instanceDoc ?? ''
                : manIntro(module) ?? doc ?? '');
            if (code.length > 0) addFragment(module, INTRO_ID, 'Introduction', code);
            // A member named as its module would get the title's id too, which VitePress refuses.
            const titleId = page.ids.includes(headingSlug(title)) ? ` {#${TITLE_ID}}` : '';
            text = `---\nmodule: ${yaml(module)}\n` +
                (page.class !== undefined ? `class: ${yaml(page.class)}\n` : `group: ${yaml(groupOf(module))}\n`) +
                `---\n\n${header}\n# ${title}${titleId}\n\n${SEED_MARKER}\n${intro}\n`;
            files++;
        }
        const present = new Set(memberSections(text).map((section) => section.id));
        let added = '';
        for (const id of page.ids) {
            if (present.has(id)) continue;
            const name = page.class !== undefined && id.startsWith(`${page.class}.`) ? id.slice(page.class.length + 1) : id;
            const shape = members[id].forms.find((form) => form.kind === 'shape');
            const { prose, code } = splitCode(shape !== undefined ? shapeText(shape) : seedText(members[id]) ?? '');
            if (code.length > 0) addFragment(module, id, name, code);
            added += `\n## ${name} {#${id}}\n\n${SEED_MARKER}\n${prose}\n`;
            sections++;
        }
        if (added !== '' || !fs.existsSync(file) || refresh) {
            fs.mkdirSync(path.dirname(file), { recursive: true });
            fs.writeFileSync(file, text.replace(/\n*$/, '\n') + added);
        }
    }
}
for (const [file, text] of fragments) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, text);
}
console.log(`Seeded ${files} files and ${sections} member sections; rewrite the parts marked ${SEED_MARKER}.`);
