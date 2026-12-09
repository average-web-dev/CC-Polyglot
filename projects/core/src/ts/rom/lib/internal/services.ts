// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/services.ts — the service manager (#68): boot-time and background programs as systemd-like
// services. The public side is the `service` module and `systemctl`.
//
// Units are JSON files: system units in /rom/services/<name>.json, own units in /etc/services/<name>.json (an /etc unit
// with a ROM unit's name overrides it field by field, so `{ "enabled": true }` enables a ROM unit). They are read
// afresh whenever they are needed, so editing a file by hand works too.
//
// A service is a job (/rom/lib/internal/tty) in a session of its own without a controlling TTY: its stdin is empty,
// its stdout and stderr are appended to /var/log/<name>.log (rotated to <name>.log.1 beyond LOG_LIMIT bytes). All
// service work runs in the manager (see below).
//
// - boot(): start the enabled units in dependency order (`requires` pulls a unit in, `after` only orders); a unit
//   whose dependencies are `type: 'notify'` waits until they call service.ready() (at most `startTimeout` seconds).
//   A failing unit is reported and skipped: it never blocks the boot.
// - restart policy: 'no' (default), 'on-failure' (an exit code other than 0, or a signal it did not ask for), 'always';
//   the delay starts at `restartDelay` seconds and doubles up to MAX_DELAY; after `restartLimit` restarts in a row
//   (counted afresh after a run of RESET_AFTER ms) the unit has failed for good.
// - stop: SIGTERM to the service's process group (its handlers run: process.on('SIGTERM'), service.on('stop')), then
//   SIGKILL after `stopTimeout` seconds; its whole process tree ends with it.

import fs from 'fs';
import loop from 'internal/loop';
import events from 'internal/events';
import parallel from 'parallel';
import { unwrap } from 'async';
import * as jobs from '/rom/lib/internal/tty';
import { emptyInput, FileWriteStream } from '/rom/lib/internal/stream';
import { resolveProgram } from '/rom/lib/internal/path';
import { Dir } from '/rom/lib/internal/constants';
import { GRAAL } from '/rom/lib/internal/engine';
import kernel from 'internal/kernel';

export const ROM_UNITS = '/rom/services';
export const ETC_UNITS = `${Dir.ETC}/services`;
export const LOG_DIR = '/var/log';
/** A log is rotated (to <name>.log.1) when it grows beyond this many bytes. */
export const LOG_LIMIT = 32 * 1024;
/** The longest delay between restarts, in seconds. */
const MAX_DELAY = 60;
/** A run at least this long (ms) counts the restarts afresh. */
const RESET_AFTER = 10_000;

const NAME = /^[A-Za-z0-9_.@-]+$/;
const RESTART_POLICIES = ['no', 'on-failure', 'always'] as const;
const TYPES = ['simple', 'notify'] as const;

/** Where a unit's file is: a system unit, or an own one (or an override of a system unit). */
type Source = 'rom' | 'etc';

/** A unit as loaded: its fields with the defaults filled in. */
export interface LoadedUnit extends Required<Omit<ServiceUnit, 'description' | 'cwd' | 'env' | 'exec'>> {
    name: string;
    exec: string[];
    description: string;
    cwd: string;
    env: Record<string, string>;
    /** The file it came from (the /etc one for an override). */
    path: string;
    source: Source;
}

class UnitError extends Error {
    constructor(name: string, message: string) {
        super(`unit ${name}: ${message}`);
    }
}

function stringArray(name: string, field: string, value: unknown): string[] {
    if (!Array.isArray(value) || value.some((item) => typeof item !== 'string')) {
        throw new UnitError(name, `${field} must be an array of strings`);
    }
    return value as string[];
}

