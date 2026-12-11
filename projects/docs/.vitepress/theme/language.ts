// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

/** Where the chosen language of the code is kept (also read by the inline script in the config's head). */
export const LANGUAGE_KEY = 'cc-polyglot-language';

/**
 * Shows the chosen language: the API blocks follow `<html data-lang>` through CSS, and the code groups of the guides
 * switch to the tab with the language's name.
 */
export function applyLanguage(id: string, languages: { id: string; label: string }[]): void {
    document.documentElement.dataset.lang = id;
    const label = languages.find((language) => language.id === id)?.label;
    if (label === undefined) return;
    for (const input of document.querySelectorAll<HTMLInputElement>('.vp-code-group .tabs input')) {
        const tab = document.querySelector<HTMLLabelElement>(`label[for="${input.id}"]`);
        if (tab?.textContent?.trim() === label && !input.checked) input.click();
    }
}
