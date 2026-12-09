// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/stripmine/store.ts — where a stripmine job keeps its state between restarts, and the service
// unit that resumes it when the computer boots.
//
// TODO(#95): move onto the shared storage module once it exists.

import fs from 'fs';
import path from 'path';
import service from 'service';

export const STATE_FILE = '/var/lib/stripmine/state.json';
export const UNIT_NAME = 'stripmine';
export const PROGRAM = '/rom/bin/turtle/stripmine';

/** Keeps one value (the job's state) across restarts. */
export interface Store<T> {
    load(): T | undefined;
    save(value: T): void;
    clear(): void;
}

/**
 * A store in a JSON file. A save writes `<file>.new` and renames it over the file, so a restart in the middle of a
 * save leaves the old or the new state, never half of one.
 */
export function fileStore<T>(file = STATE_FILE): Store<T> {
    let next = `${file}.new`;
    let read = (name: string): T | undefined => {
        try {
            return JSON.parse(fs.readFileSync(name, 'utf8') as string) as T;
        } catch {
            return undefined;
        }
    };
    return {
        load: () => read(file) ?? read(next),
        save(value) {
            fs.mkdirSync(path.dirname(file), { recursive: true });
            fs.writeFileSync(next, JSON.stringify(value));
            fs.renameSync(next, file);
        },
        clear() {
            fs.rmSync(file, { force: true });
            fs.rmSync(next, { force: true });
        },
    };
}

/**
 * Register the unit that runs `stripmine --resume` when the computer boots, on the first console (services start
 * before the shells, so no shell starts there while the job runs; it comes back when the job ends).
 */
export function enableAutostart(): void {
    service.register({
        name: UNIT_NAME,
        description: 'Continues the unfinished stripmine job after a restart',
        exec: [PROGRAM, '--resume', '--console', '1'],
        enabled: true,
    });
}

/**
 * The job ended or was stopped: not at boot any more. Only disabled, not unregistered: the job may run as the
 * service itself, and unregistering stops the service.
 */
export function disableAutostart(): void {
    if (exists()) service.disable(UNIT_NAME);
}

/** Forget the unit (stopping the job if it runs as the service). */
export function removeAutostart(): void {
    if (exists()) service.unregister(UNIT_NAME);
}

function exists(): boolean {
    try {
        service.status(UNIT_NAME);
        return true;
    } catch {
        return false;
    }
}
