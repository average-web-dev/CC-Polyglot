// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 22, a JS GPS host beside CraftOS ones (20.7): the service's program at its modem's position.
import fs from 'fs';
import { spawn } from 'child_process';

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/gps.json', JSON.stringify({ position: [1, 2, 7] }));
spawn('/rom/os/sbin/gps-host', [], { stdio: 'ignore' });

export {};
