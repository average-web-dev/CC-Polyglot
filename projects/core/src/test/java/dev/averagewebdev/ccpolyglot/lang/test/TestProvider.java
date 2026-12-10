// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.test;

import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;

import java.util.Set;

/**
 * The test language (Phase 19.5): a second runtime, registered only in core's tests ({@code META-INF/services} of the
 * test resources), whose programs are Java lambdas ({@link TestPrograms}). It runs off the shared host, a thread per
 * process ({@link TestProcess}), so it shows that the kernel's boundary is all a language needs.
 */
public final class TestProvider implements LanguageProvider {
    public static final String ID = "test";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> extensions() {
        return Set.of(".test");
    }

    @Override
    public Set<String> interpreterNames() {
        return Set.of(ID);
    }

    @Override
    public LanguageRuntime create(MachineEnvironment environment) {
        return new TestRuntime(environment.kernel());
    }
}
