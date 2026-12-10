// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;

import java.util.Set;

/** JavaScript on GraalJS, the main language. Registered in {@code META-INF/services}. */
public final class JsProvider implements LanguageProvider {
    public static final String ID = "js";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> extensions() {
        return Set.of(".js", ".mjs", ".cjs");
    }

    @Override
    public Set<String> interpreterNames() {
        return Set.of("js", "node");
    }

    @Override
    public LanguageRuntime create(MachineEnvironment environment) {
        return new JsRuntime();
    }
}
