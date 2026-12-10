// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// systemctl — control the services (#68; units in /rom/services and /etc/services, see the `service` module):
//
//   systemctl list                              every unit: state, enabled, pid, description
//   systemctl status <unit>                     state, pid, uptime, restarts, the last log lines
//   systemctl start | stop | restart | reload <unit>…
//   systemctl enable <unit>… [--now]            start at boot (--now: start it now too)
//   systemctl enable <program> [--name=<unit>] [--restart=no|on-failure|always] [--after=<unit>]… [--now] [-- args…]
//                                               a new unit /etc/services/<name>.json running the program
//   systemctl disable <unit>… [--now]           no longer at boot (--now: stop it too)
//   systemctl logs [-f] [-n <lines>] [unit]     the unit's log (/var/log/<unit>.log; every unit's without one);
//                                               -f follows it until Ctrl+C
//
// Exit codes: 0 done, 1 an operation failed, 2 wrong usage.

import fs from 'fs';
import path from 'path';
import service from 'service';
import { defineCommand } from 'util';
import { completeKind } from '/rom/lang/js/lib/internal/completion';
import { resolveProgram } from '/rom/lang/js/lib/internal/path';
import { LOG_DIR } from '/rom/lang/js/lib/internal/services';

const units = (partial: string) => service.list().map((s) => s.name).filter((name) => name.startsWith(partial));
const unitList = { name: 'unit', required: true, variadic: true, complete: units } as const;
const listCommand = defineCommand({ description: 'Every unit: state, enabled, pid, description' });

export const command = defineCommand({
    name: 'systemctl',
    description: 'Control the services: units in /rom/services and /etc/services (see `man -s 3 service`).',
    subcommands: {
        list: listCommand,
        'list-units': listCommand,
        status: defineCommand({
            description: 'State, pid, uptime, restarts and the last log lines of a unit',
            positionals: [{ name: 'unit', required: true, complete: units }],
        }),
        start: defineCommand({ description: 'Start units', positionals: [unitList] }),
        stop: defineCommand({ description: 'Stop units', positionals: [unitList] }),
        restart: defineCommand({ description: 'Stop and start units', positionals: [unitList] }),
        reload: defineCommand({ description: 'Send units SIGHUP (their reload)', positionals: [unitList] }),
        enable: defineCommand({
            description: 'Start units at boot; or create a unit /etc/services/<name>.json running a program (its '
                + 'arguments after --)',
            options: {
                now: { description: 'Start it now too' },
                name: { type: 'string', placeholder: 'unit', description: 'The new unit\'s name (default: the program\'s)' },
                restart: { type: 'string', choices: ['no', 'on-failure', 'always'], description: 'When to restart the program' },
                after: { type: 'string', multiple: true, placeholder: 'unit', description: 'Start after this unit', complete: units },
            },
            positionals: [{ name: 'unit', required: true, variadic: true, placeholder: 'unit | program',
                complete: (partial: string, ctx: CompletionContext) => units(partial).concat(completeKind('program', partial, ctx)) }],
        }),
        disable: defineCommand({
            description: 'No longer start units at boot',
            options: { now: { description: 'Stop them too' } },
            positionals: [unitList],
        }),
        logs: defineCommand({
            description: 'A unit\'s log (/var/log/<unit>.log; every unit\'s without one)',
            options: {
                follow: { short: 'f', description: 'Keep printing what is appended, until Ctrl+C' },
                lines: { short: 'n', type: 'integer', placeholder: 'n', description: 'Only the last n lines',
                    validate: (n: number) => n >= 0 || 'must not be negative' },
            },
            positionals: [{ name: 'unit', complete: units }],
        }),
    },
    examples: ['systemctl list', 'systemctl enable /miner.js --restart=always --now', 'systemctl logs -f miner'],
});

class UsageError extends Error {}

function fail(message: string): void {
    console.error(`systemctl: ${message}`);
    process.exitCode = 1;
}

