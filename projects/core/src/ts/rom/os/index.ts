// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// /rom/os/index.ts — OS init layer ("kernel")
// Responsibilities: boot log, device detection, PATH setup, services, shell handoff.
// Everything after this (aliases, autorun, completion) is bash's or future layers' job.

import system from 'system';
import fs     from 'fs';
import * as env from '/rom/lib/env';
import util   from 'util';
import screen from 'screen';
import * as jobs from '/rom/lib/internal/tty';
import { spawn } from '/rom/lib/child_process';
import { CSI } from '/rom/lib/tty';
import * as devices from '/rom/lib/internal/devices';
import peripheral from 'peripheral';
import { DEFAULT_MANPATH, deviceKind, pathFor } from '/rom/lib/internal/path';
import * as services from '/rom/lib/internal/services';
import { hostname } from '/rom/lib/internal/hostname';
import * as netd from '/rom/lib/internal/netd';
import { BASH, CRAFTOS } from '/rom/lib/internal/constants';
import { consoleConfig } from '/rom/lib/internal/shell/settings';

// ── Kernel log ─────────────────────────────────────────────────────────────────
// Inspired by Linux dmesg / systemd service lines. The tag colours are ANSI styles, which process.stdout maps onto the
// terminal's colours (and ignores on monochrome terminals).

function klog(level: 'ok' | 'info' | 'fail', msg: string): void {
    const tag = level === 'ok'   ? util.styleText('greenBright', '[  OK  ]')
              : level === 'fail' ? util.styleText('red', '[ FAIL ]')
                                 : util.styleText('white', '[      ]');
    console.log(tag + ' ' + msg);
}

// ── Device detection ───────────────────────────────────────────────────────────

// ── Boot sequence ──────────────────────────────────────────────────────────────

klog('info', 'CC: Polyglot  kernel  v1.21.0');

const device = deviceKind();
klog('ok', `Computer ${system.getComputerID()} - ${device}`);

const label = system.getComputerLabel();
if (label) klog('info', `Label: ${label}`);

// Ctrl+C / Ctrl+Z become signals for the foreground process group of a TTY.
jobs.handleSignals();

// Programs are found on PATH, modules on require.paths (like Node's NODE_PATH): separate, so a program may share a
// module's name (the `redstone` program, the native `redstone` module).
// Programs of one kind of device live in /rom/bin/<device> and are on PATH only there (internal/path).
env.set('PATH', pathFor(device));
env.set('MANPATH', DEFAULT_MANPATH);
require.paths = ['/rom/lib'];
klog('ok', 'PATH: ' + env.get('PATH'));
klog('ok', 'Module paths: ' + require.paths.join(', '));

// Disks are mounted under /mnt (/mnt/disk, /mnt/disk2, …; `mount` moves them). The mounts exist without the
// directory, but it has to be there for `ls /` to show it.
try {
    fs.mkdirSync('/mnt', { recursive: true });
} catch (error: any) {
    klog('fail', 'Cannot create /mnt: ' + (error?.message ?? error));
}

try {
    let count = devices.start();
    klog('ok', `Devices: ${count} in /dev`);
} catch (error: any) {
    klog('fail', 'Cannot name the devices: ' + (error?.message ?? error));
}

// The terminal bell: a BEL a program writes plays a note on the first speaker, at most once per tick (the emit's
// listeners cannot call a device, so the note is played from a timer in the OS's thread).
let bellPending = false;
system.on('tty_bell', () => {
    if (bellPending) return;
    bellPending = true;
    setTimeout(() => {
        bellPending = false;
        let speaker = peripheral.find('speaker')[0];
        try {
            speaker?.playNote('bell', 1, 12);
        } catch {
            // Detached meanwhile, or too many notes this tick: no bell.
        }
    }, 0);
});

// The network: every computer answers echo requests and hostname queries (`ping`, `dns`).
try {
    netd.start();
    klog('ok', 'Network: ' + hostname());
} catch (error: any) {
    klog('fail', 'Cannot start the network: ' + (error?.message ?? error));
}

// Services (units in /rom/services and /etc/services; `systemctl`) start before the first shell. A unit that fails
// is reported and never holds up the boot.
// The root (this code) does not block: the shells start once the boot is done (handOff, below).
let booted: Promise<number> | null = null;
try {
    services.startManager();
    booted = services.bootAsync(klog);
} catch (error: any) {
    klog('fail', 'Cannot start the services: ' + (error?.message ?? error));
}

// ── Shells on the consoles ──────────────────────────────────────────────────────
// A shell runs on every console that is shown and not used by a program, like getty: on the first console at boot,
// on another one when it is switched to (Alt+1 … Alt+9, chvt), and again on the visible console when a program that
// used it ends. A program may run on another console (child_process.spawn with { stdio: tty.console(n) }); no shell
// starts there while it does. A shell that ends (`exit`, or killed: `kill <pid>`) on another console than the first
// clears that console and shows the first one; the next shell starts there when it is shown again. The first console
// always has a shell: when its shell ends, a new one starts at once, also while another console is shown.
// With `console.shell` set to craftos (20.8), the first console's first session of a boot is CraftOS instead of bash;
// once it ends (`exit`), bash takes over there until the next boot.

const FIRST_CONSOLE = 0;

/** The TTY ids of the consoles whose shell the OS started and that still runs. */
const shells = new Set<number>();

/** Whether the first console had its first session of this boot. */
let firstSession = false;

/** The program and arguments of the next session on console `index`. */
function sessionFor(index: number): [string, string[]] {
    if (index !== FIRST_CONSOLE || firstSession) return [BASH, []];
    firstSession = true;
    let shell = 'bash';
    try {
        shell = consoleConfig.get('shell');
    } catch (error: any) {
        klog('fail', 'Cannot read console.shell, starting bash: ' + (error?.message ?? error));
    }
    return shell === 'craftos' ? [CRAFTOS, ['--console']] : [BASH, []];
}

/** Start a shell on console `index` if no program uses it. */
function ensureShell(index: number): void {
    let tty = jobs.console(index);
    if (jobs.inUse(tty)) return;
    let [program, args] = sessionFor(index);
    try {
        spawn(program, args, { stdio: tty });
        shells.add(tty.handle.getId());
    } catch (error: any) {
        tty.stderr.write(jobs.formatError(program + '.js', error) + '\n');
    }
}

/** The console with the TTY `id`, or -1. */
function consoleOf(id: number): number {
    for (let i = 0; i < screen.getConsoleCount(); i++) {
        if (screen.getConsole(i).getId() === id) return i;
    }
    return -1;
}

function handOff(): void {
    klog('ok', 'Kernel ready - handing off to shell');
    jobs.endBoot();
    system.on('console_show', (index: number) => ensureShell(index));
    system.on('tty_released', (id: number) => {
        let index = consoleOf(id);
        if (index < 0) return;
        // The OS's shell holds its console as long as it runs, so the console is released when the shell ended (`exit`,
        // or killed).
        let shellEnded = shells.delete(id);
        if (shellEnded && index !== FIRST_CONSOLE) {
            jobs.console(index).stdout.write(CSI.reset + CSI.clearScreen + CSI.home);
            if (screen.getVisible() === index) screen.show(FIRST_CONSOLE);
            return;
        }
        if (index === FIRST_CONSOLE || screen.getVisible() === index) ensureShell(index);
    });
    ensureShell(screen.getVisible());
}

if (booted !== null) {
    booted.then((count) => klog('ok', `Services: ${count} started`),
        (error: any) => klog('fail', 'Cannot start the services: ' + (error?.message ?? error))).then(handOff);
} else {
    handOff();
}
