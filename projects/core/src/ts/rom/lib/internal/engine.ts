// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/engine.ts — which engine runs the ROM. On Rhino every process is a thread tree of one shared context
// (jobs are thread contexts, code may block in nested event loops); on GraalJS every process has a context of its own
// (Phase 18.5): a child runs /rom/lib/internal/process_main with what its parent handed it, and they talk through the
// kernel.

import kernel from 'internal/kernel';

/** Whether the ROM runs on GraalJS (a context per process). */
export const GRAAL: boolean = kernel.engine() === 'graaljs';
