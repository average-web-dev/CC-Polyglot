// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// label — the label of this computer, or of the disk in a drive:
//
//   label get [drive]          label set <text> [drive]          label clear [drive]

import system from 'system';
import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

const drivePositional = { name: 'drive', description: 'A disk drive (id, /dev path or side); default: this computer',
    complete: 'device' } as const;

export const command = defineCommand({
    name: 'label',
    description: 'Show, set or clear the label of this computer or of the disk in a drive.',
    subcommands: {
        get: defineCommand({ description: 'Print the label', positionals: [drivePositional] }),
        set: defineCommand({
            description: 'Set the label',
            positionals: [{ name: 'text', required: true, complete: () => [] }, drivePositional],
        }),
        clear: defineCommand({ description: 'Remove the label', positionals: [drivePositional] }),
    },
    examples: ['label set Miner', 'label get left', 'label clear'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let sub = args.subcommand;
    if (sub === undefined) return command.fail('missing command (get, set or clear)');
    let drive: string | undefined = sub.args.positionals.drive;
    if (drive !== undefined && !peripheral.hasType(drive, 'drive')) return fail('label', `${drive}: No disk drive`);
    if (drive !== undefined && !peripheral.call(drive, 'isDiskPresent')) return fail('label', `${drive}: No disk`);
    let what = drive === undefined ? 'Computer' : 'Disk';
    let get = (): string | null => (drive === undefined
        ? system.getComputerLabel() : peripheral.call(drive, 'getDiskLabel') as string | null);
    let set = (label?: string) => {
        if (drive === undefined) system.setComputerLabel(label); else peripheral.call(drive, 'setDiskLabel', label);
    };

    switch (sub.name) {
        case 'get': {
            let label = get();
            console.log(label == null ? `${what} has no label` : `${what} label is "${label}"`);
            return;
        }
        case 'set':
            set(sub.args.positionals.text);
            console.log(`${what} label set to "${get()}"`);
            return;
        case 'clear':
            set();
            console.log(`${what} label cleared`);
            return;
    }
}
