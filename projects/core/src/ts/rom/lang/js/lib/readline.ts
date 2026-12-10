// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/readline.ts — Node's `readline`: line input with editing, history and tab completion on a terminal stream.
// The implementation is /rom/lang/js/lib/internal/readline.ts, which readline/promises builds on: so readline/promises does not
// import this module, which imports it (an ES module cycle would run readline/promises before the class it extends).

export * from '/rom/lang/js/lib/internal/readline';

import promises from 'readline/promises';
export { promises };
