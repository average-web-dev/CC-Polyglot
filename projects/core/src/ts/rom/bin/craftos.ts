// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craftos — CC: Tweaked's CraftOS as a program (Phase 20): its shell, or one script in its environment.

import { spawnSync } from 'child_process';
import system from 'system';
import { defineCommand } from 'util';
import { Color } from '/rom/lib/color';
import { CSI } from '/rom/lib/internal/csi';
import { fail } from '/rom/lib/internal/program';
import { signalExitCode } from '/rom/lib/internal/constants';

/** CraftOS's machine layer: it builds what CC's bios expects and runs the bios (/rom/craftos/boot.lua). */
const BOOT = '/rom/craftos/boot.lua';
const PALETTE_INDICES = Array.from({ length: 16 }, (_, i) => i);

export const command = defineCommand({
    name: 'craftos',
    description: 'Run CraftOS, the operating system of CC: Tweaked, in this terminal: its shell, or with -s one Lua '
        + 'script in its environment. CC programs run unchanged; the process ends when the shell or the script does.',
    options: {
        script: { short: 's', type: 'string', complete: 'file', description: 'Run this script instead of the shell; its outcome is the exit code', placeholder: 'script' },
        console: { description: 'The console\'s session, as the OS starts it with console.shell craftos: CC\'s reboot reboots the computer' },
    },
    positionals: [{ name: 'args', placeholder: 'args…', variadic: true, passthrough: true }],
    examples: ['craftos', 'craftos -s hello.lua', 'craftos -s /disk/startup.lua --verbose'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let script = args.get('script');
    let words = args.positionals.args;
    if (script === undefined && words.length > 0) {
        command.fail('arguments need a script (-s)');
        return;
    }
    if (script !== undefined && args.get('console')) {
        command.fail('--console runs the shell, not a script');
        return;
    }
    // The shell owns the whole screen, as on a CC computer; bash's screen comes back when it ends.
    let shell = script === undefined;
    if (shell) process.stdout.write(CSI.alternateScreen(true));
    // CraftOS gives back a palette it changed; killed, it cannot, so the colours shown before are kept here.
    let palette = process.stdout.isTTY ? PALETTE_INDICES.map((i) => process.stdout.getPaletteColor(i)) : [];
    let result = spawnSync(BOOT, script !== undefined ? ['-s', script, ...words] : args.get('console') ? ['--console'] : []);
    // CraftOS asks for the keyboard protocol and bracketed paste while it reads keys and undoes that when it ends;
    // killed, it cannot.
    if (result.signal && process.stdout.isTTY) {
        let colors = palette.map((color, i) => color === undefined ? '' : CSI.setPaletteColor(i, new Color(color.r, color.g, color.b, color.a))).join('');
        process.stdout.write(CSI.popKeyboardFlags() + CSI.bracketedPaste(false) + colors);
    }
    if (shell) process.stdout.write(CSI.alternateScreen(false) + CSI.reset + CSI.showCursor);
    if (result.error !== undefined) {
        fail('craftos', String(result.error.message));
        return;
    }
    process.exitCode = result.status ?? signalExitCode(system.Signal[result.signal as SignalName] ?? 0);
}
