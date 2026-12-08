// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// util.defineCommand: the command-line parser every ROM program uses.
const util = require('/rom/lib/util');

const command = util.defineCommand({
    name: 'tunnel',
    description: 'Dig a tunnel',
    options: {
        torches: { short: 't', description: 'Place torches' },
        depth: { type: 'integer', min: 1, placeholder: 'n' },
        mode: { choices: ['fast', 'safe'], description: 'Mode' },
        verbose: { short: 'v', description: 'Verbose' },
    },
    positionals: [{ name: 'length', required: true, type: 'integer', min: 1 }],
});

const argvs = [['20'], ['-t', '64'], ['--depth', '3', '--mode=safe', '12'], ['-tv', '--depth=8', '5']];

exports.run = () => {
    let n = 0;
    for (let i = 0; i < 150; i++) {
        for (const argv of argvs) {
            const args = command.parse(argv);
            n += args.positionals.length + (args.get('torches') ? 1 : 0) + (args.get('depth') ?? 0);
        }
    }
    return n;
};
