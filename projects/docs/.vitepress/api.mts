// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The API reference: the hand-written, language-neutral pages in src/api get a block per language below each member,
// made from the language models in build/api (`<language>.json`, written by scripts/extract-ts.mjs or by an addon
// language's backend) and the hand-written examples in lang/<language>/<module>.md. The language switcher in the nav
// bar shows one of them (see theme/LanguageSwitch.vue).

import fs from 'node:fs';
import path from 'node:path';
import ts from 'typescript';
import type MarkdownIt from 'markdown-it';
import type { DefaultTheme } from 'vitepress';
import { GROUPS, INTRO_ID, memberSections, moduleOfFile, titleOf } from '../scripts/api-pages.mjs';

interface Param { name: string; type: string; optional: boolean; rest: boolean; doc: string }
interface Signature { typeParameters?: string[]; params: Param[]; returns: string }
interface Field { name: string; type: string; optional?: boolean; readonly?: boolean; method?: boolean; doc?: string }
interface Form {
    name: string;
    /** How Lua reaches a form whose name differs from its member's (`EventEmitter.new`). */
    luaName?: string;
    method?: boolean;
    kind: 'function' | 'class' | 'property' | 'event' | 'shape' | 'object';
    module?: string;
    form?: 'sync' | 'callback' | 'promise' | 'async' | 'instance';
    doc?: string;
    signatures?: Signature[];
    type?: string;
    readonly?: boolean;
    inherited?: string;
    fields?: Field[];
}
interface Member { forms: Form[] }
/** Why a language lacks a module or member, and whether it is planned for a later stage. */
interface Missing { note: string; planned: boolean; mapped?: string[] }
interface Model {
    language: string;
    label?: string;
    modules: Record<string, { members: Record<string, Member> }>;
    /** What the language does not have, with the reason: module → note, `module#member` → note. */
    missing?: { modules: Record<string, Missing>; members: Record<string, Missing> };
}

export interface Language {
    id: string;
    label: string;
    model: Model;
    /** Turns an example written for this language's model (TypeScript for JavaScript) into this language. */
    example(code: string): string;
    /** The hand-written examples and notes per module: member id → Markdown. */
    fragments: Map<string, Map<string, string>>;
    fence: string;
}

const LABELS: Record<string, string> = { js: 'JavaScript', ts: 'TypeScript', lua: 'Lua' };

/** The pseudo-module of the globals (setTimeout, fetch, URL, …). */
const GLOBALS = 'globals';

const FORM_LABELS: Record<string, string> = {
    sync: 'Blocking',
    callback: 'With a callback',
    promise: 'Returning a promise',
    async: 'In a task',
};

/** The name a program usually gives a module's value: `fs`, `dfpwm` for `audio/dfpwm`, `fsPromises`. */
function alias(module: string): string {
    const promises = module.endsWith('/promises');
    const base = (promises ? module.slice(0, -'/promises'.length) : module).split('/').pop()!;
    const name = base.replace(/_(\w)/g, (_, c: string) => c.toUpperCase());
    return promises ? `${name}Promises` : name;
}

/** How a form is reached: `fs.readFileSync`, `new Term`, `term.setCursorPos`. */
function target(id: string, form: Form, module: string): string {
    // A member of a class or object type, also in its promise flavour: on an instance.
    if (form.form === 'instance' || (form.form === 'promise' && id.includes('.'))) {
        const cls = id.slice(0, id.indexOf('.'));
        return `${cls.charAt(0).toLowerCase()}${cls.slice(1)}.${form.name}`;
    }
    const owner = form.module ?? module;
    // Globals are reached by their name alone.
    const prefix = owner === GLOBALS ? '' : `${alias(owner)}.`;
    if (form.kind === 'class') return `new ${prefix}${form.name}`;
    return `${prefix}${form.name}`;
}

function tsParam(param: Param): string {
    return `${param.rest ? '...' : ''}${param.name}${param.optional ? '?' : ''}: ${param.type}`;
}

