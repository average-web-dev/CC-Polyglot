// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A GPS host: the position of its modem (in the coordinates of the test structure) is configured as for the service.
import fs from 'fs';
import { spawn } from 'child_process';

const POSITIONS: Record<number, [number, number, number]> = { 1: [1, 2, 1], 2: [7, 2, 1], 3: [1, 2, 7], 4: [7, 6, 7] };

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/gps.json', JSON.stringify({ position: POSITIONS[2] }));
spawn('/rom/lang/js/os/sbin/gps-host', [], { stdio: 'ignore' });

export {};
