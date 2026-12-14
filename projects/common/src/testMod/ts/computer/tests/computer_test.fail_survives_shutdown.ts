// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Fails, then turns the computer off before the server checks the result (see Computer_Test.Fail_survives_shutdown).
import system from 'system';

try {
    test.fail('the failure before the shutdown');
} catch {
    // fail() throws to end the program; the shutdown must still happen.
}
system.shutdown();

export {};
