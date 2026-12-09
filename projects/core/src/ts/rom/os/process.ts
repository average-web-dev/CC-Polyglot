// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/os/process.ts — what every child process runs on GraalJS (Phase 18.5; a context per process): the Node-style
// globals, then the program its parent started, with the streams, environment and TTY the parent handed over (see
// runChild in /rom/lib/internal/tty). Not used on Rhino, where a job is a thread of the parent's context.

import '/rom/lib/internal/globals';
import internalProcess from 'internal/process';
import { runChild } from '/rom/lib/internal/tty';

runChild().then(undefined, (error: unknown) => internalProcess.fail(error));
