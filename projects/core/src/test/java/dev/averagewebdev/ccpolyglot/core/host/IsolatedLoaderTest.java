// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import cc.tweaked.cobalt.internal.LegacyEnv;
import dev.averagewebdev.ccpolyglot.lang.lua.LuaProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaState;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The library loader of the language runtimes, with Cobalt and {@code lang.lua} as the example. */
class IsolatedLoaderTest {
    private static final String LUA = LuaProvider.class.getPackageName();

    private final IsolatedLoader loader = new IsolatedLoader("cobalt-test", "Cobalt", LuaProvider.COBALT_PACKAGES)
        .isolate(LUA, LuaProvider.class);

    @AfterEach
    void clear() {
        System.clearProperty(loader.classpathProperty());
    }

    @Test
    void theLibraryAndTheRuntimeComeFromTheirOwnLoader() throws Exception {
        // Cobalt is on the test class path as well: the isolated copy must win all the same.
        var jar = Path.of(LuaState.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        System.setProperty(loader.classpathProperty(), jar.toString());

        var values = loader.load(LUA + ".LuaValues");
        var own = values.getClassLoader();
        assertNotSame(LuaProvider.class.getClassLoader(), own);
        assertEquals("cc-polyglot-cobalt-test", own.getName());

        var state = Class.forName(LuaState.class.getName(), false, own);
        assertSame(own, state.getClassLoader());
        assertNotSame(LuaState.class, state);

        // The rest of the mod, the provider and the host, come from the parent.
        assertSame(LuaProvider.class, Class.forName(LuaProvider.class.getName(), false, own));
        assertSame(HostProcess.class, Class.forName(HostProcess.class.getName(), false, own));
    }

    /** Both of Cobalt's package trees stay in its loader, so it never links to CC: Tweaked's Cobalt (#129). */
    @Test
    void everyClassOfTheLibraryComesFromItsLoader() throws Exception {
        var jar = Path.of(LuaState.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        System.setProperty(loader.classpathProperty(), jar.toString());

        var own = loader.load(LUA + ".LuaValues").getClassLoader();
        for (var type : new Class<?>[]{ LuaState.class, LegacyEnv.class }) {
            var loaded = Class.forName(type.getName(), false, own);
            assertSame(own, loaded.getClassLoader(), type.getName());
            assertNotSame(type, loaded, type.getName());
        }
    }

    @Test
    void withoutJarsTheModsLoaderIsUsed() throws Exception {
        assertSame(LuaProvider.class.getClassLoader(), loader.load(LUA + ".LuaValues").getClassLoader());
    }

    @Test
    void onlyIsolatedClassesAreLoaded() {
        assertThrows(IllegalArgumentException.class, () -> loader.load(HostProcess.class.getName()));
        assertThrows(IllegalArgumentException.class, () -> loader.load(LuaProvider.class.getName()));
    }
}
