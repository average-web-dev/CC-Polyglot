// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/shell/motd.ts — the message of the day: /etc/motd if there is one, else a random tip from
// /rom/motd.txt (one per line).

import fs from 'fs';
import { Dir } from '/rom/lang/js/lib/internal/constants';

export const MOTD_FILE = `${Dir.ETC}/motd`;
export const TIPS_FILE = '/rom/motd.txt';

/** The message (without a trailing newline), or undefined if there is none. */
export function motdText(): string | undefined {
    try {
        if (fs.existsSync(MOTD_FILE)) return (fs.readFileSync(MOTD_FILE, 'utf8') as string).replace(/\n$/, '');
        let tips = (fs.readFileSync(TIPS_FILE, 'utf8') as string).split('\n').filter((tip) => tip.trim() !== '');
        return tips.length > 0 ? tips[Math.floor(Math.random() * tips.length)] : undefined;
    } catch {
        return undefined;
    }
}