/** Check a unit's fields and fill in the defaults. */
export function normalize(name: string, raw: unknown, path: string, source: Source): LoadedUnit {
    if (!NAME.test(name)) throw new UnitError(name, 'invalid name (letters, digits, _ . @ - only)');
    if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) throw new UnitError(name, 'must be an object');
    let unit = raw as Record<string, unknown>;
    let exec = typeof unit.exec === 'string' ? unit.exec.split(/\s+/).filter((s) => s !== '')
        : stringArray(name, 'exec', unit.exec ?? []);
    if (exec.length === 0) throw new UnitError(name, 'exec must name a program');
    let optional = <T>(field: string, check: (value: unknown) => boolean, fallback: T, what: string): T => {
        let value = unit[field];
        if (value === undefined) return fallback;
        if (!check(value)) throw new UnitError(name, `${field} must be ${what}`);
        return value as T;
    };
    let isNumber = (min: number) => (v: unknown) => typeof v === 'number' && isFinite(v) && v >= min;
    let env = optional<Record<string, string>>('env', (v) => v !== null && typeof v === 'object' && !Array.isArray(v)
        && Object.values(v as object).every((s) => typeof s === 'string'), {}, 'an object of strings');
    return {
        name, path, source, exec, env,
        description: optional('description', (v) => typeof v === 'string', '', 'a string'),
        cwd: optional('cwd', (v) => typeof v === 'string' && v.startsWith('/'), '/', 'an absolute path'),
        restart: optional('restart', (v) => (RESTART_POLICIES as readonly unknown[]).includes(v), 'no',
            "'no', 'on-failure' or 'always'"),
        restartDelay: optional('restartDelay', isNumber(0), 1, 'a number ≥ 0'),
        restartLimit: optional('restartLimit', (v) => Number.isInteger(v) && (v as number) >= 0, 5, 'an integer ≥ 0'),
        after: unit.after === undefined ? [] : stringArray(name, 'after', unit.after),
        requires: unit.requires === undefined ? [] : stringArray(name, 'requires', unit.requires),
        type: optional('type', (v) => (TYPES as readonly unknown[]).includes(v), 'simple', "'simple' or 'notify'"),
        enabled: optional('enabled', (v) => typeof v === 'boolean', false, 'a boolean'),
        startTimeout: optional('startTimeout', isNumber(0), 5, 'a number ≥ 0'),
        stopTimeout: optional('stopTimeout', isNumber(0), 5, 'a number ≥ 0'),
    };
}

function readJson(path: string): unknown {
    return JSON.parse(fs.readFileSync(path, 'utf8') as string);
}

function unitFiles(dir: string): string[] {
    try {
        return (fs.readdirSync(dir) as string[]).filter((file) => file.endsWith('.json')).sort();
    } catch {
        return [];
    }
}

/** Every unit, by name; units whose file is broken are in `errors` instead. */
export function loadUnits(): { units: Map<string, LoadedUnit>; errors: Map<string, Error> } {
    let raw = new Map<string, { value: Record<string, unknown>; path: string; source: Source }>();
    let errors = new Map<string, Error>();
    for (let [dir, source] of [[ROM_UNITS, 'rom'], [ETC_UNITS, 'etc']] as const) {
        for (let file of unitFiles(dir)) {
            let name = file.slice(0, -'.json'.length);
            let path = dir + '/' + file;
            try {
                let value = readJson(path);
                if (value === null || typeof value !== 'object' || Array.isArray(value)) {
                    throw new UnitError(name, 'must be an object');
                }
                let base = raw.get(name);
                // An /etc unit overrides the ROM's field by field.
                raw.set(name, { value: { ...base?.value, ...value as Record<string, unknown> }, path, source });
            } catch (error: unknown) {
                errors.set(name, error instanceof SyntaxError ? new UnitError(name, error.message) : error as Error);
            }
        }
    }
    let units = new Map<string, LoadedUnit>();
    for (let [name, { value, path, source }] of raw) {
        if (errors.has(name)) continue;
        try {
            units.set(name, normalize(name, value, path, source));
        } catch (error: unknown) {
            errors.set(name, error as Error);
        }
    }
    return { units, errors };
}

