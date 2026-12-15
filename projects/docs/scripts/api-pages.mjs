// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The layout of the hand-written API pages (src/api), shared by the seed, the drift check and the site's generator.
//
// A page is a module (`api/<module>.md`, front matter `module`, `group`) or a large class of one
// (`api/<module>/<Class>.md`, front matter `module`, `class`). Every member is a `##` heading whose anchor is its
// neutral id: `## readFile {#readFile}`, `## setCursorPos {#Term.setCursorPos}`. The text below it, up to the next
// `#` or `##` heading, is the member's language-neutral description. A data shape's section (`## FsStats {#FsStats}`)
// lists its fields, one list item per field that starts with the field's name in code font:
// "- `size` (number): the size of the file in bytes."

/** Marks text that the seed copied from the language-specific documentation and that still has to be rewritten. */
export const SEED_MARKER = '<!-- seed -->';

/** The fragment section of a language that belongs to the page's introduction, not to a member. */
export const INTRO_ID = '_intro';

/** The id a page's title is given when VitePress would give it a member section's id (a member named as its module). */
export const TITLE_ID = '_title';

/**
 * The data shapes described on a page of the general reference instead of a module page: shape → page under
 * /reference. They have no section of their own.
 */
export const REFERENCE_SHAPES = {
    ItemBasicDetail: 'item-details', ItemDetail: 'item-details',
    BlockDetail: 'block-details', BlockInfo: 'block-details',
    EntityDetail: 'entity-details',
};

/** A class with at least this many members of its own gets a page of its own. */
export const CLASS_PAGE_MEMBERS = 12;

/** The sidebar group of each module, in the order of the sidebar. */
export const GROUPS = {
    globals: 'Globals',
    'events:native': 'Programs and processes',
    process: 'Programs and processes', child_process: 'Programs and processes', console: 'Programs and processes',
    timers: 'Programs and processes', async: 'Programs and processes', events: 'Programs and processes',
    util: 'Programs and processes', env: 'Programs and processes', service: 'Programs and processes',
    system: 'Programs and processes', os: 'Programs and processes',
    fs: 'Files and settings', path: 'Files and settings', storage: 'Files and settings', config: 'Files and settings',
    tty: 'Terminal and graphics', term: 'Terminal and graphics', readline: 'Terminal and graphics',
    screen: 'Terminal and graphics', canvas: 'Terminal and graphics', image: 'Terminal and graphics',
    color: 'Terminal and graphics', geometry: 'Terminal and graphics',
    peripheral: 'Devices', redstone: 'Devices', rs: 'Devices', turtle: 'Devices', pocket: 'Devices',
    commands: 'Devices', snbt: 'Devices', audio: 'Devices', 'audio/dfpwm': 'Devices',
    dgram: 'Network', dns: 'Network', rednet: 'Network', gps: 'Network',
};

