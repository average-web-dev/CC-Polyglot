// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/hostname.ts — the computer's hostname (/etc/hostname) and the static host table (/etc/hosts), M5.
// The hostname is the first line of /etc/hostname; without one it is the label (blanks become `-`) or `computer-<id>`.
// /etc/hosts has one entry per line: `<computer id> <name> [alias…]`, `#` starts a comment.

import fs from 'fs';
import system from 'system';
import { Dir } from '/rom/lang/js/lib/internal/constants';

export const HOSTNAME_FILE = `${Dir.ETC}/hostname`;
export const HOSTS_FILE = `${Dir.ETC}/hosts`;

const VALID = /^[A-Za-z0-9][A-Za-z0-9._-]{0,62}$/;

/** Names that mean something else: a computer id, `localhost`, the broadcast address. */
function isReserved(name: string): boolean {
    let key = name.toLowerCase();
    return /^\d+$/.test(name) || key === 'localhost' || key === 'broadcast'; // = dgram.BROADCAST (importing dgram here would make a cycle)
}

export function isValidHostname(name: string): boolean {
    return VALID.test(name) && !isReserved(name);
}

function firstLine(path: string): string | undefined {
    try {
        let text = fs.readFileSync(path, 'utf8') as string;
        for (let line of text.split('\n')) {
            let trimmed = line.trim();
            if (trimmed !== '' && !trimmed.startsWith('#')) return trimmed;
        }
    } catch {
        // No file: the default applies.
    }
    return undefined;
}

/** The computer's hostname. */
export function hostname(): string {
    let stored = firstLine(HOSTNAME_FILE);
    if (stored !== undefined && isValidHostname(stored)) return stored;
    let label = system.getComputerLabel();
    if (label != null) {
        let name = label.trim().replace(/\s+/g, '-');
        if (isValidHostname(name)) return name;
    }
    return `computer-${system.getComputerID()}`;
}

/** Store a hostname in /etc/hostname. */
export function setHostname(name: string): void {
    if (!isValidHostname(name)) throw new TypeError(`${name}: invalid hostname`);
    fs.mkdirSync(Dir.ETC, { recursive: true });
    fs.writeFileSync(HOSTNAME_FILE, name + '\n');
}

/** The entries of /etc/hosts: lower-case name → computer id (the first entry for a name wins). */
export function hosts(): Map<string, number> {
    let table = new Map<string, number>();
    let text: string;
    try {
        text = fs.readFileSync(HOSTS_FILE, 'utf8') as string;
    } catch {
        return table;
    }
    for (let line of text.split('\n')) {
        let fields = line.replace(/#.*/, '').trim().split(/\s+/);
        if (fields.length < 2 || !/^\d+$/.test(fields[0])) continue;
        for (let name of fields.slice(1)) {
            let key = name.toLowerCase();
            if (!table.has(key)) table.set(key, Number(fields[0]));
        }
    }
    return table;
}
