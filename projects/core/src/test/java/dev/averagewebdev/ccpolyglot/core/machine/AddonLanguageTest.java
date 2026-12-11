// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.addon.AddonProvider;
import dev.averagewebdev.ccpolyglot.conformance.CaseRun;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.lang.test.TestPrograms;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Spike of the language mod API: a language in another mod's jar, loaded by a class loader of its own. The contracts
 * work across class loaders; what is missing is a way to register it ({@link LanguageProviders#installed()} only sees
 * what the mod's own loader sees), so the test puts it into a kernel's registry itself.
 */
class AddonLanguageTest {
    private static final String ADDON_PACKAGE = AddonProvider.class.getPackageName() + ".";
    private static final String PROGRAM = "hello.addon";

    static {
        TestPrograms.register("/conformance/" + PROGRAM, self -> {
            self.write("hello from the addon\n");
            return 0;
        });
    }

    @Test
    void a_language_in_another_mods_jar_runs_through_the_kernel(@TempDir Path dir) throws Exception {
        try (var mod = new ModLoader(modJar(dir), AddonLanguageTest.class.getClassLoader())) {
            assertTrue(LanguageProviders.installed().stream().noneMatch(p -> p.id().equals(AddonProvider.ID)),
                "the mod's ServiceLoader does not see another loader's providers");

            var addon = ServiceLoader.load(LanguageProvider.class, mod).stream()
                .map(ServiceLoader.Provider::get)
                .filter(p -> p.getClass().getClassLoader() == mod)
                .toList();
            assertEquals(List.of(AddonProvider.ID), addon.stream().map(LanguageProvider::id).toList());
            assertNotSame(AddonProvider.class, addon.getFirst().getClass(), "the addon's own copy of the class");

            var providers = new ArrayList<LanguageProvider>(LanguageProviders.installed());
            providers.addAll(addon);
            try (var run = new CaseRun(Map.of(PROGRAM, new byte[0]), PROGRAM)) {
                run.awaitBoot();
                useLanguages(run.kernel(), new LanguageRegistry(providers, LanguageRegistry.DEFAULT_MAIN_LANGUAGE));
                run.start();
                run.awaitOutput("hello from the addon\n");
                run.assertExit(0, null);
            }
        }
    }

    /** The registration seam is the API decision (Q2 of the plan): until then, the kernel's registry is set here. */
    private static void useLanguages(Kernel kernel, LanguageRegistry registry) throws ReflectiveOperationException {
        var field = Kernel.class.getDeclaredField("languages");
        field.setAccessible(true);
        field.set(kernel, registry);
    }

    /** A mod jar: the provider's class file and its {@code META-INF/services} entry. */
    private static URL modJar(Path dir) throws IOException {
        var jar = dir.resolve("addon-mod.jar");
        var classFile = AddonProvider.class.getName().replace('.', '/') + ".class";
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("META-INF/services/" + LanguageProvider.class.getName()));
            out.write((AddonProvider.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new JarEntry(classFile));
            try (InputStream in = Objects.requireNonNull(AddonLanguageTest.class.getClassLoader().getResourceAsStream(classFile))) {
                in.transferTo(out);
            }
        }
        return jar.toUri().toURL();
    }

    /** The addon mod's class loader: its own package comes from its jar, everything else from the parent. */
    private static final class ModLoader extends URLClassLoader {
        ModLoader(URL jar, ClassLoader parent) {
            super("addon-mod", new URL[]{ jar }, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(ADDON_PACKAGE)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                var loaded = findLoadedClass(name);
                if (loaded == null) loaded = findClass(name);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
