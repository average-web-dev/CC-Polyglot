// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The native module `conformance` of the conformance suite's computers (ConformanceAPI.java).

interface ConformanceThing {
    name(): string;
}

interface ConformanceModule {
    /** Fail with an error of `kind` (a neutral error kind by name): code `E_CONF_<KIND>`, field `detail`. */
    fail(kind: string): never;
    /** Fail with a Java exception. */
    bug(): never;
    echo<T>(value: T): T;
    /** An integer from 0 to 10, twice. */
    twice(n: number): number;
    /** Index 0 as JS counts it (an @Index result). */
    firstIndex(): number;
    /** What Java sees of an @Index argument. */
    indexSeen(index: number): number;
    /** A map keyed by index, with its entry at index 0. */
    indexed(): Map<number, string>;
    /** Blocks until a task completes elsewhere, then returns `value`. */
    delay(value: string): string;
    /** Blocks, then fails with the code `E_CONF_LATE`. */
    delayFail(): never;
    /** The pid the kernel holds responsible for this call. */
    caller(): number;
    thing(): ConformanceThing;
}

interface ConformancePromisesModule {
    delay(value: string): Promise<string>;
    delayFail(): Promise<never>;
}

declare module "conformance" { const conformance: ConformanceModule; export = conformance; }
declare module "conformance/promises" { const conformance: ConformancePromisesModule; export = conformance; }