/** The forms of a member, one code block per form, with the form's label when there are several. */
function printForms(id: string, member: Member, module: string, fence: string,
    signature: (call: string, form: Form, sig: Signature) => string,
    property: (name: string, form: Form) => string): string {
    const own = member.forms.filter((form) => form.inherited === undefined);
    const forms = own.length > 0 ? own : member.forms;
    let out = '';
    for (const form of forms) {
        // An event is listened to: `system.on('timer', (id) => …)`.
        const call = form.kind === 'event' ? `system.on('${form.name}', ` : target(id, form, module);
        const lines = form.signatures !== undefined
            ? form.signatures.map((sig) => signature(call, form, sig))
            : [property(call, form)];
        if (forms.length > 1) {
            const label = FORM_LABELS[form.form ?? ''] ?? '';
            const from = form.module !== undefined && form.module !== module ? ` (\`${form.module}\`)` : '';
            out += `**${label || form.name}**${from}${form.doc !== undefined ? `: ${form.doc}` : ''}\n\n`;
        }
        out += `\`\`\`${fence}\n${lines.join('\n')}\n\`\`\`\n\n`;
    }
    return out;
}

/** An object type with methods: its name, as an interface in TypeScript and a JSDoc type in JavaScript. */
function printObject(form: Form, fence: string): string {
    const code = fence === 'js' ? `/** @typedef {Object} ${form.name} */` : `interface ${form.name} { … }`;
    return `\`\`\`${fence}\n${code}\n\`\`\`\n\n`;
}

/** A data shape: as an interface in TypeScript, as a JSDoc type definition in JavaScript. */
function printShape(form: Form, fence: string): string {
    const fields = form.fields ?? [];
    const code = fence === 'js'
        ? `/**\n * @typedef {Object} ${form.name}\n${fields.map((f) =>
            ` * @property {${f.method ? `() => ${f.type}` : f.type}} ${f.optional ? `[${f.name.replace('()', '')}]` : f.name.replace('()', '')}`).join('\n')}\n */`
        : `interface ${form.name} {\n${fields.map((f) =>
            `    ${f.readonly ? 'readonly ' : ''}${f.name}${f.optional ? '?' : ''}: ${f.type};`).join('\n')}\n}`;
    return `\`\`\`${fence}\n${code}\n\`\`\`\n\n`;
}

function typeScript(module: string) {
    return (id: string, member: Member) => member.forms[0].kind === 'shape' ? printShape(member.forms[0], 'ts')
        : member.forms[0].kind === 'object' ? printObject(member.forms[0], 'ts') : printForms(id, member, module, 'ts',
        (call, form, sig) => form.kind === 'event'
            ? `${call}(${sig.params.map(tsParam).join(', ')}) => { … });`
            : `${call}${sig.typeParameters ? `<${sig.typeParameters.join(', ')}>` : ''}(${sig.params.map(tsParam).join(', ')}): ${sig.returns}`,
        (call, form) => `${form.readonly ? 'readonly ' : ''}${call}: ${form.type}`);
}

function javaScript(module: string) {
    return (id: string, member: Member) => member.forms[0].kind === 'shape' ? printShape(member.forms[0], 'js')
        : member.forms[0].kind === 'object' ? printObject(member.forms[0], 'js') : printForms(id, member, module, 'js',
        (call, form, sig) => {
            const tags = sig.params.map((p) =>
                ` * @param {${p.rest ? '...' : ''}${p.type}} ${p.optional ? `[${p.name}]` : p.name}`);
            if (form.kind !== 'class' && sig.returns !== 'void') tags.push(` * @returns {${sig.returns}}`);
            const comment = tags.length > 0 ? `/**\n${tags.join('\n')}\n */\n` : '';
            const names = sig.params.map((p) => `${p.rest ? '...' : ''}${p.name}`).join(', ');
            if (form.kind === 'event') return `${comment}${call}(${names}) => { … });`;
            return `${comment}${call}(${names})`;
        },
        (call, form) => `/** @type {${form.type}}${form.readonly ? ' (read-only)' : ''} */\n${call}`);
}

/** The name a Lua program usually gives a module's table: `fs`, `fsAsync` for `fs/async`, `dfpwm`. */
function luaAlias(module: string): string {
    const parts = module.split('/');
    const name = parts.at(-1) === 'async' && parts.length > 1 ? `${parts.at(-2)}Async` : parts.at(-1)!;
    return name.replace(/_(\w)/g, (_, c: string) => c.toUpperCase());
}

/** How a form is reached in Lua: `fs.readFileSync`, `events.EventEmitter.new`, `ttyHandle:getSize`. */
function luaTarget(id: string, form: Form, module: string): string {
    if (form.form === 'instance' || (form.method && id.includes('.'))) {
        const cls = id.slice(0, id.indexOf('.'));
        return `${cls.charAt(0).toLowerCase()}${cls.slice(1)}:${form.name}`;
    }
    const prefix = `${luaAlias(form.module ?? module)}.`;
    if (form.kind === 'class') return `${prefix}${form.luaName ?? `${form.name}.new`}`;
    return `${prefix}${form.name}`;
}

