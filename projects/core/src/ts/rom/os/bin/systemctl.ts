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
import { resolveProgram } from '/rom/lib/internal/path';
import { LOG_DIR } from '/rom/lib/internal/services';

const USAGE = `Usage: systemctl list
       systemctl status <unit>
       systemctl start|stop|restart|reload <unit>...
       systemctl enable <unit>... [--now]
       systemctl enable <program> [--name=<unit>] [--restart=no|on-failure|always] [--after=<unit>] [--now] [-- args...]
       systemctl disable <unit>... [--now]
       systemctl logs [-f] [-n <lines>] [unit]`;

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

/** systemctl enable's options; `rest` are the units (or the program), `programArgs` what follows `--`. */
interface EnableOptions {
    name?: string;
    restart?: 'no' | 'on-failure' | 'always';
    after: string[];
    now: boolean;
    rest: string[];
    programArgs: string[];
}

function parseEnable(args: string[]): EnableOptions {
    let options: EnableOptions = { after: [], now: false, rest: [], programArgs: [] };
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        if (arg === '--') {
            options.programArgs = args.slice(i + 1);
            break;
        }
        let match = /^--(name|restart|after)(?:=(.*))?$/.exec(arg);
        if (match !== null) {
            let value = match[2] ?? args[++i];
            if (value === undefined) throw new UsageError(`--${match[1]} needs a value`);
            if (match[1] === 'name') options.name = value;
            else if (match[1] === 'after') options.after.push(value);
            else if (value === 'no' || value === 'on-failure' || value === 'always') options.restart = value;
            else throw new UsageError(`--restart: '${value}' is not one of no, on-failure, always`);
        } else if (arg === '--now') {
            options.now = true;
        } else if (arg.startsWith('-')) {
            throw new UsageError(`unknown option ${arg}`);
        } else {
            options.rest.push(arg);
        }
    }
    return options;
}

function isUnit(name: string): boolean {
    try {
        service.status(name);
        return true;
    } catch {
        return false;
    }
}

function enable(args: string[]): void {
    let options = parseEnable(args);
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

function disable(args: string[]): void {
    let now = args.includes('--now');
    let units = args.filter((arg) => arg !== '--now');
    let unknown = units.find((arg) => arg.startsWith('-'));
    if (unknown !== undefined) throw new UsageError(`unknown option ${unknown}`);
    eachUnit(units, (name) => {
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

function logs(args: string[]): void {
    let follow = false;
    let count: number | undefined;
    let names: string[] = [];
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        if (arg === '-f' || arg === '--follow') follow = true;
        else if (arg === '-n' || arg === '--lines') {
            count = Number(args[++i]);
            if (!Number.isInteger(count) || count < 0) throw new UsageError(`${arg} needs a number of lines`);
        } else if (arg.startsWith('-')) throw new UsageError(`unknown option ${arg}`);
        else names.push(arg);
    }
    if (names.length > 1) throw new UsageError('logs takes at most one unit');
    let units = logUnits(names[0]);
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

export function main(args: string[]): void {
    let [command, ...rest] = args;
    try {
        switch (command) {
            case 'list':
            case 'list-units':
                list();
                break;
            case 'status':
                if (rest.length !== 1) throw new UsageError('status takes one unit');
                status(rest[0]);
                break;
            case 'start':
                eachUnit(rest, (name) => service.start(name));
                break;
            case 'stop':
                eachUnit(rest, (name) => service.stop(name));
                break;
            case 'restart':
                eachUnit(rest, (name) => service.restart(name));
                break;
            case 'reload':
                eachUnit(rest, (name) => service.reload(name));
                break;
            case 'enable':
                enable(rest);
                break;
            case 'disable':
                disable(rest);
                break;
            case 'logs':
                logs(rest);
                break;
            case undefined:
            case '-h':
            case '--help':
                console.log(USAGE);
                if (command === undefined) process.exitCode = 2;
                break;
            default:
                throw new UsageError(`unknown command '${command}'`);
        }
    } catch (error: any) {
        if (error instanceof UsageError) {
            console.error(`systemctl: ${error.message}`);
            console.error(USAGE);
            process.exitCode = 2;
        } else {
            fail(error?.message ?? String(error));
        }
    }
}
