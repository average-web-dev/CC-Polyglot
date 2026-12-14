// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/command` — util.defineCommand's logic in Java (the parser, the help, completion and the checks of a
// definition), shared by every language's wrapper. Engine-internal: programs use util.defineCommand. Hand-written (the
// Java class `CommandLineAPI` carries no `@cc.module` tag); every function is plain computation. A record's missing
// value is `null` here.

/** What is wrong with a definition. */
interface NativeCommandDefinitionError {
    /** The keys from the definition to the wrong value. */
    path: (string | number)[];
    /** The path as the message names it (`definition.options.x.type`). */
    where: string;
    kind: "type" | "value";
    /** For `type`: what the value should be. */
    expected: "object" | "list" | "string" | "command" | null;
    /** For `value`: why it is wrong. */
    reason: string | null;
    /** The value the message names, if not the one at `path`. */
    value: unknown;
}

/** A parsed command line; `null` stands for undefined in `values` and `positionals`. */
interface NativeCommandArgs {
    values: Record<string, unknown>;
    /** The options' names. */
    names: string[];
    given: string[];
    positionals: Record<string, unknown>;
    rest: string[];
    subcommand: { name: string; args: NativeCommandArgs } | null;
}

type NativeCommandParse =
    | { kind: "ok"; args: NativeCommandArgs }
    | { kind: "help"; help: string; command: string }
    | { kind: "error"; message: string; command: string; usage: string }
    /** Call the validation function in `slot` with `value`, then parse again with its verdict added. */
    | { kind: "validate"; slot: number; value: unknown };

type NativeCommandCompletion =
    | { kind: "done"; candidates: string[] }
    /** The language's built-in completion; put `prefix` before each candidate. */
    | { kind: "builtin"; builtin: string; partial: string; prefix: string; words: string[] }
    /** Call the completion function in `slot`, then complete again with its candidates. */
    | { kind: "call"; slot: number; partial: string; words: string[] };

interface NativeCommand {
    tryParse(argv: string[], prefix: string, width: number, verdicts?: (boolean | string)[]): NativeCommandParse;
    usage(prefix: string): string;
    help(prefix: string, width: number): string;
    complete(words: string[], partial: string, candidates?: string[]): NativeCommandCompletion;
}

interface NativeCommandAPI {
    /**
     * Check a definition (as data: functions, null, subcommands and other objects as `{ $kind, … }` markers) and make
     * the command.
     */
    define(definition: unknown, options?: { tables?: boolean }): {
        command: NativeCommand | null;
        error: NativeCommandDefinitionError | null;
    };
    /**
     * A definition (as for `define`) as a manifest entry, JSON: `{"definition": {…}, "dynamic": true}`; functions are
     * left out and make it dynamic.
     */
    manifest(definition: unknown, options?: { tables?: boolean }): string;
}

/** Meant for ROM library code (`/rom/lib`). */
declare module "internal/command" { const command: NativeCommandAPI; export = command; }
