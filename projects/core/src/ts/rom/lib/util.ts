// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/util.ts — a port of the parts of Node's `util` that console and readline need, and that are cheap and
// meaningful on a computer: format / formatWithOptions, inspect (lib/internal/util/inspect.js: depth, circular
// references, compact grouping, breakLength), inherits, promisify, stripVTControlCharacters and styleText.
//
// inspect colours values with `colors: true` (inspect.styles / inspect.colors, as in Node; console does on a colour
// TTY). Differences from Node: no Proxy detection, and promise states cannot be inspected on Rhino.

// The core lives in internal/util/inspect (what console needs); util adds the bigger parts.
export * from '/rom/lib/internal/util/inspect';

// The bigger parts are only re-exported, which Rhino's build loads on first use (getters on the exports object, see
// babel-preset-rhino/modules.mjs), so that loading util stays cheap there. GraalJS imports them with util (but not
// with console, which imports the core only).
import * as types from '/rom/lib/internal/util/types';
import { MIMEParams, MIMEType } from '/rom/lib/internal/util/mime';
import { TextDecoder, TextEncoder } from '/rom/lib/internal/encoding';
import { parseArgs } from '/rom/lib/internal/util/parse_args';
import { defineCommand } from '/rom/lib/internal/util/command';
export { types, MIMEType, MIMEParams, TextEncoder, TextDecoder, parseArgs, defineCommand };

// The exports implement the module's public type (types/util.d.ts). The re-exported parts are typed by the modules
// that implement them, more loosely than the public declarations (which typed them here before Phase 18.4).
type Reexported = 'types' | 'MIMEType' | 'MIMEParams' | 'TextEncoder' | 'TextDecoder' | 'parseArgs' | 'defineCommand';
type Exports<T extends UtilModule> = T;
type _Exports = Exports<Omit<typeof import('/rom/lib/util'), Reexported> & Pick<UtilModule, Reexported>>;
