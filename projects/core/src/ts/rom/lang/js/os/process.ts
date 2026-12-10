// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/os/process.ts — what every child process runs (Phase 18.5; a context per process): the Node-style globals, then
// the program its parent started, with the streams, environment and TTY the parent handed over (see runChild in
// /rom/lang/js/lib/internal/tty).

import '/rom/lang/js/lib/internal/globals';
import internalProcess from 'internal/process';
import { runChild } from '/rom/lang/js/lib/internal/tty';

runChild().then(undefined, (error: unknown) => internalProcess.fail(error));
