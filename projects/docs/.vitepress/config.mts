// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitepress';
import { apiPlugin, apiSidebar, codeLanguagesPlugin, loadLanguages } from './api.mts';
import { loadPrograms, programSidebar } from './programs.mts';
import { LANGUAGE_KEY } from './theme/language';

const repository = 'https://github.com/average-web-dev/CC-Polyglot';

// The site is served below a path on GitHub Pages (/CC-Polyglot/); the docs.yml workflow sets DOCS_BASE.
const base = process.env.DOCS_BASE ?? '/';

const docsDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const languages = loadLanguages(docsDir);
const languageIds = languages.map((language) => language.id);

// Before the page is drawn: the language from ?lang=, else the one chosen before, else the first.
const chooseLanguage = `(() => {
  const ids = ${JSON.stringify(languageIds)};
  let id = new URLSearchParams(location.search).get('lang');
  try { if (ids.includes(id)) localStorage.setItem('${LANGUAGE_KEY}', id); else id = localStorage.getItem('${LANGUAGE_KEY}'); } catch {}
  document.documentElement.dataset.lang = ids.includes(id) ? id : ids[0];
})();`;
// Only the chosen language's block of each API member is shown, and only its notes (`.lang-only`, e.g. on a page whose
// examples that language cannot run yet).
const languageRules = languageIds
    .map((id) => `html[data-lang="${id}"] :is(.api-lang, .lang-only):not([data-lang="${id}"])`)
    .join(',\n') + ' { display: none; }';
// The other pages' TypeScript blocks come as a JavaScript and a TypeScript copy, and maybe twins in other languages
// (codeLanguagesPlugin): each language sees its own block, a language without a twin the TypeScript one, marked.
const codeRules = languageIds.map((id) => id === 'js' || id === 'ts'
    ? `html[data-lang="${id}"] .code-lang:not([data-lang="${id}"])`
    : `html[data-lang="${id}"] .code-langs[data-has~="${id}"] .code-lang:not([data-lang="${id}"]),\n`
        + `html[data-lang="${id}"] .code-langs:not([data-has~="${id}"]) .code-lang:not([data-lang="ts"])`)
    .join(',\n') + ' { display: none; }\n'
    + languages.filter(({ id }) => id !== 'js' && id !== 'ts').map(({ id, label }) =>
        `html[data-lang="${id}"] .code-langs:not([data-has~="${id}"]) .code-lang[data-lang="ts"]::before`
        + ` { content: ${JSON.stringify(`No ${label} version of this example yet: TypeScript`)}; }`).join('\n');