function loadUnit(name: string): LoadedUnit {
    let { units, errors } = loadUnits();
    let error = errors.get(name);
    if (error !== undefined) throw error;
    let unit = units.get(name);
    if (unit === undefined) throw notFound(name);
    return unit;
}

function notFound(name: string): Error {
    let error = new Error(`Unit ${name} not found`);
    (error as any).code = 'ENOENT';
    return error;
}

// ── State ────────────────────────────────────────────────────────────────────────

interface Service {
    name: string;
    state: ServiceStateName;
    job: jobs.Job | null;
    since: number | null;
    restarts: number;
    exitCode: number | null;
    signal: SignalName | null;
    /** Set by stop(): the end is expected, no restart. */
    stopping: boolean;
    /** A pending restart. */
    restartTimer: ReturnType<typeof setTimeout> | undefined;
    /** Called when it becomes ready or stops trying. */
    waiters: (() => void)[];
    /** The log of the current run. */
    log: FileWriteStream | null;
}

const services = new Map<string, Service>();

function serviceOf(name: string): Service {
    let service = services.get(name);
    if (service === undefined) {
        service = {
            name, state: 'inactive', job: null, since: null, restarts: 0, exitCode: null, signal: null,
            stopping: false, restartTimer: undefined, waiters: [], log: null,
        };
        services.set(name, service);
    }
    return service;
}

function setState(service: Service, state: ServiceStateName): void {
    if (service.state === state) return;
    service.state = state;
    if (state !== 'starting' && state !== 'stopping') {
        let waiters = service.waiters;
        service.waiters = [];
        for (let waiter of waiters) waiter();
    }
    try {
        events.emit('service_state', service.name, state);
    } catch {
        // A listener's error is the listener's problem.
    }
}

/** Append a line about the service's lifecycle to its log. */
function note(service: Service, message: string): void {
    try {
        let log = service.log ?? openLog(service.name);
        log.write(`== ${new Date().toISOString()} ${message}\n`);
    } catch {
        // No log (read-only or full disk): the service still runs.
    }
}

export function logPath(name: string): string {
    return `${LOG_DIR}/${name}.log`;
}

function openLog(name: string): FileWriteStream {
    fs.mkdirSync(LOG_DIR, { recursive: true });
    return new FileWriteStream(logPath(name), { flags: 'a', maxSize: LOG_LIMIT });
}

// ── The manager ──────────────────────────────────────────────────────────────────
// Rhino: the manager is a thread of the root (the OS), so the services do not belong to whichever program asked to start
// them; programs hand it requests with internal/loop.post and wait for the answer. GraalJS (Phase 18.5): the manager
// runs in the root process (pid 0), and the requests of other processes are kernel messages (`{ service: { id, op,
// name } }`, answered with `{ serviceReply: id, ok, value | error }`). Either way the work itself is async: it waits
// for services with promises, never in a nested event loop.

/** The context of the manager's thread (Rhino, see internal/loop.post). */
const MANAGER = Object.freeze({ manager: 'services' });
let started = false;

/** How many immediates a request waits for a manager started just now. */
const START_ATTEMPTS = 10;

/** What a process asks the manager. */
type Op = 'start' | 'stop' | 'restart' | 'reload' | 'ready' | 'status' | 'list';

interface Reply {
    serviceReply: number;
    ok: boolean;
    value?: unknown;
    error?: { message: string; code?: unknown };
}

/** Start the manager unless it runs (root only: init at boot; without the OS a test's root code). */
export function startManager(): void {
    if (started) return;
    if (GRAAL) {
        if (kernel.pid() !== 0) throw new Error('The service manager runs in the root process');
        events.on('cc:message', serve);
        started = true;
        return;
    }
    // A thread of the root thread: it and the services outlive whoever asked first. Only the root process may start it
    // (postRoot checks): init does at boot; without the OS (tests) the root's own code has to ask first.
    try {
        loop.postRoot(() => {
            parallel.spawn(() => {
                loop.setContext(MANAGER);
                // The manager lives as long as the computer: its work comes through internal/loop.post.
                unwrap(new Promise<void>(() => { /* never settles */ }));
            });
        });
    } catch (error: unknown) {
        if ((error as { code?: unknown } | null)?.code !== 'EPERM') throw error;
        throw new Error('The service manager is not running');
    }
    started = true;
}