/** Milliseconds as m:ss (h:mm:ss from an hour on). */
function duration(ms: number): string {
    let seconds = Math.max(0, Math.floor(ms / 1000));
    let pad = (n: number) => String(n).padStart(2, '0');
    let h = Math.floor(seconds / 3600), m = Math.floor(seconds / 60) % 60, s = seconds % 60;
    return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${m}:${pad(s)}`;
}

function time(ms: number): string {
    return new Date(ms).toISOString().replace('T', ' ').slice(0, 19);
}

/** Run `action` for every unit, reporting failures; at least one unit is needed. */
function eachUnit(units: string[], action: (name: string) => void): void {
    if (units.length === 0) throw new UsageError('no unit given');
    for (let name of units) {
        try {
            action(name);
        } catch (error: any) {
            fail(`${name}: ${error?.message ?? error}`);
        }
    }
}

function list(): void {
    let rows = service.list().map((s) => [
        s.name, s.state, s.enabled ? 'enabled' : 'disabled', s.pid === null ? '-' : String(s.pid), s.description,
    ]);
    if (rows.length === 0) {
        console.log('No units (see systemctl enable, /etc/services).');
        return;
    }
    let header = ['UNIT', 'STATE', 'ENABLED', 'PID', 'DESCRIPTION'];
    let widths = header.map((title, i) => Math.max(title.length, ...rows.map((row) => row[i].length)));
    for (let row of [header, ...rows]) {
        console.log(row.map((cell, i) => (i < row.length - 1 ? cell.padEnd(widths[i]) : cell)).join('  ').replace(/ +$/, ''));
    }
}

function status(name: string): void {
    let s = service.status(name);
    let now = Date.now();
    console.log(`${s.state === 'running' ? '*' : 'o'} ${s.name}${s.description === '' ? '' : ' - ' + s.description}`);
    console.log(`  Loaded: ${s.path} (${s.enabled ? 'enabled' : 'disabled'})`);
    let active = s.state;
    if (s.since !== null) {
        active += s.pid !== null ? ` since ${time(s.since)}; ${duration(now - s.since)}` : ` (last run ${time(s.since)})`;
    }
    console.log(`  Active: ${active}`);
    if (s.pid !== null) console.log(`     PID: ${s.pid}`);
    console.log(`    Exec: ${s.unit.exec.join(' ')}`);
    if (s.restarts > 0) console.log(`Restarts: ${s.restarts}`);
    if (s.pid === null && (s.exitCode !== null || s.signal !== null)) {
        console.log(`  Exited: ${s.signal !== null ? 'signal ' + s.signal : 'code ' + s.exitCode}`);
    }
    let lines = service.logs(name, 10);
    if (lines.length > 0) {
        console.log('');
        for (let line of lines) console.log(line);
    }
}

function isUnit(name: string): boolean {
    try {
        service.status(name);
        return true;
    } catch {
        return false;
    }
}

interface EnableOptions {
    name?: string;
    restart?: 'no' | 'on-failure' | 'always';
    after: string[];
    now: boolean;
    /** The units (or the program). */
    rest: string[];
    /** What follows `--`: the program's arguments. */
    programArgs: string[];
}

function enable(options: EnableOptions): void {
    let [first] = options.rest;
    if (first === undefined) throw new UsageError('no unit or program given');
    let isProgram = first.includes('/') || options.restart !== undefined || options.after.length > 0
        || options.name !== undefined || options.programArgs.length > 0 || !isUnit(first);
    if (!isProgram) {
        eachUnit(options.rest, (name) => {
            service.enable(name);
            console.log(`Enabled ${name}`);
            if (options.now) service.start(name);
        });
        return;
    }
    if (options.rest.length > 1) throw new UsageError('enable takes one program (its arguments go after --)');
    // A file in the working directory, as given, or a program on PATH.
    let local = path.resolve(process.cwd(), first);
    let program: string;
    try {
        program = fs.existsSync(local) && !fs.statSync(local).isDirectory() ? local : resolveProgram(first, process.cwd());
    } catch {
        return fail(`${first}: no such unit or program`);
    }
    let name = options.name ?? path.basename(program).replace(/\.js$/, '');
    if (isUnit(name) && options.name === undefined) {
        return fail(`a unit ${name} exists already (pick another with --name=<unit>)`);
    }
    service.register({
        name,
        exec: [program, ...options.programArgs],
        ...(options.restart !== undefined ? { restart: options.restart } : {}),
        ...(options.after.length > 0 ? { after: options.after } : {}),
    });
    console.log(`Created /etc/services/${name}.json`);
    if (options.now) service.start(name);
}

function disable(names: string[], now: boolean): void {
    eachUnit(names, (name) => {
        service.disable(name);
        console.log(`Disabled ${name}`);
        if (now) service.stop(name);
    });
}

/** The units whose logs `logs` shows: the one given, or every unit with a log. */
function logUnits(name: string | undefined): string[] {
    if (name !== undefined) {
        service.status(name);
        return [name];
    }
    return service.list().map((s) => s.name).filter((unit) => fs.existsSync(`${LOG_DIR}/${unit}.log`));
}

function logs(unit: string | undefined, count: number | undefined, follow: boolean): void {
    let names = unit === undefined ? [] : [unit];
    let units = logUnits(unit);
    let prefix = (unit: string) => (names.length === 0 ? `${unit}: ` : '');
    for (let unit of units) {
        for (let line of service.logs(unit, count)) console.log(prefix(unit) + line);
    }
    if (!follow) return;

    // Follow: print what is appended (a log that shrank was rotated: read it from the start). Ends with Ctrl+C.
    let sizes = new Map<string, number>();
    let sizeOf = (file: string) => fs.statSync(file, { throwIfNoEntry: false })?.size ?? 0;
    for (let unit of units) sizes.set(unit, sizeOf(`${LOG_DIR}/${unit}.log`));
    let partial = new Map<string, string>();
    setInterval(() => {
        for (let unit of names.length === 0 ? logUnits(undefined) : units) {
            let file = `${LOG_DIR}/${unit}.log`;
            let size = sizeOf(file);
            let from = sizes.get(unit) ?? 0;
            if (size < from) from = 0;
            sizes.set(unit, size);
            if (size === from) continue;
            let text = (partial.get(unit) ?? '') + (fs.readFileSync(file, 'utf8') as string).slice(from);
            let lines = text.split('\n');
            partial.set(unit, lines.pop()!);
            for (let line of lines) console.log(prefix(unit) + line);
        }
    }, 250);
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let sub = args.subcommand;
    if (sub === undefined) return command.fail('missing command (see systemctl --help)');
    let positionals: Record<string, any> = sub.args.positionals;
    try {
        switch (sub.name) {
            case 'list':
            case 'list-units':
                list();
                break;
            case 'status':
                status(positionals.unit);
                break;
            case 'start':
                eachUnit(positionals.unit, (name) => service.start(name));
                break;
            case 'stop':
                eachUnit(positionals.unit, (name) => service.stop(name));
                break;
            case 'restart':
                eachUnit(positionals.unit, (name) => service.restart(name));
                break;
            case 'reload':
                eachUnit(positionals.unit, (name) => service.reload(name));
                break;
            case 'enable': {
                // Everything after `--` is the program's arguments.
                let at = argv.indexOf('--');
                let programArgs = at < 0 ? [] : argv.slice(at + 1);
                let given: string[] = positionals.unit;
                let options = sub.args.values as Record<string, any>;
                enable({
                    name: options.name, restart: options.restart, after: options.after, now: options.now,
                    rest: given.slice(0, given.length - programArgs.length), programArgs,
                });
                break;
            }
            case 'disable':
                disable(positionals.unit, (sub.args.values as Record<string, any>).now);
                break;
            case 'logs': {
                let options = sub.args.values as Record<string, any>;
                logs(positionals.unit, options.lines, options.follow);
                break;
            }
        }
    } catch (error: any) {
        if (error instanceof UsageError) command.fail(error.message);
        fail(error?.message ?? String(error));
    }
}
