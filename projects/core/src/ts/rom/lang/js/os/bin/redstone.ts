// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// redstone — read and set the computer's redstone signals:
//
//   redstone probe                              the input on every side (strength, and bundled channels that are on)
//   redstone set <side> <0-15 | on | off>       set the output strength
//   redstone set <side> <dye> <on | off>        switch one channel of a bundled cable (red, light_blue, …)
//   redstone pulse <side> [count] [period]      switch the output on and off `count` times (default 1), `period`
//                                               seconds each (default 0.5); event driven, it ends with the last pulse

import redstone from 'redstone';
import util, { defineCommand } from 'util';
import { Dye } from '/rom/lang/js/lib/color';

/** The dye ids by lower-case name (red, light_blue, …). */
const DYES: Record<string, Dye> = {};
for (let [name, id] of Object.entries(Dye)) DYES[name.toLowerCase()] = id;

const SIDES = ['top', 'bottom', 'left', 'right', 'front', 'back'] as const;
const side = { name: 'side', required: true, choices: SIDES } as const;

export const command = defineCommand({
    name: 'redstone',
    description: 'Read and set the computer\'s redstone signals.',
    subcommands: {
        probe: defineCommand({ description: 'Print the input on every side (strength, and the bundled channels that are on)' }),
        set: defineCommand({
            description: 'Set the output strength (0-15, on, off), or with a dye one channel of a bundled cable',
            positionals: [side, { name: 'value', required: true, placeholder: '0-15 | on | off | dye',
                complete: (partial: string) => ['on', 'off', ...Object.keys(DYES)].filter((v) => v.startsWith(partial)) },
            { name: 'state', choices: ['on', 'off'], description: 'With a dye: the channel\'s state' }],
        }),
        pulse: defineCommand({
            description: 'Switch the output on and off `count` times, `period` seconds each',
            positionals: [side, { name: 'count', type: 'integer', description: 'Default 1' },
                { name: 'period', type: 'number', description: 'Seconds, default 0.5' }],
        }),
    },
    examples: ['redstone probe', 'redstone set back 15', 'redstone set back red on', 'redstone pulse left 3 1'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let sub = args.subcommand;
    if (sub === undefined) return command.fail('missing command (probe, set or pulse)');
    if (sub.name === 'probe') return probe();
    let at = sub.args.positionals.side as ComputerSide;
    if (sub.name === 'set') {
        let { value, state } = sub.args.positionals;
        return state === undefined ? setStrength(at, value) : setChannel(at, value, state);
    }
    pulse(at, sub.args.positionals.count ?? 1, sub.args.positionals.period ?? 0.5);
}

function probe(): void {
    let any = false;
    for (let side of redstone.getSides()) {
        let strength = redstone.getAnalogInput(side);
        let bundled = Object.entries(redstone.getBundledInput(side))
            .filter(([, on]) => on)
            .map(([id]) => Object.keys(DYES).find((name) => DYES[name] === Number(id)));
        if (strength === 0 && bundled.length === 0) continue;
        any = true;
        let text = util.styleText('red', side) + ': ' + strength;
        if (bundled.length > 0) text += ' (' + bundled.join(', ') + ')';
        console.log(text);
    }
    if (!any) console.log('No redstone inputs');
}

function setStrength(side: ComputerSide, value: string): void {
    let strength = value === 'on' || value === 'true' ? 15 : value === 'off' || value === 'false' ? 0 : Number(value);
    if (!Number.isInteger(strength) || strength < 0 || strength > 15) return fail(`redstone: ${value}: Not 0-15, on or off`);
    redstone.setAnalogOutput(side, strength);
}

function setChannel(side: ComputerSide, dye: string, value: string): void {
    let id = DYES[dye.toLowerCase()];
    if (id === undefined) return fail(`redstone: ${dye}: No such dye (${Object.keys(DYES).join(', ')})`);
    if (value !== 'on' && value !== 'off') return fail(`redstone: ${value}: Not on or off`);
    redstone.setBundledOutput(side, { [id]: value === 'on' });
}

function pulse(side: ComputerSide, count: number, period: number): void {
    if (count < 1) return fail(`redstone: ${count}: Not a positive count`);
    if (!(period > 0)) return fail(`redstone: ${period}: Not a positive number of seconds`);
    let on = false;
    let left = count;
    let toggle = () => {
        on = !on;
        redstone.setOutput(side, on);
        if (!on && --left === 0) return;
        setTimeout(toggle, period * 1000);
    };
    toggle();
}

function fail(message: string): void {
    console.error(message);
    process.exitCode = 1;
}