/** Run `fn` in the manager's thread (Rhino); the promise settles with its result. */
export function request<T>(fn: () => T | Promise<T>): Promise<T> {
    startManager();
    if (loop.context() === MANAGER) {
        try {
            return Promise.resolve(fn());
        } catch (error: unknown) {
            return Promise.reject(error);
        }
    }
    return new Promise<T>((resolve, reject) => {
        let posted = () => loop.post(MANAGER, () => {
            try {
                resolve(fn());
            } catch (error: unknown) {
                reject(error);
            }
        });
        // A manager started just now runs once the caller yields.
        let attempts = 0;
        let attempt = () => {
            if (posted()) return;
            if (++attempts > START_ATTEMPTS) reject(new Error('The service manager is not running'));
            else setImmediate(attempt);
        };
        attempt();
    });
}

/** Run `fn` in the manager's thread and wait for its result (blocking, Rhino). */
export function call<T>(fn: () => T | Promise<T>): T {
    return unwrap(request(fn)) as T;
}

/** What the manager does for a request of the process `from`. */
async function perform(op: Op, name: string | undefined, from: number): Promise<unknown> {
    switch (op) {
        case 'start': {
            let { units } = loadUnits();
            let unit = loadUnit(name!);
            let service = serviceOf(name!);
            if (!isActive(service)) service.restarts = 0;
            await startUnit(unit, units);
            return undefined;
        }
        case 'stop':
            await stopService(serviceOf(name!), loadUnit(name!));
            return undefined;
        case 'restart': {
            let unit = loadUnit(name!);
            let service = serviceOf(name!);
            await stopService(service, unit);
            service.restarts = 0;
            await startUnit(unit, loadUnits().units);
            return undefined;
        }
        case 'reload': {
            loadUnit(name!);
            let job = serviceOf(name!).job;
            if (job === null) throw new Error(`${name} is not running`);
            if (!kernel.catches(job.id, 'SIGHUP')) throw new Error(`${name} does not support reload`);
            note(serviceOf(name!), 'reloading (SIGHUP)');
            jobs.kill(job, 'SIGHUP');
            return undefined;
        }
        case 'ready': {
            let service = serviceOf(name!);
            if (service.job?.id === from && service.state === 'starting') {
                note(service, 'ready');
                setState(service, 'running');
            }
            return undefined;
        }
        case 'status':
            return statusOf(loadUnit(name!));
        case 'list':
            return [...loadUnits().units.values()].map(statusOf);
    }
}

/** GraalJS, the root: answer the requests other processes sent. */
function serve(): void {
    let message: { from: number; data: unknown } | null;
    while ((message = kernel.tryReceive()) !== null) {
        let request = (message.data as { service?: { id?: number; op: Op; name?: string } } | null)?.service;
        if (request === undefined || request === null) continue;
        let from = message.from;
        let id = request.id;
        let answer = (reply: Omit<Reply, 'serviceReply'>) => {
            if (id === undefined) return;
            try {
                kernel.send(from, { serviceReply: id, ...reply });
            } catch {
                // It ended meanwhile: nobody waits.
            }
        };
        perform(request.op, request.name, from).then((value) => answer({ ok: true, value }), (error: unknown) => {
            answer({ ok: false, error: { message: String((error as Error)?.message ?? error), code: (error as { code?: unknown })?.code } });
        });
    }
}

let nextRequest = 1;
/** GraalJS, another process: replies that arrived, and the requests waiting for one. */
const replies = new Map<number, Reply>();
const waiting = new Map<number, (reply: Reply) => void>();
let listening = false;

