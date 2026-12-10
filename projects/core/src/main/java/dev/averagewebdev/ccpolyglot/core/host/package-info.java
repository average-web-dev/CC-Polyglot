// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

/**
 * The shared engine host (Phase 19.2): a thread per process and parking in blocking calls, the CPU permit, the
 * watchdog and the heap guard, shared by every language runtime. It knows no language; only
 * {@code core.host.truffle} knows the Truffle platform.
 */
package dev.averagewebdev.ccpolyglot.core.host;
