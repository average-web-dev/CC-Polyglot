// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The program reference: a page per program and bash builtin, made from build/programs.json
// (scripts/extract-programs.mjs: the command definitions and the man pages of the ROM).

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import type { DefaultTheme } from 'vitepress';

interface Option {
    type?: string; choices?: string[]; min?: number; max?: number; short?: string; multiple?: boolean;
    default?: unknown; description?: string; placeholder?: string;
}
interface Positional {
    name: string; description?: string; required?: boolean; variadic?: boolean; type?: string; choices?: string[];
    min?: number; max?: number; placeholder?: string;
}
interface Definition {
    name?: string; description?: string; options?: Record<string, Option>; positionals?: Positional[];
    subcommands?: Record<string, Definition>; examples?: string[];
}
export interface Program { name: string; path?: string; kind: string; definition: Definition; man?: string }

const docsDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

export function loadPrograms(): Program[] {
    const file = path.join(docsDir, 'build', 'programs', 'programs.json');
    if (!fs.existsSync(file)) {
        throw new Error(`${file} is missing: run ./gradlew :docs:extractPrograms (or npm run docs:api) first.`);
    }
    return (JSON.parse(fs.readFileSync(file, 'utf8')) as { programs: Program[] }).programs;
}

/** The sidebar groups, in order, and what a program's kind says on its page. */
const KINDS: Record<string, { group: string; note?: string }> = {
    builtin: { group: 'Shell builtins', note: 'A builtin of `bash`: it runs in the shell itself.' },
    program: { group: 'Programs' },
    turtle: { group: 'Turtle programs', note: 'Only on turtles.' },
    command: { group: 'Command computer programs', note: 'Only on command computers.' },
    game: { group: 'Games' },
    service: { group: 'Services', note: 'A daemon run by a service unit (`systemctl`), not from the shell.' },
};

/** Text for Markdown: `<` and `>` outside code spans and code blocks are characters, not HTML (`chat <name>`). */
function text(markdown: string): string {
    let fence: string | undefined;
    return markdown.split('\n').map((line) => {
        const open = /^\s*(`{3,}|~{3,})/.exec(line);
        if (open !== null) {
            if (fence === undefined) fence = open[1];
            else if (line.trim().startsWith(fence)) fence = undefined;
            return line;
        }
        if (fence !== undefined) return line;
        return line.split(/(`+[^`]*`+)/).map((part, i) => (i % 2 === 1 ? part : part.replace(/</g, '&lt;').replace(/>/g, '&gt;'))).join('');
    }).join('\n');
}

const cell = (markdown: string) => text(markdown).replace(/\|/g, '\\|').replace(/\n/g, ' ');

function usage(name: string, definition: Definition): string {
    const parts = [name];
    if (Object.keys(definition.options ?? {}).length > 0) parts.push('[options]');
    for (const positional of definition.positionals ?? []) {
        const label = positional.placeholder ?? positional.name;
        const dots = positional.variadic ? '...' : '';
        parts.push(positional.required ? `<${label}>${dots}` : `[${label}${dots}]`);
    }
    if (definition.subcommands !== undefined) parts.push('<command> [args...]');
    return parts.join(' ');
}

/** What the help adds to a description: the choices, the range, the default. */
function details(entry: Option | Positional): string {
    const extra: string[] = [];
    if (entry.choices !== undefined) extra.push(`one of ${entry.choices.map((c) => `\`${c}\``).join(', ')}`);
    if (entry.min !== undefined && entry.max !== undefined) extra.push(`${entry.min} to ${entry.max}`);
    else if (entry.min !== undefined) extra.push(`at least ${entry.min}`);
    else if (entry.max !== undefined) extra.push(`at most ${entry.max}`);
    if ('default' in entry && entry.default !== undefined) extra.push(`default \`${JSON.stringify(entry.default)}\``);
    if ('multiple' in entry && entry.multiple) extra.push('may be given several times');
    const text = entry.description ?? '';
    return extra.length === 0 ? text : `${text}${text === '' ? '' : ' '}(${extra.join('; ')})`;
}

function commandMarkdown(name: string, definition: Definition, level: string): string {
    let out = `\`\`\`sh\n${usage(name, definition)}\n\`\`\`\n\n`;
    const positionals = (definition.positionals ?? []).filter((p) => p.description !== undefined || p.choices !== undefined);
    if (positionals.length > 0) {
        out += `${level} Arguments\n\n| Argument | |\n| --- | --- |\n`;
        for (const p of positionals) out += `| \`${p.placeholder ?? p.name}\` | ${cell(details(p))} |\n`;
        out += '\n';
    }
    const options = Object.entries(definition.options ?? {});
    if (options.length > 0) {
        out += `${level} Options\n\n| Option | |\n| --- | --- |\n`;
        for (const [option, o] of options) {
            const takesValue = (o.type !== undefined && o.type !== 'boolean') || o.choices !== undefined;
            const left = `${o.short !== undefined ? `\`-${o.short}\`, ` : ''}\`--${option}${takesValue ? ` <${o.placeholder ?? 'value'}>` : ''}\``;
            out += `| ${left} | ${cell(details(o))} |\n`;
        }
        out += '\n';
    }
    if ((definition.examples ?? []).length > 0) {
        out += `${level} Examples\n\n\`\`\`sh\n${definition.examples!.join('\n')}\n\`\`\`\n\n`;
    }
    return out;
}

/** A program's page: its definition (what `--help` prints) and its man page. */
export function programPage(program: Program): string {
    const { definition } = program;
    let out = `# ${program.name}\n\n`;
    const note = KINDS[program.kind]?.note;
    if (note !== undefined) out += `::: info\n${note}\n:::\n\n`;
    if (definition.description !== undefined) out += `${text(definition.description)}\n\n`;
    out += commandMarkdown(program.name, definition, '##');
    for (const [sub, subDefinition] of Object.entries(definition.subcommands ?? {})) {
        out += `## ${program.name} ${sub}\n\n${subDefinition.description !== undefined ? `${text(subDefinition.description)}\n\n` : ''}`;
        out += commandMarkdown(`${program.name} ${sub}`, subDefinition, '###');
    }
    if (program.man !== undefined) {
        // A man page's sections sit below the program's title.
        out += text(program.man).replace(/^# /gm, '## ').trim() + '\n';
    }
    if (program.path !== undefined) out += `\n*Installed as \`${program.path}\`.*\n`;
    return out;
}

export function programSidebar(programs: Program[]): DefaultTheme.SidebarItem[] {
    return Object.entries(KINDS).flatMap(([kind, { group }]) => {
        const items = programs.filter((p) => p.kind === kind).map((p) => ({ text: p.name, link: `/programs/${p.name}` }));
        return items.length === 0 ? [] : [{ text: group, collapsed: kind !== 'builtin' && kind !== 'program', items }];
    });
}