function route(message: { from: number; data: unknown } | null): void {
    let reply = message?.data as Reply | null | undefined;
    if (message === null || message.from !== 0 || typeof reply?.serviceReply !== 'number') return;
    let fn = waiting.get(reply.serviceReply);
    if (fn === undefined) {
        replies.set(reply.serviceReply, reply);
        return;
    }
    waiting.delete(reply.serviceReply);
    fn(reply);
}

function replyValue(reply: Reply): unknown {
    if (reply.ok) return reply.value;
    let error = new Error(reply.error?.message ?? 'The service manager failed');
    if (reply.error?.code !== undefined) (error as Error & { code: unknown }).code = reply.error.code;
    throw error;
}

/** Ask the manager and wait for its answer (blocking). */
function invoke(op: Op, name?: string): unknown {
    if (!GRAAL) {
        let from = jobs.current().id;
        return call(() => perform(op, name, from));
    }
    if (kernel.pid() === 0) {
        throw new Error(`service.${op}() would block the root process on GraalJS: use service/promises`);
    }
    let id = nextRequest++;
    kernel.send(0, { service: { id, op, name } });
    while (!replies.has(id)) route(kernel.receive());
    let reply = replies.get(id)!;
    replies.delete(id);
    return replyValue(reply);
}

/** Ask the manager; the promise of its answer. */
export function requestOp(op: Op, name?: string): Promise<unknown> {
    if (!GRAAL) {
        let from = jobs.current().id;
        return request(() => perform(op, name, from));
    }
    if (kernel.pid() === 0) {
        startManager();
        return perform(op, name, 0);
    }
    if (!listening) {
        listening = true;
        events.on('cc:message', () => {
            let message: { from: number; data: unknown } | null;
            while ((message = kernel.tryReceive()) !== null) route(message);
        });
    }
    return new Promise<unknown>((resolve, reject) => {
        let id = nextRequest++;
        // The process waits for the answer, as for any pending operation.
        let handle = loop.handle();
        waiting.set(id, (reply) => {
            loop.handleClose(handle);
            try {
                resolve(replyValue(reply));
            } catch (error: unknown) {
                reject(error);
            }
        });
        kernel.send(0, { service: { id, op, name } });
    });
}

/** Wait until `done()` or `ms` milliseconds passed; `watch` registers the wake-up. */
async function waitUntil(done: () => boolean, ms: number, watch: (wake: () => void) => void): Promise<void> {
    let deadline = Date.now() + ms;
    while (!done() && Date.now() < deadline) {
        await new Promise<void>((resolve) => {
            let timer = setTimeout(resolve, Math.max(1, deadline - Date.now()));
            watch(() => {
                clearTimeout(timer);
                resolve();
            });
        });
    }
}

/** The promise of `job`'s end. */
function ended(job: jobs.Job): Promise<void> {
    return new Promise<void>((resolve) => jobs.whenEnded(job, () => resolve()));
}

// ── Starting and stopping (in the manager) ───────────────────────────────────────

function isActive(service: Service): boolean {
    return service.job !== null;
}

function isUp(service: Service): boolean {
    return service.state === 'running';
}

/** Start `unit` (and what it requires): rejects if it cannot be started. */
async function startUnit(unit: LoadedUnit, units: Map<string, LoadedUnit>, chain: string[] = []): Promise<void> {
    let service = serviceOf(unit.name);
    if (isActive(service)) return;
    if (chain.indexOf(unit.name) >= 0) throw new Error(`Dependency cycle: ${[...chain, unit.name].join(' → ')}`);
    for (let dependency of unit.requires) {
        let required = units.get(dependency);
        if (required === undefined) throw new Error(`${unit.name} requires ${dependency}, which does not exist`);
        await startUnit(required, units, [...chain, unit.name]);
        await waitReady(serviceOf(dependency), required);
        if (!isUp(serviceOf(dependency))) throw new Error(`${unit.name} requires ${dependency}, which failed`);
    }
    for (let dependency of unit.after) {
        let other = units.get(dependency);
        if (other !== undefined) await waitReady(serviceOf(dependency), other);
    }
    // Started meanwhile (by a request that came while this one waited).
    if (isActive(service)) return;
    if (service.restartTimer !== undefined) clearTimeout(service.restartTimer);
    service.restartTimer = undefined;
    spawnService(service, unit);
    if (unit.type === 'notify') {
        await waitReady(service, unit);
        if (service.state === 'starting') {
            note(service, `did not call service.ready() within ${unit.startTimeout} s`);
            await stopService(service, unit, 'SIGKILL');
            setState(service, 'failed');
            throw new Error(`${unit.name} did not become ready within ${unit.startTimeout} s`);
        }
        if (!isUp(service)) throw new Error(`${unit.name} failed while starting`);
    }
}