export default defineConfig({
    title: 'CC: Polyglot',
    description: 'Programmable computers and turtles for Minecraft, programmed in JavaScript, TypeScript and Lua.',
    lang: 'en-GB',
    base,
    srcDir: 'src',
    outDir: 'build/site',
    cacheDir: 'build/cache',
    cleanUrls: true,
    lastUpdated: false,
    head: [
        ['link', { rel: 'icon', type: 'image/png', href: `${base}logo.png` }],
        ['script', {}, chooseLanguage],
        ['style', {}, languageRules + '\n' + codeRules],
    ],

    markdown: {
        theme: { light: 'github-light', dark: 'github-dark' },
        config: (md) => md.use(apiPlugin(languages)).use(codeLanguagesPlugin(languages)),
    },

    themeConfig: {
        logo: { src: '/logo.png', alt: '' },
        nav: [
            { text: 'Guide', link: '/guide/', activeMatch: '^/guide/' },
            { text: 'Tutorials', link: '/tutorials/', activeMatch: '^/tutorials/' },
            { text: 'API', link: '/api/', activeMatch: '^/api/' },
            { text: 'Programs', link: '/programs/', activeMatch: '^/programs/' },
            { text: 'Reference', link: '/reference/', activeMatch: '^/reference/' },
            { text: 'Development', link: '/dev/', activeMatch: '^/dev/' },
        ],
        sidebar: {
            '/tutorials/': [
                { text: 'Tutorials', items: [{ text: 'Overview', link: '/tutorials/' }] },
                {
                    text: 'A to-do list',
                    items: [
                        { text: 'Overview', link: '/tutorials/todo/' },
                        { text: '1. The first program', link: '/tutorials/todo/first-program' },
                        { text: '2. Keeping the list in a file', link: '/tutorials/todo/files' },
                        { text: '3. Reminders', link: '/tutorials/todo/reminders' },
                        { text: '4. A real command line', link: '/tutorials/todo/command-line' },
                        { text: '5. Saving safely', link: '/tutorials/todo/storage' },
                        { text: '6. Settings', link: '/tutorials/todo/config' },
                    ],
                },
                {
                    text: 'A furnace feeder',
                    items: [
                        { text: 'Overview', link: '/tutorials/furnace/' },
                        { text: '1. Finding the devices', link: '/tutorials/furnace/devices' },
                        { text: '2. Moving items', link: '/tutorials/furnace/moving' },
                        { text: '3. Devices that come and go', link: '/tutorials/furnace/robust' },
                        { text: '4. A status monitor', link: '/tutorials/furnace/monitor' },
                        { text: '5. Running as a service', link: '/tutorials/furnace/service' },
                        { text: '6. Settings that change', link: '/tutorials/furnace/config' },
                    ],
                },
                {
                    text: 'A mining turtle',
                    items: [
                        { text: 'Overview', link: '/tutorials/miner/' },
                        { text: '1. First steps', link: '/tutorials/miner/first-steps' },
                        { text: '2. A tunnel program', link: '/tutorials/miner/tunnel' },
                        { text: '3. Knowing where it is', link: '/tutorials/miner/position' },
                        { text: '4. Reporting by radio', link: '/tutorials/miner/radio' },
                        { text: '5. Orders from afar', link: '/tutorials/miner/remote' },
                    ],
                },
            ],
            '/guide/': [
                {
                    text: 'Introduction',
                    items: [
                        { text: 'Getting started', link: '/guide/' },
                        { text: 'Using the shell', link: '/guide/shell' },
                    ],
                },
                {
                    text: 'Writing programs',
                    items: [
                        { text: 'Writing programs', link: '/guide/programs' },
                        { text: 'Modules', link: '/guide/modules' },
                        { text: 'Writing programs in your editor', link: '/guide/editor' },
                        { text: 'Writing fast programs', link: '/guide/fast-programs' },
                        { text: 'Finding errors', link: '/guide/debugging' },
                    ],
                },
                {
                    text: 'Devices',
                    items: [
                        { text: 'Turtles', link: '/guide/turtles' },
                        { text: 'Setting up GPS', link: '/guide/gps' },
                        { text: 'Playing audio with speakers', link: '/guide/audio' },
                    ],
                },
                {
                    text: 'Running a server',
                    items: [
                        { text: 'Running GraalJS fast', link: '/guide/performance' },
                        { text: 'Allowing access to local IPs', link: '/guide/local-ips' },
                    ],
                },
            ],
            '/api/': apiSidebar(path.join(docsDir, 'src')),
            '/programs/': programSidebar(loadPrograms()),
            '/reference/': [
                {
                    text: 'The mod',
                    items: [
                        { text: 'The /ccpolyglot command', link: '/reference/command' },
                        { text: 'Datapacks', link: '/reference/datapacks' },
                        { text: 'Upgrades and attributes', link: '/reference/upgrades' },
                        { text: 'Turtle looks', link: '/reference/turtle-looks' },
                        { text: 'Errors', link: '/reference/errors' },
                    ],
                },
                {
                    text: 'Data shapes',
                    items: [
                        { text: 'Item details', link: '/reference/item-details' },
                        { text: 'Block details', link: '/reference/block-details' },
                        { text: 'Entity details', link: '/reference/entity-details' },
                    ],
                },
            ],
            '/dev/': [
                {
                    text: 'Development',
                    items: [
                        { text: 'Overview', link: '/dev/' },
                        { text: 'Building and running', link: '/dev/building' },
                        { text: 'Testing', link: '/dev/testing' },
                        { text: 'Architecture', link: '/dev/architecture' },
                        { text: 'The runtime model', link: '/dev/runtime' },
                        { text: 'Types and the compiler', link: '/dev/types' },
                        { text: 'The documentation website', link: '/dev/documentation' },
                    ],
                },
            ],
        },
        languages: languages.map(({ id, label }) => ({ id, label })),
        search: { provider: 'local' },
        editLink: {
            pattern: `${repository}/edit/master/projects/docs/src/:path`,
            text: 'Edit this page on GitHub',
        },
        socialLinks: [{ icon: 'github', link: repository }],
        footer: {
            message: 'CC: Polyglot is a fork of CC: Tweaked, not affiliated with or endorsed by the CC: Tweaked or ComputerCraft teams.',
        },
    },
});
