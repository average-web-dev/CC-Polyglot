// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/stripmine/store.ts — where a stripmine job keeps its state between restarts, and the service
// unit that resumes it when the computer boots.

import service from 'service';
import storage from 'storage';

export const STATE_FILE = '/var/lib/stripmine/state.json';
export const UNIT_NAME = 'stripmine';
export const PROGRAM = '/rom/lang/js/bin/turtle/stripmine';

/** Keeps one value (the job's state) across restarts. */
export interface Store<T> {
    load(): T | undefined;
    save(value: T): void;
    clear(): void;
}

/**
 * The job's state as a `storage` value (/var/lib/stripmine/state.json), replaced atomically on every save: a restart
 * in the middle of a save leaves the old or the new state, never half of one. A damaged file counts as no job.
 */
export function fileStore<T>(file = STATE_FILE): Store<T> {
    let value = storage.open<T>(file);
    return {
        load() {
            try {
                return value.get();
            } catch (error: any) {
                if (error?.code === 'ERR_STORAGE_INVALID') return undefined;
                throw error;
            }
        },
        save: (state) => value.set(state),
        clear: () => value.delete(),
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
