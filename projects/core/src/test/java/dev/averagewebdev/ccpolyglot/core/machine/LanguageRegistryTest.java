// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.lang.js.JsProvider;
import dev.averagewebdev.ccpolyglot.lang.test.TestProvider;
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

    private static String resolve(String path, @Nullable String firstLine) throws ExecFormatException {
        return registry().resolve(path, firstLine).id();
    }

    @Test
    void extension() throws ExecFormatException {
        assertEquals("lua", resolve("/bin/tool.lua", null));
        assertEquals("js", resolve("/bin/tool.mjs", null));
        assertEquals("js", resolve("/bin/tool.cjs", "console.log(1)"));
        assertEquals("lua", resolve("tool.d/x.lua", ""));
    }

    @Test
    void extensionIsCaseSensitive() throws ExecFormatException {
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
        "#!/usr/bin/env lua\nprint('more lines are ignored')",
    })
    void shebangForms(String line) throws ExecFormatException {
        assertEquals("lua", resolve("/bin/tool", line));
    }

    @Test
    void shebangOverExtension() throws ExecFormatException {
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
        "#!/rom/bin/turtle/go",
        "#!/usr/local/bin/lua",
    })
    void unknownShebangCannotRun(String line) throws ExecFormatException {
        var error = assertThrows(ExecFormatException.class, () -> resolve("/bin/tool.js", line));
        assertEquals("/bin/tool.js", error.path());
        assertThrows(ExecFormatException.class, () -> resolve("/bin/tool.lua", line + "\nprint(1)"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "# !/usr/bin/env lua", " #!/usr/bin/env lua", "// #!/usr/bin/env lua" })
    void noShebangFallsBackToExtension(String line) throws ExecFormatException {
        assertEquals("js", resolve("/bin/tool.js", line));
        assertEquals("lua", resolve("/bin/tool.lua", line));
    }

    @Test
    void explicitRegistrationWins() throws ExecFormatException {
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
    void registrationOfUnknownLanguageFails() throws ExecFormatException {
        assertThrows(IllegalArgumentException.class, () -> registry().register("/bin/tool", "python"));
    }

    @Test
    void registrationsArePerRegistry() throws ExecFormatException {
        var one = registry();
        one.register("/bin/tool", "lua");
        assertEquals("js", registry().resolve("/bin/tool", null).id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/bin/tool", "/bin/.hidden", "/bin/tool.", "/bin/tool.py", "/bin.lua/tool", "/"})
    void fallbackToMainLanguage(String path) throws ExecFormatException {
        assertEquals("js", resolve(path, null));
        assertEquals("lua", new LanguageRegistry(List.of(JS, LUA), "lua").resolve(path, "print(1)").id());
    }

    @Test
    void unknownMainLanguageFails() throws ExecFormatException {
        assertThrows(IllegalArgumentException.class, () -> new LanguageRegistry(List.of(JS, LUA), "python"));
    }

    @Test
    void conflictsFail() throws ExecFormatException {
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
    void malformedProvidersFail() throws ExecFormatException {
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("JS", Set.of(), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of("js"), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(".d.ts"), Set.of()))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(), Set.of("a b")))));
        assertThrows(IllegalStateException.class, () -> LanguageRegistry.check(List.of(new Fake("js", Set.of(), Set.of("/bin/js")))));
    }

    @Test
    void installedAreJavaScriptLuaAndTheTestLanguage() {
        // The mod installs JavaScript and Lua; core's tests add the test language (lang.test, test resources).
        var installed = LanguageProviders.installed();
        assertEquals(List.of("js", "lua", TestProvider.ID), installed.stream().map(LanguageProvider::id).toList());
        var js = installed.get(0);
        assertInstanceOf(JsProvider.class, js);
        assertEquals("js", js.id());
        assertEquals(Set.of(".js", ".mjs", ".cjs"), js.extensions());
        assertEquals(Set.of("js", "node"), js.interpreterNames());
    }

    @Test
    void kernelHasTheInstalledLanguages() throws ExecFormatException {
        var kernel = new Kernel();
        var languages = kernel.languages();
        assertSame(languages, kernel.languages());
        assertEquals("js", languages.mainLanguage().id());
        assertEquals("js", languages.resolve("/rom/bin/ls.js", null).id());
        assertNotSame(languages, new Kernel().languages());
    }
}
