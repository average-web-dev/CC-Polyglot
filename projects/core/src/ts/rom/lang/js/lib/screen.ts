// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/screen.ts — `screen`: the computer's screen and its virtual consoles (TTYs; Alt+1…9), around the native
// `internal/screen` (#62).

import native from 'internal/screen';

export const activate = native.activate;
export const getConsole = native.getConsole;
export const getConsoleCount = native.getConsoleCount;
export const getConsoles = native.getConsoles;
export const getVisible = native.getVisible;
export const isActive = native.isActive;
export const isColor = native.isColor;
export const show = native.show;

// The exports implement the module's public type (types/screen.d.ts).
type Exports<T extends ScreenModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/screen')>;