/** A field of a shape as a LuaLS annotation; a method of the shape as a function type. */
function luaField(field: Field): string {
    const name = field.name.replace(/\(\)$/, '');
    const type = field.method ? `fun(self): ${field.type}` : field.type;
    return `---@field ${name}${field.optional ? '?' : ''} ${type}`;
}

/** Lua: LuaLS annotations (`---@param`, `---@return`, `---@class`) above the call, as a Lua program sees it. */
function lua(module: string) {
    return (id: string, member: Member) => {
        const first = member.forms[0];
        if (first.kind === 'shape') {
            return `\`\`\`lua\n---@class ${first.name}\n${(first.fields ?? []).map(luaField).join('\n')}\n\`\`\`\n\n`;
        }
        if (first.kind === 'object') return `\`\`\`lua\n---@class ${first.name}\n\`\`\`\n\n`;
        return printForms(id, member, module, 'lua',
            (_call, form, sig) => {
                const call = form.kind === 'event' ? `system.on('${form.name}', ` : luaTarget(id, form, module);
                const tags = sig.params.map((p) => p.rest
                    ? `---@param ... ${p.type}`
                    : `---@param ${p.name}${p.optional ? '?' : ''} ${p.type}`);
                if (form.kind !== 'class' && sig.returns !== 'nil' && sig.returns !== '') {
                    tags.push(...sig.returns.split(/,\s*(?![^(<{]*[)>}])/).map((type) => `---@return ${type}`));
                }
                const comment = tags.length > 0 ? `${tags.join('\n')}\n` : '';
                const names = sig.params.map((p) => p.rest ? '...' : p.name).join(', ');
                if (form.kind === 'event') return `${comment}${call}function(${names}) … end)`;
                return `${comment}${call}(${names})`;
            },
            (_call, form) => `---@type ${form.type}\n${luaTarget(id, form, module)}`);
    };
}

/** Strips the types from a TypeScript example; blank lines and comments stay. */
function stripTypes(code: string): string {
    const blank = '//__blank__';
    const out = ts.transpileModule(code.replace(/^[ \t]*$/gm, blank), {
        compilerOptions: { target: ts.ScriptTarget.ESNext, module: ts.ModuleKind.Preserve, verbatimModuleSyntax: true },
    }).outputText;
    return out.replace(/^[ \t]*\/\/__blank__$/gm, '').replace(/\n+$/, '\n');
}

/** The sections of the hand-written language fragments: module → member id → Markdown. */
function readFragments(dir: string): Map<string, Map<string, string>> {
    const result = new Map<string, Map<string, string>>();
    if (!fs.existsSync(dir)) return result;
    const walk = (current: string): string[] => fs.readdirSync(current, { withFileTypes: true }).flatMap((entry) =>
        entry.isDirectory() ? walk(path.join(current, entry.name)) : entry.name.endsWith('.md') ? [path.join(current, entry.name)] : []);
    for (const file of walk(dir)) {
        const module = moduleOfFile(path.relative(dir, file).replace(/\\/g, '/'));
        const lines = fs.readFileSync(file, 'utf8').split('\n');
        const sections = memberSections(lines.join('\n'));
        const byId = new Map<string, string>();
        sections.forEach((section, index) => {
            const end = index + 1 < sections.length ? sections[index + 1].line - 1 : lines.length;
            byId.set(section.id, lines.slice(section.line, end).join('\n').trim());
        });
        result.set(module, byId);
    }
    return result;
}

/**
 * The languages of the reference, from the models in `build/api` and the fragments in `lang/`. JavaScript is derived
 * from the TypeScript model: the same members, printed without types, with the TypeScript examples stripped of theirs.
 */
export function loadLanguages(docsDir: string): Language[] {
    const apiDir = path.join(docsDir, 'build', 'api');
    if (!fs.existsSync(path.join(apiDir, 'ts.json'))) {
        throw new Error(`${apiDir}/ts.json is missing: run ./gradlew :docs:extractApi (or npm run docs:api) first.`);
    }
    const languages: Language[] = [];
    // TypeScript (and JavaScript from it) first: the first language is the default one.
    const files = fs.readdirSync(apiDir).filter((f) => f.endsWith('.json'))
        .sort((a, b) => Number(b === 'ts.json') - Number(a === 'ts.json') || a.localeCompare(b));
    for (const file of files) {
        const model = JSON.parse(fs.readFileSync(path.join(apiDir, file), 'utf8')) as Model;
        const fragments = readFragments(path.join(docsDir, 'lang', model.language));
        if (model.language === 'ts') {
            languages.push({
                id: 'js', label: LABELS.js, model, fragments, fence: 'js', example: stripTypes,
            });
        }
        languages.push({
            id: model.language, label: model.label ?? LABELS[model.language] ?? model.language, model, fragments,
            fence: model.language, example: (code) => code,
        });
    }
    return languages;
}