/** Splits the fenced code blocks off Markdown text: `{ prose, code }` (code: the blocks, fences included). */
export function splitCode(text) {
    const lines = text.split('\n');
    const prose = [];
    const code = [];
    for (let i = 0; i < lines.length; i++) {
        const open = /^\s*(`{3,}|~{3,})/.exec(lines[i]);
        if (open === null) { prose.push(lines[i]); continue; }
        let end = i + 1;
        while (end < lines.length && !lines[end].trim().startsWith(open[1])) end++;
        code.push(lines.slice(i, end + 1).join('\n'));
        i = end;
    }
    return { prose: prose.join('\n').replace(/\n{3,}/g, '\n\n').trim(), code };
}

/**
 * Whether nothing of a page was written by hand yet: its introduction (if it has a `#` title) and every section still
 * carry the seed marker.
 */
export function onlySeeded(text) {
    const parts = text.split(/^(?=#{1,2} )/m).slice(1);
    return parts.length > 0 && parts.every((part) => {
        const lines = part.split('\n');
        return lines.some((line) => line.trim() === SEED_MARKER) || lines.slice(1).every((line) => line.trim() === '');
    });
}

/** The group of a module: its entry in GROUPS, `Device types` for a device type. */
export function groupOf(module) {
    return GROUPS[module] ?? (module.startsWith('devices/') ? 'Device types' : 'Other');
}

/** How a module is named in the sidebar and as a page's title. */
export function titleOf(module) {
    if (module === 'globals') return 'Globals';
    if (module === 'events:native') return 'Native events';
    return module.startsWith('devices/') ? module.slice('devices/'.length) : module;
}

/** The page of a module, relative to src/api (`events:native` is `events-native.md`). */
export function moduleFile(module) {
    return `${module.replace(':', '-')}.md`;
}

/** The module of a page or fragment file (relative, with `.md`): the reverse of `moduleFile`. */
export function moduleOfFile(file) {
    const name = file.replace(/\.md$/, '');
    return name === 'events-native' ? 'events:native' : name;
}

/** The id VitePress gives a heading without one of its own (its `slugify`), so that a clash can be found first. */
export function headingSlug(text) {
    return text.normalize('NFKD').replace(/[\u0300-\u036F]/g, '').replace(/[\u0000-\u001f]/g, '')
        .replace(/[\s~`!@#$%^&*()\-_+=[\]{}|\\;:"'“”‘’<>,.?/]+/g, '-').replace(/-{2,}/g, '-').replace(/^-+|-+$/g, '')
        .replace(/^(\d)/, '_$1').toLowerCase();
}

/** A page's title (its first `# ` heading outside code): `{ text, id, own, line }`, or undefined. */
export function pageTitle(text) {
    const lines = text.split('\n');
    let fence = null;
    for (let i = 0; i < lines.length; i++) {
        const open = /^\s*(`{3,}|~{3,})/.exec(lines[i]);
        if (open !== null) {
            if (fence === null) fence = open[1];
            else if (lines[i].trim().startsWith(fence)) fence = null;
            continue;
        }
        if (fence !== null) continue;
        const heading = /^# (.*?)(?:\s*\{#([^}\s]+)\})?\s*$/.exec(lines[i]);
        if (heading === null) continue;
        const own = heading[2] !== undefined;
        return { text: heading[1], id: own ? heading[2] : headingSlug(heading[1]), own, line: i + 1 };
    }
    return undefined;
}

/** The member sections of a page's Markdown: `{ id, name, line, seeded }` (line is 1-based). */
export function memberSections(text) {
    const lines = text.split('\n');
    const sections = [];
    let fence = null;
    for (let i = 0; i < lines.length; i++) {
        const line = lines[i];
        const open = /^\s*(`{3,}|~{3,})/.exec(line);
        if (open !== null) {
            if (fence === null) fence = open[1];
            else if (line.trim().startsWith(fence)) fence = null;
            continue;
        }
        if (fence !== null) continue;
        const heading = /^## (.*?)\s*\{#([^}\s]+)\}\s*$/.exec(line);
        if (heading !== null) {
            sections.push({ id: heading[2], name: heading[1], line: i + 1, seeded: false });
        } else if (/^#{1,2} /.test(line)) {
            sections.push({ id: undefined, name: line, line: i + 1, seeded: false });
        } else if (line.trim() === SEED_MARKER && sections.length > 0) {
            sections[sections.length - 1].seeded = true;
        }
    }
    return sections.filter((section) => section.id !== undefined);
}

/** The fields a shape's section lists: the names in code font that start its list items. */
export function listedFields(text, section) {
    const lines = text.split('\n');
    const fields = [];
    let fence = null;
    for (let i = section.line; i < lines.length; i++) {
        const line = lines[i];
        if (fence === null && /^#{1,2} /.test(line)) break;
        const open = /^\s*(`{3,}|~{3,})/.exec(line);
        if (open !== null) {
            if (fence === null) fence = open[1];
            else if (line.trim().startsWith(fence)) fence = null;
            continue;
        }
        const item = fence === null ? /^[-*] `([^`]+)`/.exec(line) : null;
        if (item !== null) fields.push({ name: item[1], line: i + 1 });
    }
    return fields;
}

/** The class a member belongs to (`Term` for `Term.setCursorPos`), if it is a class member. */
export function classOf(id) {
    const dot = id.indexOf('.');
    return dot > 0 ? id.slice(0, dot) : undefined;
}

/** How many members of its own a class of `members` (a module of the language model) has. */
function ownMembers(members, cls) {
    return Object.entries(members).filter(([id, member]) =>
        id.startsWith(`${cls}.`) && member.forms.some((form) => form.inherited === undefined)).length;
}

/** The page (relative to src/api) a member of a module is described on, and its class if that is a page of its own. */
export function pageOf(module, id, members) {
    const kind = members[id]?.forms[0]?.kind;
    const cls = classOf(id) ?? (kind === 'class' || kind === 'object' ? id : undefined);
    if (cls !== undefined && ownMembers(members, cls) >= CLASS_PAGE_MEMBERS) {
        return { file: `${module.replace(':', '-')}/${cls}.md`, class: cls };
    }
    return { file: moduleFile(module) };
}
