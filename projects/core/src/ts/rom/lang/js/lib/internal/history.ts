// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/history.ts — a readline history kept in a file (~/.bash_history, ~/.js_history), one line per entry,
// oldest first (a `storage` journal). Every accepted line is appended at once, so a reboot loses nothing and several
// interfaces (shells on other consoles) add to the same file without overwriting each other's lines; each sees the
// others' at its next start.

import storage from 'storage';

/** What persistHistory keeps. */
export interface HistoryOptions {
    /** The file, or null to keep the history in memory only. */
    file: string | null;
    /** How many entries the interface keeps in memory. */
    size: number;
    /** How many lines the file keeps: an interface loads that many, and an append cuts the file back once it is 25 % over. */
    fileSize: number;
    /** Leave out lines starting with a space (Bash's HISTCONTROL=ignorespace). */
    ignoreSpace?: boolean;
}

/** The persisted history of one interface: `history -r` / `-w` / `-c` act on it. */
export interface PersistentHistory {
    /** The entries, oldest first. */
    lines(): string[];
    /** Forget the entries in memory (`history -c`); the file stays. */
    clear(): void;
    /** Add the file's lines to the entries in memory (`history -r`). */
    read(): void;
    /** Replace the file with the entries in memory (`history -w`). */
    write(): void;
}

/** The interface the history belongs to: readline's `history` (newest first) and its 'history' event. */
interface HistoryInterface {
    history: string[];
    historySize: number;
    on(event: 'history', listener: (history: string[]) => void): unknown;
}

/**
 * Load the history file into `rl` (its newest `fileSize` lines) and append every line the interface adds to its
 * history from now on, leaving out what readline already drops (empty lines, the same line twice in a row) and, with
 * `ignoreSpace`, lines starting with a space. The file is a `storage` journal: appends and the cut back to `fileSize`
 * lines run under its lock.
 */
export function persistHistory(rl: HistoryInterface, options: HistoryOptions): PersistentHistory {
    let { file, ignoreSpace = false } = options;
    let fileSize = Math.max(0, options.fileSize);
    rl.historySize = Math.max(0, options.size);
    let journal = file === null ? null : storage.journal(file, { limit: fileSize });

    let load = (): string[] => {
        try {
            return journal?.read() ?? [];
        } catch {
            return [];
        }
    };
    /** Put `lines` (oldest first) into readline's history (newest first), within its size. */
    let adopt = (lines: string[]) => {
        let merged = lines.slice().reverse().concat(rl.history);
        rl.history.length = 0;
        for (let line of merged.slice(0, rl.historySize)) rl.history.push(line);
    };

    adopt(load());
    /** The newest entry already persisted: readline reports a repeated line again without adding it. */
    let newest: string | undefined = rl.history[0];

    rl.on('history', (history: string[]) => {
        let line = history[0];
        if (line === undefined || line === newest) return;
        if (ignoreSpace && line.startsWith(' ')) {
            history.shift();
            return;
        }
        newest = line;
        if (journal === null || /[\r\n]/.test(line)) return;
        try {
            journal.append(line);
        } catch {
            // A read-only home: the history stays in memory.
        }
    });

    return {
        lines: () => rl.history.slice().reverse(),
        clear: () => {
            rl.history.length = 0;
            newest = undefined;
        },
        read: () => {
            adopt(load());
            newest = rl.history[0];
        },
        write: () => {
            try {
                journal?.rewrite(rl.history.slice(0, fileSize).reverse().filter((line) => !/[\r\n]/.test(line)));
            } catch {
                // A read-only home.
            }
        },
    };
}
