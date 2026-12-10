// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// kill — send programs a signal by pid (see ps):
//
//   kill <pid>…                 SIGTERM: "Terminated", exit code 143
//   kill -s <signal> <pid>…     or -<signal>: a name (also without SIG) or number, e.g. -KILL, -9, -STOP, -CONT
//   kill -- -<pgid>             every program of a process group (also after -s <signal>)
//   kill -l                     list the signals

import system, { Signal } from 'system';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

/** `text` (TERM, SIGTERM, 15) as a Signal, or undefined. */
function signalOf(text: string): Signal | undefined {
    let upper = text.toUpperCase();
    for (let [name, number] of Object.entries(Signal)) {
        if (upper === name || 'SIG' + upper === name || text === String(number)) return number;
    }
    return undefined;
}

export const command = defineCommand({
    name: 'kill',
    description: 'Send programs a signal (default SIGTERM) by process id (see `ps`), or a process group by -pgid '
        + '(after --). -<signal> works too: -9, -KILL, -STOP.',
    options: {
        signal: { type: 'string', short: 's', placeholder: 'signal', description: 'The signal: a name (with or without SIG) or number',
            complete: (partial) => Object.keys(Signal).filter((name) => name.startsWith(partial.toUpperCase())) },
        list: { short: 'l', description: 'List the signals' },
    },
    positionals: [{ name: 'pid', variadic: true, description: 'Process ids; -pgid for a group (after --)',
        complete: (partial) => system.processes().map((info) => String(info.pid)).filter((pid) => pid.startsWith(partial)) }],
    examples: ['kill 12', 'kill -9 12', 'kill -s STOP 12', 'kill -- -12'],
});

export function main(argv: string[]): void {
    // -9, -KILL, -SIGKILL: shorthand for -s.
    let first = argv[0];
    if (first !== undefined && /^-(\d+|[A-Za-z]{2,})$/.test(first) && !/^-(l|s|-.*)$/.test(first) && first !== '--help') {
        argv = ['-s', first.slice(1), ...argv.slice(1)];
    }
    let args = command.parse(argv);
    if (args.get('list')) {
        console.log(Object.entries(Signal).map(([name, number]) => `${number}) ${name}`).join('  '));
        return;
    }
    let signal: Signal = Signal.SIGTERM;
    let given = args.get('signal');
    if (given !== undefined) {
        let named = signalOf(given);
        if (named === undefined) return fail('kill', `${given}: invalid signal specification`);
        signal = named;
    }
    let pids: string[] = args.positionals.pid;
    if (pids.length === 0) command.fail('missing process id');
    for (let text of pids) {
        let pid = Number(text);
        if (!Number.isInteger(pid) || text.trim() === '') {
            fail('kill', `${text}: arguments must be process ids`);
            continue;
        }
        try {
            process.kill(pid, signal);
        } catch (error: any) {
            fail('kill', error?.code === 'ESRCH' ? `(${pid}) - No such process`
                : error?.code === 'EPERM' ? `(${pid}) - Operation not permitted`
                : `${error?.message ?? error}`);
        }
    }
}
