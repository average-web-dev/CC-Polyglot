// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The friendlier names of some events of the computer's bus (`system.on('processStart', …)`).

import { validateString } from '/rom/lang/js/lib/internal/validators';

const EVENTS: Record<string, string> = { processStart: 'process_start', processEnd: 'process_end' };

/** The name an event has on the bus. */
export function busName(event: unknown): string {
    validateString(event, 'event');
    return Object.prototype.hasOwnProperty.call(EVENTS, event) ? EVENTS[event] : event;
}