/** Wait until a starting service is up or gave up (at most its start timeout). */
async function waitReady(service: Service, unit: LoadedUnit): Promise<void> {
    if (service.state !== 'starting') return;
    await waitUntil(() => service.state !== 'starting', unit.startTimeout * 1000, (wake) => service.waiters.push(wake));
}

function spawnService(service: Service, unit: LoadedUnit): void {
    let [program, ...args] = unit.exec;
    let resolved: string;
    try {
        resolved = resolveProgram(program, unit.cwd);
    } catch (error: unknown) {
        service.exitCode = null;
        note(service, `cannot start: ${(error as Error).message}`);
        setState(service, 'failed');
        throw error;
    }
    let log = service.log = openLog(service.name);
    let job = jobs.createJob({ stdin: emptyInput(), stdout: log, stderr: log },
        ['bash', '/' + resolved.replace(/^\/+/, ''), ...args], unit.cwd, { session: { tty: null }, env: unit.env });
    job.service = unit.name;
    service.job = job;
    service.stopping = false;
    service.since = Date.now();
    service.exitCode = null;
    service.signal = null;
    jobs.start(job, resolved, args);
    note(service, `started (pid ${job.id})`);
    setState(service, unit.type === 'notify' ? 'starting' : 'running');
    // GraalJS: the kernel reports the end to the root (this process); Rhino: a thread of the manager waits for it.
    if (GRAAL) jobs.whenEnded(job, (result) => exited(service, job, result));
    else parallel.spawn(() => exited(service, job, jobs.wait(job)!));
}

/** The service's job ended: decide whether to restart it. */
function exited(service: Service, job: jobs.Job, result: jobs.JobResult): void {
    if (service.job !== job) return;
    service.job = null;
    service.exitCode = result.signal === undefined ? result.code : null;
    service.signal = result.signal ?? null;
    let ran = Date.now() - (service.since ?? Date.now());
    note(service, result.signal !== undefined ? `killed by ${result.signal}` : `exited with code ${result.code}`);
    service.log = null;
    if (service.stopping) {
        service.stopping = false;
        setState(service, 'inactive');
        return;
    }
    let unit: LoadedUnit;
    try {
        unit = loadUnit(service.name);
    } catch {
        setState(service, result.code === 0 ? 'inactive' : 'failed');
        return;
    }
    let failed = result.code !== 0;
    if (unit.restart === 'always' || (unit.restart === 'on-failure' && failed)) {
        if (ran >= RESET_AFTER) service.restarts = 0;
        if (service.restarts >= unit.restartLimit) {
            note(service, `gave up after ${service.restarts} restarts`);
            setState(service, 'failed');
            return;
        }
        service.restarts++;
        let delay = Math.min(MAX_DELAY, unit.restartDelay * 2 ** (service.restarts - 1));
        note(service, `restarting in ${delay} s (restart ${service.restarts} of ${unit.restartLimit})`);
        setState(service, 'restarting');
        service.restartTimer = setTimeout(() => {
            service.restartTimer = undefined;
            if (service.state !== 'restarting') return;
            let restart = (error: unknown) => {
                note(service, `restart failed: ${(error as Error).message}`);
                if (!isActive(service)) setState(service, 'failed');
            };
            try {
                startUnit(loadUnit(service.name), loadUnits().units).then(undefined, restart);
            } catch (error: unknown) {
                restart(error);
            }
        }, delay * 1000);
        return;
    }
    setState(service, failed ? 'failed' : 'inactive');
}

