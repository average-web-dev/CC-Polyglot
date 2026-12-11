// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.core.host.truffle.TruffleLoader;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;

import java.util.Set;

/** JavaScript on GraalJS, the main language. Registered in {@code META-INF/services}. */
public final class JsProvider implements LanguageProvider {
    public static final String ID = "js";
    /** The runtime, loaded with GraalJS by {@link TruffleLoader} (as is all of this package but this class): never linked from here. */
    private static final String RUNTIME = "dev.averagewebdev.ccpolyglot.lang.js.JsRuntime";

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
    public LanguageRuntime create(MachineEnvironment environment) throws MachineException {
        return TruffleLoader.GRAALJS.create(JsProvider.class, RUNTIME, LanguageRuntime.class, environment);
    }

    @Override
    public void warmUp() {
        TruffleLoader.GRAALJS.warmUpInBackground(JsProvider.class, RUNTIME);
    }
}
