// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 4: the repeater, as the service rednet-repeat runs it, between the networks of computers 2 and 3.
import { spawn } from 'child_process';

spawn('/rom/os/sbin/rednet-repeat', [], { stdio: 'ignore' });

export {};
