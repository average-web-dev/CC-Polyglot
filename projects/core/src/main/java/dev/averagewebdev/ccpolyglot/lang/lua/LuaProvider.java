// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;

import java.util.Set;

/** Lua 5.2 on Cobalt (Phase 20), the language of the CraftOS environment. Registered in {@code META-INF/services}. */
public final class LuaProvider implements LanguageProvider {
    public static final String ID = "lua";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> extensions() {
        return Set.of(".lua");
    }

    @Override
    public Set<String> interpreterNames() {
        return Set.of("lua");
    }

    @Override
    public LanguageRuntime create(MachineEnvironment environment) throws MachineException {
        // TODO(polyglot): Phase 20 packaging. The mod jars do not carry Cobalt yet (only core's tests have it).
        if (!cobaltPresent()) throw new MachineException("Lua is not available: Cobalt is missing");
        return new LuaRuntime(environment);
    }

    private static boolean cobaltPresent() {
        try {
            Class.forName("org.squiddev.cobalt.LuaState", false, LuaProvider.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
