// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 6: the repeater between the networks of computers 4 and 5, started the way a user would: as the service
// rednet-repeat through systemctl.
import fs from 'fs';
import service from 'service';
import { spawnSync } from 'child_process';

// Without the OS (the gametest bios) nobody started the service manager yet: start it in the root process (this test
// program), as init does at boot. A program like systemctl may not.
(require('/rom/lib/internal/services') as { startManager(): void }).startManager();

let started = spawnSync('/rom/os/bin/systemctl', ['start', 'rednet-repeat'], { stdio: 'pipe' });
test.eq(0, started.status, started.stderr);
test.eq('running', service.status('rednet-repeat').state, 'the service runs');

// It starts at boot once enabled.
let enabled = spawnSync('/rom/os/bin/systemctl', ['enable', 'rednet-repeat'], { stdio: 'pipe' });
test.eq(0, enabled.status, enabled.stderr);
test.eq(true, JSON.parse(fs.readFileSync('/etc/services/rednet-repeat.json', 'utf8') as string).enabled);

export {};
