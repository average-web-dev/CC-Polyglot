// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The example check of the API reference: every member of a language (a function, class, property or event; not
// the data shapes and object types, whose members are checked instead) has an example in that language's fragment,
// a code block of the language in the member's section of lang/<language>/<module>.md. JavaScript's examples are
// TypeScript's without the types, so it is not checked on its own.
//
// Usage: node check-examples.mjs <language model directory (build/api)> <fragment directory (lang)>
//     <example-exceptions.json> [--prune]
//
// The exceptions file has two lists:
// - `missing` (`{ "<language>": { "<module>": ["<member>", …] } }`): the members without an example yet. It may only
//   shrink: a listed member that has an example now, or that the language no longer has, fails the check (`--prune`
//   removes those entries). A new member needs its example, not an entry.
// - `excused` (`{ "<language>": { "<module>#<member>": "<reason>" } }`): members that need no example of their own,
//   with the reason (shown with another member, nothing a program calls). A stale entry fails too.
//
// A module the language lacks (the model's `missing.modules`) needs no examples: its page says it is not there yet,
// even where the language has some of its types.

import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';
import { REFERENCE_SHAPES, memberSections, moduleFile } from './api-pages.mjs';

const args = process.argv.slice(2);
const prune = args.includes('--prune');
const [modelDir, langDir, exceptionsFile] = args.filter((arg) => arg !== '--prune').map((p) => path.resolve(p));

/** The fence languages of each model's examples. */
const FENCES = { ts: ['ts', 'typescript'], lua: ['lua'] };
const NEEDS_EXAMPLE = new Set(['function', 'class', 'property', 'event']);

const exceptions = JSON.parse(fs.readFileSync(exceptionsFile, 'utf8'));
const usedExcuses = new Set();

/** The member ids of a fragment file whose section has a code block in one of `fences`. */
function withExamples(file, fences) {
    if (!fs.existsSync(file)) return new Set();
    const lines = fs.readFileSync(file, 'utf8').split('\n');
    const sections = memberSections(lines.join('\n'));
    const found = new Set();
    sections.forEach((section, index) => {
        const end = index + 1 < sections.length ? sections[index + 1].line - 1 : lines.length;
        const body = lines.slice(section.line, end);
        if (body.some((line) => fences.includes(/^\s*(?:`{3,}|~{3,})\s*(\w+)/.exec(line)?.[1]))) found.add(section.id);
    });
    return found;
}

const errors = [];
const kept = {};
let total = 0;
let missing = 0;
for (const file of fs.readdirSync(modelDir).filter((f) => f.endsWith('.json')).sort()) {
    const model = JSON.parse(fs.readFileSync(path.join(modelDir, file), 'utf8'));
    const fences = FENCES[model.language];
    if (fences === undefined) continue;
    const listed = exceptions.missing?.[model.language] ?? {};
    const excuses = exceptions.excused?.[model.language] ?? {};
    kept[model.language] = {};
    const seen = new Set();
    for (const [module, { members }] of Object.entries(model.modules)) {
        if (model.missing?.modules?.[module] !== undefined) continue;
        const examples = withExamples(path.join(langDir, model.language, moduleFile(module)), fences);
        const listedMissing = new Set(listed[module] ?? []);
        const still = [];
        for (const [id, member] of Object.entries(members)) {
            if (member.forms.every((form) => form.inherited !== undefined)) continue;
            if (!NEEDS_EXAMPLE.has(member.forms[0].kind) || REFERENCE_SHAPES[id] !== undefined) continue;
            total++;
            seen.add(`${module}#${id}`);
            if (excuses[`${module}#${id}`] !== undefined) {
                usedExcuses.add(`${model.language}:${module}#${id}`);
                if (examples.has(id)) errors.push(`${model.language}: \`${module}.${id}\` has an example: remove its excuse.`);
                continue;
            }
            if (examples.has(id)) {
                if (listedMissing.has(id)) errors.push(`${model.language}: \`${module}.${id}\` has an example now: remove it from \`missing\`.`);
                continue;
            }
            if (listedMissing.has(id)) {
                still.push(id);
                missing++;
            } else {
                errors.push(`${model.language}: \`${module}.${id}\` has no example in lang/${model.language}/${moduleFile(module)}.`);
            }
        }
        if (still.length > 0) kept[model.language][module] = still;
    }
    for (const [module, ids] of Object.entries(listed)) {
        for (const id of ids) {
            if (!seen.has(`${module}#${id}`)) errors.push(`${model.language}: the exception for \`${module}.${id}\` is stale: ${model.language} has no such member.`);
        }
    }
}

for (const [language, excuses] of Object.entries(exceptions.excused ?? {})) {
    for (const key of Object.keys(excuses)) {
        if (!usedExcuses.has(`${language}:${key}`)) errors.push(`${language}: the excuse for \`${key}\` is stale: remove it.`);
    }
}

if (prune) {
    fs.writeFileSync(exceptionsFile, `${JSON.stringify({ ...exceptions, missing: kept }, null, 2)}\n`);
    console.log(`Pruned ${exceptionsFile}.`);
    process.exit(0);
}
if (errors.length > 0) {
    console.error('The API reference lacks examples (write one; the exceptions may only shrink):\n');
    for (const error of errors) console.error(error);
    process.exit(1);
}
console.log(`${total - missing - usedExcuses.size} of ${total} members have an example, ${usedExcuses.size} are excused, ${missing} still missing.`);