function printer(language: Language, module: string) {
    if (language.id === 'js') return javaScript(module);
    if (language.id === 'lua') return lua(module);
    // Every model is printed in TypeScript notation until a language brings a printer of its own.
    return typeScript(module);
}

/** A fragment's Markdown in a language: its TypeScript blocks turned into the language's. */
function examples(language: Language, fragment: string): string {
    return fragment.replace(/^(\s*)```(ts|typescript)\b(.*)$([\s\S]*?)^\1```$/gm,
        (_all, indent: string, _lang, info: string, code: string) =>
            `${indent}\`\`\`${language.fence}${info}\n${language.example(code.replace(/^\n/, ''))}${indent}\`\`\``) + '\n\n';
}

/** The block of one language for one member: its forms, then its examples and notes. */
function languageBlock(language: Language, module: string, id: string): string {
    const member = language.model.modules[module]?.members[id];
    const missingModule = language.model.missing?.modules[module];
    let body: string;
    if (id === INTRO_ID) {
        const fragment = language.fragments.get(module)?.get(id);
        if (fragment === undefined && missingModule === undefined) return '';
        body = missingModule !== undefined ? `::: info Not in ${language.label}\n${missingModule.note}\n:::\n\n` : '';
        if (fragment !== undefined) body += examples(language, fragment);
    } else if (member === undefined) {
        const why = language.model.missing?.members[`${module}#${id}`]
            ?? language.model.missing?.members[`${module}#${id.split('.')[0]}`];
        body = missingModule !== undefined
            ? `*${missingModule.planned ? `Not in ${language.label} yet` : `Not available in ${language.label}`}.*\n\n`
            : why?.mapped !== undefined
                ? `*In ${language.label}:* ${why.mapped.map((name: string) => `\`${name}\``).join(', ')}. ${why.note}\n\n`
            : why !== undefined ? `*Not available in ${language.label}:* ${why.note}\n\n`
            : `*Not available in ${language.label}.*\n\n`;
    } else {
        body = printer(language, module)(id, member);
        const fragment = language.fragments.get(module)?.get(id);
        if (fragment !== undefined) body += examples(language, fragment);
    }
    return `<div class="api-lang" data-lang="${language.id}">\n\n${body}</div>\n\n`;
}

/** Inserts the language blocks after each member's neutral description on the pages under src/api. */
export function apiPlugin(languages: Language[]) {
    return (md: MarkdownIt) => {
        md.core.ruler.push('cc_api_languages', (state) => {
            const frontmatter = (state.env as { frontmatter?: Record<string, unknown> }).frontmatter;
            const module = frontmatter?.module;
            if (typeof module !== 'string' || (state.env as { ccApiInner?: boolean }).ccApiInner) return;
            const tokens = state.tokens;
            const out: typeof tokens = [];
            // The introduction's examples come before the first member.
            let current: string | undefined = INTRO_ID;
            const flush = () => {
                if (current === undefined) return;
                const markdown = languages.map((language) => languageBlock(language, module, current!)).join('');
                out.push(...md.parse(markdown, { ...state.env, ccApiInner: true }));
                current = undefined;
            };
            for (const token of tokens) {
                if (token.type === 'heading_open' && token.tag === 'h2') {
                    flush();
                    current = token.attrGet('id') ?? undefined;
                }
                out.push(token);
            }
            flush();
            state.tokens = out;
        });
    };
}

/** The front matter of a page (only `key: value` lines). */
function frontmatter(text: string): Record<string, string> {
    const match = /^---\n([\s\S]*?)\n---/.exec(text);
    const result: Record<string, string> = {};
    for (const line of match?.[1].split('\n') ?? []) {
        const pair = /^(\w+):\s*(.*)$/.exec(line);
        if (pair !== null) result[pair[1]] = pair[2].startsWith('"') ? JSON.parse(pair[2]) : pair[2];
    }
    return result;
}

/** The reference sidebar: the module pages by group, each class page under its module. */
export function apiSidebar(srcDir: string): DefaultTheme.SidebarItem[] {
    const apiDir = path.join(srcDir, 'api');
    if (!fs.existsSync(apiDir)) return [];
    const pages: { link: string; module: string; cls?: string; group: string }[] = [];
    const walk = (current: string): void => {
        for (const entry of fs.readdirSync(current, { withFileTypes: true })) {
            const file = path.join(current, entry.name);
            if (entry.isDirectory()) { walk(file); continue; }
            if (!entry.name.endsWith('.md') || entry.name === 'index.md') continue;
            const matter = frontmatter(fs.readFileSync(file, 'utf8'));
            if (matter.module === undefined) continue;
            const link = `/api/${path.relative(apiDir, file).replace(/\\/g, '/').replace(/\.md$/, '')}`;
            pages.push({ link, module: matter.module, cls: matter.class, group: matter.group ?? '' });
        }
    };
    walk(apiDir);

    const groups = [...new Set([...Object.values(GROUPS), ...pages.map((p) => p.group).filter((g) => g !== '')])];
    return groups.flatMap((group) => {
        const modules = pages.filter((p) => p.cls === undefined && p.group === group)
            .sort((a, b) => a.module.localeCompare(b.module));
        if (modules.length === 0) return [];
        return [{
            text: group,
            collapsed: false,
            items: modules.map((page) => {
                const classes = pages.filter((p) => p.cls !== undefined && p.module === page.module)
                    .sort((a, b) => a.cls!.localeCompare(b.cls!))
                    .map((p) => ({ text: p.cls!, link: p.link }));
                return { text: titleOf(page.module), link: page.link, ...(classes.length > 0 ? { items: classes, collapsed: true } : {}) };
            }),
        }];
    });
}

/**
 * The code of the other pages (guides, reference) follows the language switch too: each TypeScript block is shown
 * as JavaScript (its types stripped, as the API examples) or as TypeScript. Blocks of the site's other languages
 * right after a TypeScript block (only blank lines between) are its twins: ` ```ts ` then ` ```lua ` show the Lua
 * block when Lua is chosen. A language without a twin sees the TypeScript block, marked as such. A page about
 * TypeScript itself opts out with `languageSwitch: false` in its front matter; other blocks (js, sh, json, …) are
 * shown in every language.
 */
export function codeLanguagesPlugin(languages: { id: string }[]) {
    const twins = new Set(languages.map((language) => language.id).filter((id) => id !== 'js' && id !== 'ts'));
    return (md: MarkdownIt) => {
        md.core.ruler.push('cc_code_languages', (state) => {
            const env = state.env as { frontmatter?: Record<string, unknown>; ccApiInner?: boolean; ccCodeInner?: boolean };
            if (env.ccApiInner || env.ccCodeInner || typeof env.frontmatter?.module === 'string') return;
            if (env.frontmatter?.languageSwitch === false) return;
            const tokens = state.tokens;
            const out: typeof tokens = [];
            const langOf = (token: (typeof tokens)[number]) => token.info.trim().split(/\s+/)[0];
            // A code group already shows its blocks as tabs, one per language.
            let inGroup = 0;
            for (let i = 0; i < tokens.length; i++) {
                const token = tokens[i];
                if (token.type === 'container_code-group_open') inGroup++;
                if (token.type === 'container_code-group_close') inGroup--;
                const [lang, ...rest] = token.info.trim().split(/\s+/);
                if (token.type !== 'fence' || inGroup > 0 || (lang !== 'ts' && lang !== 'typescript')) {
                    out.push(token);
                    continue;
                }
                const own: typeof tokens = [];
                while (tokens[i + 1]?.type === 'fence' && twins.has(langOf(tokens[i + 1]))
                    && !own.some((twin) => langOf(twin) === langOf(tokens[i + 1]))) {
                    own.push(tokens[++i]);
                }
                const info = rest.length > 0 ? ' ' + rest.join(' ') : '';
                const block = (id: string, fence: string, code: string, extra = info) =>
                    `<div class="code-lang" data-lang="${id}">\n\n${fence}${id}${extra}\n${code}${fence}\n\n</div>\n\n`;
                const has = own.map(langOf).join(' ');
                const markdown = `<div class="code-langs" data-has="${has}">\n\n`
                    + block('js', token.markup, stripTypes(token.content)) + block('ts', token.markup, token.content)
                    + own.map((twin) => {
                        const [id, ...words] = twin.info.trim().split(/\s+/);
                        return block(id, twin.markup, twin.content, words.length > 0 ? ' ' + words.join(' ') : '');
                    }).join('')
                    + '</div>\n\n';
                out.push(...md.parse(markdown, { ...state.env, ccCodeInner: true }));
            }
            state.tokens = out;
        });
    };
}
