// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 23, a JS GPS host beside CraftOS ones (20.7), and the rednet host "beta" of the protocol "echo", which sends
// every message back with the protocol "echo-reply".
import fs from 'fs';
import { spawn } from 'child_process';
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/gps.json', JSON.stringify({ position: [7, 6, 7] }));
spawn('/rom/os/sbin/gps-host', [], { stdio: 'ignore' });

rednet.host('echo', 'beta');
rednet.on('message', (m) => {
    if (m.protocol === 'echo') void rednetPromises.send(m.sender, m.message, 'echo-reply');
});

export {};
