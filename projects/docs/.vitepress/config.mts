// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { defineConfig } from 'vitepress';

const repository = 'https://github.com/average-web-dev/CC-Polyglot';

// The site is served below a path on GitHub Pages (/CC-Polyglot/); the docs.yml workflow sets DOCS_BASE.
const base = process.env.DOCS_BASE ?? '/';

export default defineConfig({
    title: 'CC: Polyglot',
    description: 'Programmable computers and turtles for Minecraft, programmed in JavaScript and TypeScript.',
    lang: 'en-GB',
    base,
    srcDir: 'src',
    outDir: 'build/site',
    cacheDir: 'build/cache',
    cleanUrls: true,
    lastUpdated: false,
    head: [['link', { rel: 'icon', type: 'image/png', href: `${base}logo.png` }]],

    markdown: {
        theme: { light: 'github-light', dark: 'github-dark' },
    },

    themeConfig: {
        logo: { src: '/logo.png', alt: '' },
        nav: [
            { text: 'Guide', link: '/guide/', activeMatch: '^/guide/' },
            { text: 'Reference', link: '/reference/', activeMatch: '^/reference/' },
            { text: 'Development', link: '/dev/', activeMatch: '^/dev/' },
        ],
        sidebar: {
            '/guide/': [
                {
                    text: 'Writing programs',
                    items: [
                        { text: 'Writing programs in your editor', link: '/guide/editor' },
                        { text: 'Writing fast programs', link: '/guide/fast-programs' },
                    ],
                },
                {
                    text: 'Running a server',
                    items: [{ text: 'Running GraalJS fast', link: '/guide/performance' }],
                },
            ],
            '/reference/': [
                {
                    text: 'Data shapes',
                    items: [
                        { text: 'Item details', link: '/reference/item-details' },
                        { text: 'Block details', link: '/reference/block-details' },
                        { text: 'Entity details', link: '/reference/entity-details' },
                    ],
                },
            ],
            '/dev/': [{ text: 'Development', items: [{ text: 'Overview', link: '/dev/' }] }],
        },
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
