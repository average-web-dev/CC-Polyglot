// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/commands.ts — `commands`: running commands and reading the world on a command computer, around the native
// `internal/commands` (#62). Only on command computers: elsewhere `require('commands')` fails with MODULE_NOT_FOUND.

import native from 'internal/commands';
import nativePromises from 'internal/commands/promises';
import { EventEmitter } from '/rom/lib/internal/emitter';
import { validateString } from '/rom/lib/internal/validators';
import { ExitCode } from '/rom/lib/internal/constants';

export const exec = native.exec;
export const getBlockInfo = native.getBlockInfo;
export const getBlockInfos = native.getBlockInfos;
export const getBlockPosition = native.getBlockPosition;
export const getDimension = native.getDimension;
export const getEntities = native.getEntities;
export const list = native.list;

const FAILED = 'ERR_COMMAND_FAILED';

/** What a spawned command printed on one stream: its whole text as one 'data' chunk, then 'end'. */
export class CommandOutputStream extends EventEmitter {
    /** @internal */
    _deliver(text: string): void {
        if (text !== '') this.emit('data', text);
        this.emit('end');
    }
}

/**
 * A command started with spawn(), shaped like child_process's ChildProcess. A command runs completely within one
 * server tick, so its output arrives at once, followed by 'exit' and 'close' (code 0 or 1). 'error' when it could not
 * run at all (command blocks disabled).
 */
export class CommandProcess extends EventEmitter {
    readonly command: string;
    readonly stdout = new CommandOutputStream();
    readonly stderr = new CommandOutputStream();
    exitCode: number | null = null;
    /** The number of objects the command affected, once it exited. */
    affected: number | null = null;

    constructor(command: string) {
        super();
        this.command = command;
    }

    /** @internal */
    _finish(code: number, output: { stdout: string; stderr: string; affected: number }): void {
        this.exitCode = code;
        this.affected = output.affected;
        this.stdout._deliver(output.stdout);
        this.stderr._deliver(output.stderr);
        this.emit('exit', code, null);
        this.emit('close', code, null);
    }
}

/** Run a command without waiting for it: its output and end come as events. */
export function spawn(command: string): CommandProcess {
    validateString(command, 'command');
    let child = new CommandProcess(command);
    nativePromises.exec(command).then(
        (output) => child._finish(ExitCode.SUCCESS, output),
        (error: unknown) => {
            let failure = error as CommandFailure;
            if (failure?.code === FAILED) child._finish(failure.status, failure);
            else child.emit('error', error);
        },
    );
    return child;
}

interface CommandFailure {
    code?: string;
    stdout: string;
    stderr: string;
    status: number;
    affected: number;
}

// The exports implement the module's public type (types/commands.d.ts).
type Exports<T extends CommandsModule> = T;
type _Exports = Exports<typeof import('/rom/lib/commands')>;