/** Stop a running service: `signal` (SIGTERM) to its process group, SIGKILL after its stop timeout. */
async function stopService(service: Service, unit: LoadedUnit | null, signal: SignalName = 'SIGTERM'): Promise<void> {
    if (service.restartTimer !== undefined) {
        clearTimeout(service.restartTimer);
        service.restartTimer = undefined;
    }
    let job = service.job;
    if (job === null) {
        if (service.state === 'restarting') setState(service, 'inactive');
        return;
    }
    service.stopping = true;
    setState(service, 'stopping');
    note(service, `stopping (${signal})`);
    jobs.killGroup(job.pgid, signal);
    // A stopped service could not run its handlers.
    if (signal !== 'SIGKILL') jobs.killGroup(job.pgid, 'SIGCONT');
    let timeout = (unit?.stopTimeout ?? 5) * 1000;
    await waitUntil(() => job.result !== undefined, timeout, (wake) => job.watchers.push(wake));
    if (job.result === undefined) {
        note(service, `did not stop within ${timeout / 1000} s, killing it`);
        jobs.killGroup(job.pgid, 'SIGKILL');
        await ended(job);
    }
    // The watcher records the end; make sure the state is right even before it ran.
    if (service.job === job) exited(service, job, job.result!);
}

// ── The requests ─────────────────────────────────────────────────────────────────

/** A snapshot of a service, for `service.status()`. */
function statusOf(unit: LoadedUnit): ServiceStatus {
    let service = services.get(unit.name);
    let { path, source, ...fields } = unit;
    return Object.freeze({
        name: unit.name,
        description: unit.description,
        enabled: unit.enabled,
        state: service?.state ?? 'inactive',
        pid: service?.job?.id ?? null,
        since: service?.since ?? null,
        restarts: service?.restarts ?? 0,
        exitCode: service?.exitCode ?? null,
        signal: service?.signal ?? null,
        path, source,
        unit: Object.freeze({ ...fields }),
    });
}

/** Whether the services' state is another process's (GraalJS: the root's). */
function remote(): boolean {
    return GRAAL && kernel.pid() !== 0;
}

export function list(): ServiceStatus[] {
    if (remote()) return invoke('list') as ServiceStatus[];
    let { units } = loadUnits();
    return [...units.values()].map(statusOf);
}

export function status(name: string): ServiceStatus {
    if (remote()) return invoke('status', name) as ServiceStatus;
    return statusOf(loadUnit(name));
}

/** Units that do not load, with why (systemctl list shows them). */
export function brokenUnits(): Map<string, Error> {
    return loadUnits().errors;
}

export function start(name: string): void {
    invoke('start', name);
}

export function stop(name: string): void {
    invoke('stop', name);
}

export function restart(name: string): void {
    invoke('restart', name);
}

export function reload(name: string): void {
    invoke('reload', name);
}

/** Write `/etc/services/<name>.json`. */
function writeUnit(name: string, value: object): void {
    fs.mkdirSync(ETC_UNITS, { recursive: true });
    fs.writeFileSync(`${ETC_UNITS}/${name}.json`, JSON.stringify(value, null, 2) + '\n');
}

function readEtc(name: string): Record<string, unknown> {
    let path = `${ETC_UNITS}/${name}.json`;
    return fs.existsSync(path) ? readJson(path) as Record<string, unknown> : {};
}

function setEnabled(name: string, enabled: boolean): void {
    loadUnit(name);
    writeUnit(name, { ...readEtc(name), enabled });
}

export function enable(name: string): void {
    setEnabled(name, true);
}

export function disable(name: string): void {
    setEnabled(name, false);
}

