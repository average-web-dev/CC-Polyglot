// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/shell/subshell.ts — what a shell runs `a && b &` (and builtins in the background) with: a
// non-interactive shell for one command line, with the parent's aliases and positional parameters
// (args: line, $0, $1, …). It shows as `bash -c <line>` in the process table.

import { Shell } from '/rom/lang/js/lib/internal/shell/shell';
import { setting } from '/rom/lang/js/lib/internal/shell/settings';

export function main(args: string[]): void {
    let [line = '', name = 'bash', ...positional] = args;
    let shell = new Shell({ interactive: false, name, positional, aliases: () => setting('aliases') });
    process.exitCode = shell.run(line);
}
