// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine — dig 1×1 tunnels ahead in a pattern and mine the ores beside them:
//
//   stripmine [--length n] [--tunnels n | --no-end] [--spacing dx] [--rise dy] [--height h] [--width n] [--down]
//             [--left] [--ore tag]… [--junk tag]… [--no-veins] [--no-autostart]
//   stripmine --resume | --reset
//
// The turtle starts with a chest behind it. It digs a tunnel, looks above, below, left and right of every block,
// mines ores (block tags, default c:ores) and follows their veins, throws junk away (item tags, keeping a stack to seal
// fluids with), collects lava for fuel with an empty bucket, walks back and digs the next tunnel. It empties its
// inventory into the chest only when it comes out of a tunnel nearly full. The job survives restarts: its state is in
// /var/lib/stripmine, and a service unit resumes it on the first console when the computer boots (see the man page).

import { defineCommand } from 'util';
import { spawnSync } from 'child_process';
import screen from 'screen';
import system from 'system';
import tty from 'tty';
import { fail, requireTurtle } from '/rom/lib/internal/program';
import { DEFAULT_PATTERN } from '/rom/lib/internal/stripmine/plan';
import { DEFAULT_JUNK, DEFAULT_ORES, type JobState, Miner, newJob } from '/rom/lib/internal/stripmine/miner';
import { PROGRAM, disableAutostart, enableAutostart, fileStore, removeAutostart } from '/rom/lib/internal/stripmine/store';
import { requireMiningTool } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'stripmine',
    description: 'Dig 1×1 tunnels ahead in a pattern, mine the ores around them (following their veins) and bring them '
        + 'to the chest behind the start; junk is thrown away. The job survives restarts and resumes at boot.',
    options: {
        length: { type: 'integer', min: 1, placeholder: 'blocks', description: 'Length of every tunnel (default 32)' },
        tunnels: { type: 'integer', min: 1, placeholder: 'n', description: 'How many tunnels (default: one band, --width)' },
        'no-end': { description: 'No end: dig until fuel, the chest or bedrock stops it' },
        spacing: { type: 'integer', min: 1, placeholder: 'dx', description: 'Blocks between tunnel columns (default 2)' },
        rise: { type: 'integer', min: 0, placeholder: 'dy', description: 'Each column this much higher (default 2)' },
        height: { type: 'integer', min: 1, placeholder: 'h', description: 'Rows of a band: the rise wraps around (default 4)' },
        width: { type: 'integer', min: 1, placeholder: 'n', description: 'Tunnels per band before the next band (default 8)' },
        down: { description: 'Put further bands below the first instead of above' },
        left: { description: 'Lay the tunnels out to the left instead of the right' },
        ore: { type: 'string', multiple: true, placeholder: 'tag', description: 'Block tag or id to mine (default c:ores); repeatable' },
        junk: { type: 'string', multiple: true, placeholder: 'tag', description: 'Item tag or id to throw away (default: stone, dirt, gravel …); repeatable' },
        'no-veins': { description: 'Mine only the ores right beside a tunnel, do not follow veins' },
        'no-autostart': { description: 'Do not resume the job when the computer boots' },
        resume: { description: 'Continue the unfinished job' },
        'facing-ahead': { description: 'With --resume: the turtle faces along the tunnels now (after it lost its heading)' },
        reset: { description: 'Forget the unfinished job' },
        console: { type: 'integer', min: 1, placeholder: 'n', description: 'Run on virtual console n (the boot service does)' },
    },
    examples: ['stripmine', 'stripmine --length 64 --no-end', 'stripmine --spacing 1 --rise 2 --height 5', 'stripmine --resume'],
});

const NAME = 'stripmine';

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let store = fileStore<JobState>();

    if (args.get('reset')) {
        let had = store.load() !== undefined;
        store.clear();
        removeAutostart();
        console.log(had ? 'Forgot the unfinished job' : 'There is no unfinished job');
        return;
    }
    let consoleNumber = args.get('console');
    if (consoleNumber !== undefined) return runOnConsole(consoleNumber, argv);

    let turtle = requireTurtle(NAME);
    if (turtle === undefined || !requireMiningTool(turtle, NAME)) return;
    let state = store.load();
    let miner: Miner;
    if (args.get('resume')) {
        if (state === undefined) return fail(NAME, 'there is no unfinished job');
        let other = otherInstance();
        if (other !== undefined) return fail(NAME, `the job is already running (process ${other})`);
        miner = new Miner(turtle, state, store);
        if (args.get('facing-ahead')) miner.facingAhead();
        console.log(`Resuming: tunnel ${state.tunnel + 1}, ${state.ores} ore blocks so far`);
    } else {
        if (state !== undefined) {
            return fail(NAME, 'an unfinished job is waiting: `stripmine --resume` continues it, `stripmine --reset` forgets it');
        }
        let tunnels = args.get('tunnels');
        if (args.get('no-end') && tunnels !== undefined) return command.fail('--tunnels and --no-end exclude each other');
        let ores = args.get('ore');
        let junk = args.get('junk');
        let pattern = {
            spacing: args.get('spacing') ?? DEFAULT_PATTERN.spacing,
            rise: args.get('rise') ?? DEFAULT_PATTERN.rise,
            height: args.get('height') ?? DEFAULT_PATTERN.height,
            width: args.get('width') ?? DEFAULT_PATTERN.width,
            down: args.get('down'),
        };
        state = newJob(turtle, {
            length: args.get('length') ?? 32,
            tunnels: args.get('no-end') ? null : tunnels ?? pattern.width,
            pattern,
            left: args.get('left'),
            ores: ores.length > 0 ? ores : [...DEFAULT_ORES],
            junk: junk.length > 0 ? junk : [...DEFAULT_JUNK],
            veins: !args.get('no-veins'),
            autostart: !args.get('no-autostart'),
        });
        miner = new Miner(turtle, state, store);
        if (!miner.hasChest()) {
            store.clear();
            return fail(NAME, 'put a chest behind the turtle first');
        }
    }

    let autostart = state.options.autostart;
    if (autostart) enableAutostart();
    // Ctrl+C stops the job for good until --resume (a restart does not run 'SIGINT': the job resumes at boot).
    process.on('SIGINT', () => {
        if (autostart) disableAutostart();
        console.error('stripmine: stopped; `stripmine --resume` continues the job');
        process.exit(130);
    });

    let outcome = miner.run();
    if (autostart) disableAutostart();
    switch (outcome.kind) {
        case 'done':
            store.clear();
            console.log(outcome.message);
            return;
        case 'paused':
            return fail(NAME, `${outcome.message}; back at the start. Fix it, then \`stripmine --resume\``);
        case 'stuck':
            return fail(NAME, `${outcome.message}. Bring it fuel, then \`stripmine --resume\``);
    }
}

/** Run the job on virtual console `number` and wait for it (the boot service: shows the progress on a screen). */
function runOnConsole(number: number, argv: string[]): void {
    if (number > screen.getConsoleCount()) return fail(NAME, `there is no console ${number}`);
    let rest = argv.filter((word, i) => !word.startsWith('--console') && argv[i - 1] !== '--console');
    let result = spawnSync(PROGRAM, rest, { stdio: tty.TTY.from(screen.getConsole(number - 1)) });
    process.exitCode = result.status ?? 1;
}

/** The pid of another running stripmine (not this one, nor the one that started it on a console). */
function otherInstance(): number | undefined {
    return system.processes().find((info) => info.pid !== process.pid && info.pid !== process.ppid
        && info.argv.some((word) => /\/stripmine(\.js)?$/.test(word)) && !info.argv.includes('--reset'))?.pid;
}
