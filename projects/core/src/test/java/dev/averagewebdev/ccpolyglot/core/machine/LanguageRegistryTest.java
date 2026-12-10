// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.lang.js.JsProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LanguageRegistryTest {
    private record Fake(String id, Set<String> extensions, Set<String> interpreterNames) implements LanguageProvider {
        @Override
        public LanguageRuntime create(MachineEnvironment environment) {
            throw new UnsupportedOperationException();
        }
    }

    private static final Fake JS = new Fake("js", Set.of(".js", ".mjs", ".cjs"), Set.of("js", "node"));
    private static final Fake LUA = new Fake("lua", Set.of(".lua"), Set.of("lua5.2", "craftos"));

    private static LanguageRegistry registry() {
        return new LanguageRegistry(List.of(JS, LUA), "js");
    }

    private static String resolve(String path, @Nullable String firstLine) {
        return registry().resolve(path, firstLine).id();
    }

    @Test
    void extension() {
        assertEquals("lua", resolve("/bin/tool.lua", null));
        assertEquals("js", resolve("/bin/tool.mjs", null));
        assertEquals("js", resolve("/bin/tool.cjs", "console.log(1)"));
        assertEquals("lua", resolve("tool.d/x.lua", ""));
    }

    @Test
    void extensionIsCaseSensitive() {
        var registry = new LanguageRegistry(List.of(JS, LUA), "lua");
        assertEquals("lua", registry.resolve("/tool.JS", null).id());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "#!/usr/bin/env lua",
        "#!/usr/bin/env craftos",
        "#!/usr/bin/env -S lua5.2 -i",
        "#! /usr/bin/env lua",
        "#!/usr/bin/env lua\r",
        "#!/usr/bin/env\tlua --flag",
        "#!lua",
        "#!lua5.2 -x",
        "#!/rom/lang/lua/bin/lua",
        "#!/rom/lang/lua/bin/craftos",
        "#!/rom/lang/lua/bin/anything",
        "#!/usr/bin/env lua\nprint('more lines are ignored')",
    })
    void shebangForms(String line) {
        assertEquals("lua", resolve("/bin/tool", line));
    }

    @Test
    void shebangNameWinsOverRomDirectory() {
        assertEquals("js", resolve("/bin/tool", "#!/rom/lang/lua/bin/node"));
    }

    @Test
    void shebangOverExtension() {
        assertEquals("lua", resolve("/bin/tool.js", "#!/usr/bin/env lua"));
        assertEquals("js", resolve("/bin/tool.lua", "#!/usr/bin/env node"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "#!/usr/bin/env python",
        "#!/usr/bin/env",
        "#!/usr/bin/env -S",
        "#!",
        "#!   ",
        "#!/bin/bash",
        "#!/rom/lang/js/bin/turtle/go",
        "#!/rom/lang/lua",
        "#!/usr/local/bin/lua",
        "# !/usr/bin/env lua",
        " #!/usr/bin/env lua",
        "// #!/usr/bin/env lua",
    })
    void unknownShebangFallsBackToExtension(String line) {
        assertEquals("js", resolve("/bin/tool.js", line));
        assertEquals("lua", resolve("/bin/tool.lua", line));
    }

    @Test
    void explicitRegistrationWins() {
        var registry = registry();
        registry.register("/bin/tool.js", "lua");
        assertEquals("lua", registry.resolve("/bin/tool.js", "#!/usr/bin/env node").id());
        assertEquals("lua", registry.resolve("bin//./tool.js", null).id());
        assertEquals("js", registry.resolve("/bin/other.js", null).id());

        assertTrue(registry.unregister("/bin/../bin/tool.js"));
        assertFalse(registry.unregister("/bin/tool.js"));
        assertEquals("js", registry.resolve("/bin/tool.js", null).id());
    }

    @Test
    void registrationOfUnknownLanguageFails() {
        assertThrows(IllegalArgumentException.class, () -> registry().register("/bin/tool", "python"));
    }

    @Test
    void registrationsArePerRegistry() {
        var one = registry();
        one.register("/bin/tool", "lua");
        assertEquals("js", registry().resolve("/bin/tool", null).id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bin/tool", "/bin/.hidden", "/bin/tool.", "/bin/tool.py", "/bin.lua/tool", "/"})
    void fallbackToMainLanguage(String path) {
        assertEquals("js", resolve(path, null));
        assertEquals("lua", new LanguageRegistry(List.of(JS, LUA), "lua").resolve(path, "print(1)").id());
    }

    @Test
    void unknownMainLanguageFails() {
        assertThrows(IllegalArgumentException.class, () -> new LanguageRegistry(List.of(JS, LUA), "python"));
    }

    @Test
    void conflictsFail() {
        assertThrows(IllegalStateException.class,
            () -> new LanguageRegistry(List.of(JS, new Fake("js", Set.of(), Set.of())), "js"));
        assertThrows(IllegalStateException.class,
            () -> new LanguageRegistry(List.of(JS, new Fake("ts", Set.of(".js"), Set.of())), "js"));
        assertThrows(IllegalStateException.class,
            () -> new LanguageRegistry(List.of(JS, new Fake("ts", Set.of(), Set.of("node"))), "js"));
        assertThrows(IllegalStateException.class,
            () -> new LanguageRegistry(List.of(JS, new Fake("node", Set.of(), Set.of())), "js"));
    }

    @Test
    void malformedProvidersFail() {
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("JS", Set.of(), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of("js"), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(".d.ts"), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(), Set.of("a b")))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(), Set.of("/bin/js")))));
    }

    @Test
    void installedIsJavaScriptOnly() {
        var installed = LanguageProviders.installed();
        assertEquals(1, installed.size());
        var js = installed.get(0);
        assertInstanceOf(JsProvider.class, js);
        assertEquals("js", js.id());
        assertEquals(Set.of(".js", ".mjs", ".cjs"), js.extensions());
        assertEquals(Set.of("js", "node"), js.interpreterNames());
    }

    @Test
    void kernelHasTheInstalledLanguages() {
        var kernel = new Kernel();
        var languages = kernel.languages();
        assertSame(languages, kernel.languages());
        assertEquals("js", languages.mainLanguage().id());
        assertEquals("js", languages.resolve("/rom/lang/js/bin/ls.js", null).id());
        assertNotSame(languages, new Kernel().languages());
    }
}
