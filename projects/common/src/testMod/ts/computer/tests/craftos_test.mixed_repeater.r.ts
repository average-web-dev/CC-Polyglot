// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 27: the JS repeater between the wired networks of computers 26 (CraftOS) and 28 (JS), the service
// rednet-repeat; it passes CC's rednet on as CC's `repeat` does (20.7).
import service from 'service/promises';
import { spawn } from 'child_process';

// Without the OS (the gametest init) nobody started the service manager yet: start it here, as init does at boot.
(require('/rom/lib/internal/services') as { startManager(): void }).startManager();

let status = await new Promise<number | null>((resolve) => {
    spawn('/rom/os/bin/systemctl', ['start', 'rednet-repeat'], { stdio: 'ignore' }).on('close', resolve);
});
test.eq(0, status, 'systemctl start');
test.eq('running', service.status('rednet-repeat').state, 'the service runs');

export {};