/** Write a unit to /etc/services (enabled unless it says otherwise); returns its name. */
export function register(unit: ServiceUnit & { name: string }): string {
    if (unit === null || typeof unit !== 'object') throw new TypeError('The "unit" argument must be an object');
    let { name, ...fields } = unit as ServiceUnit & { name: unknown };
    if (typeof name !== 'string') throw new TypeError('The "unit.name" property must be a string');
    let value = { enabled: true, ...fields };
    normalize(name, value, `${ETC_UNITS}/${name}.json`, 'etc');
    writeUnit(name, value);
    return name;
}

/** Stop a unit and delete its /etc file (an override of a ROM unit goes, the ROM unit stays). */
export function unregister(name: string): void {
    let path = `${ETC_UNITS}/${name}.json`;
    if (!fs.existsSync(path)) {
        if (loadUnits().units.has(name)) throw new Error(`${name} is a system unit and cannot be unregistered`);
        throw notFound(name);
    }
    if (remote() || services.get(name)?.job) stop(name);
    fs.rmSync(path);
    if (!loadUnits().units.has(name)) services.delete(name);
}

/** The last `lines` lines of a service's log (all with `lines` undefined). */
export function logs(name: string, lines?: number): string[] {
    let text = '';
    for (let path of [logPath(name) + '.1', logPath(name)]) {
        if (fs.existsSync(path)) text += fs.readFileSync(path, 'utf8') as string;
    }
    let all = text === '' ? [] : text.replace(/\n$/, '').split('\n');
    return lines === undefined ? all : all.slice(Math.max(0, all.length - lines));
}

/** The service the calling program runs as, or undefined. */
export function currentService(): string | undefined {
    return jobs.current().service;
}

/**
 * service.ready(): the calling service is up (for units of type 'notify', which others wait for). It does not block,
 * so it works in async code too.
 */
export function ready(): void {
    let name = currentService();
    if (name === undefined) return;
    if (GRAAL) {
        // A message to the root, which needs no answer.
        if (kernel.pid() !== 0) kernel.send(0, { service: { op: 'ready', name } });
        return;
    }
    let from = jobs.current().id;
    request(() => perform('ready', name, from)).catch(() => { /* the manager is gone: nobody waits */ });
}

// ── Boot ─────────────────────────────────────────────────────────────────────────

/** The units, each after the units it is `after` or `requires` (a cycle is left to startUnit to report). */
function dependencyOrder(units: Map<string, LoadedUnit>): LoadedUnit[] {
    let order: LoadedUnit[] = [];
    let seen = new Set<string>();
    let visit = (unit: LoadedUnit) => {
        if (seen.has(unit.name)) return;
        seen.add(unit.name);
        for (let name of [...unit.requires, ...unit.after]) {
            let dependency = units.get(name);
            if (dependency !== undefined) visit(dependency);
        }
        order.push(unit);
    };
    for (let name of [...units.keys()].sort()) visit(units.get(name)!);
    return order;
}

/** How boot() reports: one line per unit. */
export type BootLog = (level: 'ok' | 'fail', message: string) => void;

/** Start every enabled unit, dependencies first; the promise of how many run. Never rejects for a unit. */
export async function bootAsync(log: BootLog): Promise<number> {
    let { units, errors } = loadUnits();
    for (let [name, error] of errors) log('fail', `Unit ${name}: ${error.message}`);
    let running = 0;
    for (let unit of dependencyOrder(units)) {
        if (!unit.enabled || isActive(serviceOf(unit.name))) continue;
        try {
            await startUnit(unit, units);
            running++;
            log('ok', `Started ${unit.name}${unit.description === '' ? '' : ' - ' + unit.description}`);
        } catch (error: unknown) {
            log('fail', `Failed to start ${unit.name}: ${(error as Error).message}`);
        }
    }
    return running;
}

/**
 * Start every enabled unit, dependencies first; returns how many run. Never throws for a unit. Blocks (Rhino); on
 * GraalJS the root (init) uses bootAsync.
 */
export function boot(log: BootLog): number {
    if (GRAAL) throw new Error('services.boot() would block the root process on GraalJS: use bootAsync');
    startManager();
    return call(() => bootAsync(log));
}
