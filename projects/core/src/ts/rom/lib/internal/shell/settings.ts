// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/shell/settings.ts — the shell's config keys (/etc/bash.json, /etc/motd.json, /etc/console.json;
// `config list`).

import config from 'config';

export const bashConfig = config.define('bash', {
    aliases: {
        type: 'object', values: 'string', description: 'Command aliases: the first word of a command is replaced.',
        default: { dir: 'ls', copy: 'cp', move: 'mv', delete: 'rm', rs: 'redstone' },
    },
    autocompleteHidden: {
        type: 'boolean', default: false, description: 'Offer names starting with a dot when completing.',
    },
    historySize: {
        type: 'number', integer: true, min: 0, default: 500,
        description: 'How many commands an interactive shell remembers (Bash\'s HISTSIZE).',
    },
    historyFileSize: {
        type: 'number', integer: true, min: 0, default: 500,
        description: 'How many commands $HISTFILE (default ~/.bash_history) keeps; cut back once it is 25 % over (HISTFILESIZE).',
    },
});

export const motdConfig = config.define('motd', {
    enabled: {
        type: 'boolean', default: true, description: 'Show /etc/motd (or a tip) when a console\'s shell starts.',
    },
});

export const consoleConfig = config.define('console', {
    shell: {
        type: 'string', enum: ['bash', 'craftos'], default: 'bash',
        description: 'What the OS starts on the first console at boot: bash, or craftos (CC: Tweaked\'s OS; `exit` there '
            + 'returns to bash until the next boot).',
    },
});

let warned = false;

/** A setting; an unreadable /etc file (not a regular file, …) must not break every line: defaults, once warned. */
export function setting<K extends keyof typeof bashConfig.schema>(key: K): ConfigValue<(typeof bashConfig.schema)[K]> {
    try {
        return bashConfig.get(key);
    } catch (error: any) {
        if (!warned) {
            warned = true;
            console.error(`bash: /etc/bash.json: ${error?.message ?? error}; using the defaults`);
        }
        return bashConfig.schema[key].default as ConfigValue<(typeof bashConfig.schema)[K]>;
    }
}
