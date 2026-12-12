// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.core.host.IsolatedLoader;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;

import java.util.List;
import java.util.Set;

/** Lua 5.2 on Cobalt (Phase 20), the language of the CraftOS environment. Registered in {@code META-INF/services}. */
public final class LuaProvider implements LanguageProvider {
    public static final String ID = "lua";

    /**
     * Cobalt in a class loader of its own, with the rest of this package: the jar under
     * {@code META-INF/cc-polyglot/cobalt/} of the mod jars, or {@code -Dcc-polyglot.cobalt.classpath} in dev runs.
     * Both of Cobalt's package trees are its own: CC: Tweaked carries another Cobalt, and an internal class of that
     * one (resolved through the parent) would link to its {@code Varargs}, not ours (a loader constraint violation).
     */
    static final IsolatedLoader COBALT = new IsolatedLoader("cobalt", "Cobalt",
        List.of("org.squiddev.cobalt.", "cc.tweaked.cobalt."));

    /** The runtime, loaded with Cobalt by {@link #COBALT} (as is all of this package but this class): never linked from here. */
    private static final String RUNTIME = LuaProvider.class.getPackageName() + ".LuaRuntime";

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
        return COBALT.create(LuaProvider.class, RUNTIME, LanguageRuntime.class, environment);
    }
}
