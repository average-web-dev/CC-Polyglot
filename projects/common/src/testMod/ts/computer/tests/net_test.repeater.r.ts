// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 6: the repeater between the networks of computers 4 and 5, started the way a user would: as the service
// rednet-repeat through systemctl.
import fs from 'fs';
import service from 'service/promises';
import { spawn } from 'child_process';

// Without the OS (the gametest bios) nobody started the service manager yet: start it in the root process (this test
// program), as init does at boot. A program like systemctl may not.
// The manager answers in this process, so it may not block on systemctl (spawnSync): it waits for it asynchronously.
(require('/rom/lang/js/lib/internal/services') as { startManager(): void }).startManager();

function systemctl(...args: string[]): Promise<{ status: number | null; stderr: string }> {
    return new Promise((resolve) => {
        let stderr = '';
        let child = spawn('/rom/lang/js/os/bin/systemctl', args, { stdio: ['ignore', 'ignore', 'pipe'] });
        child.stderr!.on('data', (chunk: string) => { stderr += chunk; });
        child.on('close', (status: number | null) => resolve({ status, stderr }));
    });
}

let started = await systemctl('start', 'rednet-repeat');
test.eq(0, started.status, started.stderr);
test.eq('running', service.status('rednet-repeat').state, 'the service runs');

// It starts at boot once enabled.
let enabled = await systemctl('enable', 'rednet-repeat');
test.eq(0, enabled.status, enabled.stderr);
test.eq(true, JSON.parse(fs.readFileSync('/etc/services/rednet-repeat.json', 'utf8') as string).enabled);

export {};
