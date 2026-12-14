// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `service` — programs as systemd-like services (ROM module /rom/lib/service, #68); `systemctl` is its command line.

/**
 * A service unit: `/rom/services/<name>.json` (system units) or `/etc/services/<name>.json` (own units; one with a
 * system unit's name overrides its fields).
 */
interface ServiceUnit {
    /** What the service is, for `systemctl status` / `list`. */
    description?: string;
    /** The program (a path, or a name on PATH) and its arguments; a string is split at spaces. */
    exec: string[] | string;
    /** The working directory (default '/'). */
    cwd?: string;
    /** Environment variables of the service (process.env), over the shared ones. */
    env?: Record<string, string>;
    /**
     * When it is started again after it ended: 'no' (the default), 'on-failure' (an exit code other than 0, or a
     * signal), 'always'.
     */
    restart?: "no" | "on-failure" | "always";
    /** Seconds before the first restart (default 1); the delay doubles with each restart in a row, up to 60. */
    restartDelay?: number;
    /** Give up (state 'failed') after this many restarts in a row (default 5); a run of 10 s counts afresh. */
    restartLimit?: number;
    /** Units this one starts after (once they are up, if they are starting). */
    after?: string[];
    /** Units this one needs: they are started first, and if they fail, this one does not start. */
    requires?: string[];
    /**
     * 'simple' (the default): up once started. 'notify': up once it calls service.ready() (units `after` it wait for
     * that), at most `startTimeout` seconds.
     */
    type?: "simple" | "notify";
    /** Started at boot (before the first shell). */
    enabled?: boolean;
    /**
     * The kinds of computer the service runs on (default: every kind). Elsewhere it is not started at boot, and
     * starting it fails.
     */
    devices?: ServiceDeviceKind[];
    /** Seconds a 'notify' unit (or a dependency) may take to become ready (default 5). */
    startTimeout?: number;
    /** Seconds between SIGTERM and SIGKILL when it is stopped (default 5). */
    stopTimeout?: number;
}

/** A kind of computer, for a unit's `devices`. */
type ServiceDeviceKind = "standard" | "turtle" | "pocket" | "command";

/** Where a service is in its life. */
type ServiceStateName = "inactive" | "starting" | "running" | "stopping" | "restarting" | "failed";

/** A snapshot of a service (service.status(), service.list()). */
interface ServiceStatus {
    readonly name: string;
    readonly description: string;
    readonly enabled: boolean;
    readonly state: ServiceStateName;
    /** The pid of its process while it runs, else null. */
    readonly pid: number | null;
    /** When its current (or last) run started, in milliseconds since the epoch; null if it never ran. */
    readonly since: number | null;
    /** Restarts in a row (after failures or exits, by its restart policy). */
    readonly restarts: number;
    /** The exit code of its last run, or null (still running, never ran, or a signal ended it). */
    readonly exitCode: number | null;
    /** The signal that ended its last run, or null. */
    readonly signal: SignalName | null;
    /** The unit's file (the /etc one for an override). */
    readonly path: string;
    readonly source: "rom" | "etc";
    /** The unit with its defaults filled in. */
    readonly unit: Readonly<Required<ServiceUnit>> & { readonly exec: readonly string[] };
}

interface ServiceModule {
    /** Write a unit to `/etc/services/<name>.json` (enabled unless it says `enabled: false`); returns the name. */
    register(unit: ServiceUnit & { name: string }): string;
    /** Stop a unit and delete its /etc file (system units cannot be unregistered). */
    unregister(name: string): void;
    /** Every unit (system and own) with its state. */
    list(): ServiceStatus[];
    /** One unit's state; throws ENOENT if there is none. */
    status(name: string): ServiceStatus;
    /** Start a unit (and the units it requires) now; returns once it runs (a 'notify' unit: once it is ready). */
    start(name: string): void;
    /** Stop a unit: SIGTERM to its process group, SIGKILL after its stop timeout; returns once it ended. */
    stop(name: string): void;
    restart(name: string): void;
    /** Send a running unit SIGHUP (its 'reload' listeners); throws if it has none. */
    reload(name: string): void;
    /** Start the unit at boot (writes `enabled` into its /etc file). */
    enable(name: string): void;
    disable(name: string): void;
    /** The last `lines` lines of the unit's log (`/var/log/<name>.log`), all without `lines`. */
    logs(name: string, lines?: number): string[];
    /** In a service of type 'notify': it is up now. Does not block. */
    ready(): void;
    /** The name of the service the calling program runs as, or undefined. */
    current(): string | undefined;
    /**
     * In a service: 'start' (soon after it started), 'stop' (SIGTERM: the listeners run — the service waits for the
     * promises they return — then it ends), 'reload' (SIGHUP, `systemctl reload`).
     */
    on(event: "start" | "stop" | "reload", listener: () => unknown): ServiceModule;
    off(event: "start" | "stop" | "reload", listener: () => unknown): ServiceModule;
}

/** `service/promises`: start / stop / restart / reload as promises (for async code), the rest as in `service`. */
interface ServicePromisesModule extends Omit<ServiceModule, "start" | "stop" | "restart" | "reload" | "on" | "off"> {
    start(name: string): Promise<void>;
    stop(name: string): Promise<void>;
    restart(name: string): Promise<void>;
    reload(name: string): Promise<void>;
}

declare function require(id: "service"): ServiceModule;
declare function require(id: "service/promises"): ServicePromisesModule;
declare module "service" { const service: ServiceModule; export = service; }
declare module "service/promises" { const service: ServicePromisesModule; export = service; }

interface CustomEventMap {
    /** A service changed its state (emitted by the service manager). */
    service_state: [name: string, state: ServiceStateName];
}
