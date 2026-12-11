// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.addon;

import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.lang.test.TestProvider;

import java.util.Set;

/**
 * A language from another mod (the spike of the language mod API): {@code AddonLanguageTest} loads this class from a
 * jar of its own with a class loader of its own, never from the test class path. It runs its programs as the test
 * language does.
 */
public final class AddonProvider implements LanguageProvider {
    public static final String ID = "addon";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> extensions() {
        return Set.of(".addon");
    }

    @Override
    public Set<String> interpreterNames() {
        return Set.of();
    }

    @Override
    public LanguageRuntime create(MachineEnvironment environment) {
        return new TestProvider().create(environment);
    }
}
