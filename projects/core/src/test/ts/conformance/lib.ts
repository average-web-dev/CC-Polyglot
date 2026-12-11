// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// What the conformance programs share: the suite is the parent, pid 0.
import kernel from 'internal/kernel';

export const PARENT = 0;

/** The arguments after the program. */
export function args(): string[] {
    return process.argv.slice(2);
}

export function reply(data: unknown): void {
    kernel.send(PARENT, data);
}

export function receive(): unknown {
    return kernel.receive().data;
}

/** The program found something wrong: say why and end with 1. */
export function fail(message: string): never {
    process.stderr.write(message + '\n');
    process.exit(1);
}

/** Keep the process alive (a ref'd timer). */
export function keepAlive(): void {
    setInterval(() => {}, 1000);
}

/** The code of an error, if it has one. */
export function codeOf(error: unknown): unknown {
    return typeof error === 'object' && error !== null ? (error as { code?: unknown }).code : undefined;
}
