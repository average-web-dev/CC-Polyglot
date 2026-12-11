// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import DefaultTheme from 'vitepress/theme';
import type { Theme } from 'vitepress';
import { h, nextTick, watch } from 'vue';
import { inBrowser, useData, useRoute } from 'vitepress';
import ApiIndex from './ApiIndex.vue';
import LanguageSwitch from './LanguageSwitch.vue';
import { applyLanguage } from './language';
import './custom.css';

export default {
    extends: DefaultTheme,
    Layout() {
        return h(DefaultTheme.Layout, null, { 'nav-bar-content-after': () => h(LanguageSwitch) });
    },
    enhanceApp({ app }) {
        app.component('ApiIndex', ApiIndex);
    },
    setup() {
        // A new page brings new code groups: show the chosen language in them too.
        if (!inBrowser) return;
        const route = useRoute();
        const { theme } = useData();
        watch(() => route.path, () => nextTick(() => {
            const id = document.documentElement.dataset.lang;
            if (id !== undefined) applyLanguage(id, theme.value.languages ?? []);
        }), { immediate: true });
    },
} satisfies Theme;
