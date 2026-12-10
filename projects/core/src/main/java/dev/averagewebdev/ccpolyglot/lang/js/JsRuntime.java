// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;

/** The JS runtime of one computer. Until the kernel starts processes through it (19.5), the JS machine does. */
final class JsRuntime implements LanguageRuntime {
    @Override
    public ProcessRuntime start(StartRequest request) {
        throw new UnsupportedOperationException("JS processes are started by the JS machine until Phase 19.5");
    }
}
