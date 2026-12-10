// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/commands.ts — `commands`: running commands and reading the world on a command computer, around the native
// `internal/commands` (#62). Only on command computers: elsewhere `require('commands')` fails with MODULE_NOT_FOUND.

import native from 'internal/commands';

export const exec = native.exec;
export const execAsync = native.execAsync;
export const getBlockInfo = native.getBlockInfo;
export const getBlockInfos = native.getBlockInfos;
export const getBlockPosition = native.getBlockPosition;
export const getDimension = native.getDimension;
export const getEntities = native.getEntities;
export const list = native.list;

// The exports implement the module's public type (types/commands.d.ts).
type Exports<T extends CommandsModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/commands')>;
