// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The layer rules of Phase 19 ({@code JS_MIGRATION.md}, 19.1), checked on the compiled classes of {@code :core} and
 * {@code :common}:
 * <ul>
 *     <li>{@code core.kernel}, {@code core.machine}, {@code core.host} (except {@code core.host.truffle}) and
 *     {@code core.apis} use no {@code org.graalvm}, no {@code core.engine} and no {@code lang.*};</li>
 *     <li>{@code core.host.truffle} uses no {@code lang.*};</li>
 *     <li>no {@code lang.<a>} uses a {@code lang.<b>};</li>
 *     <li>only a language ({@code lang.*}) and {@code core.host.truffle} use {@code org.graalvm} (19.4);</li>
 *     <li>only Lua ({@code lang.lua}) uses Cobalt ({@code org.squiddev.cobalt}, Phase 20), and Lua uses neither
 *     GraalVM nor the Truffle host.</li>
 * </ul>
 * Every type a class file names counts (fields, signatures, calls, annotations, local variables), nested classes as
 * their top-level class. Compile-time constants are inlined by javac and so do not count.
 * <p>
 * {@link #ALLOWED} lists the known violations, which later steps remove. It may only shrink: a violation not listed and
 * an entry that is no longer a violation both fail the test.
 */
class ArchitectureTest {
    private static final String ROOT = "dev.averagewebdev.ccpolyglot.";

    /**
     * Known violations, {@code "<class> -> <class>"}, names below {@link #ROOT} without it. Empty since 19.4, when
     * {@code core.engine} went (the engine choice, {@code MachineEngines}, waits in {@code core.computer} for 19.6).
     */
    private static final Set<String> ALLOWED = Set.of();

    private static final Map<String, Set<String>> references = new TreeMap<>();

    @BeforeAll
    static void scan() throws IOException, URISyntaxException {
        var roots = new HashSet<Path>();
        roots.add(root(Kernel.class));
        roots.add(root(ModRegistry.class));
        try {
            roots.add(root(Class.forName(ROOT + "client.ClientRegistry", false, ArchitectureTest.class.getClassLoader())));
        } catch (ClassNotFoundException ignored) {
            // The client classes are not on this class path.
        }
        for (var root : roots) scan(root);
    }

    private static Path root(Class<?> klass) throws IOException, URISyntaxException {
        var location = Path.of(klass.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (Files.isDirectory(location)) return location;
        return FileSystems.newFileSystem(location).getPath("/");
    }

    private static void scan(Path root) throws IOException {
        var packageRoot = root.resolve(ROOT.replace('.', '/'));
        if (!Files.isDirectory(packageRoot)) return;
        try (var files = Files.walk(packageRoot)) {
            files.filter(path -> path.toString().endsWith(".class")).forEach(path -> {
                try (InputStream stream = Files.newInputStream(path)) {
                    read(new ClassReader(stream));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
    }

    private static void read(ClassReader reader) {
        var from = topLevel(reader.getClassName());
        var used = references.computeIfAbsent(from, k -> new TreeSet<>());
        var remapper = new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                var to = topLevel(internalName);
                if (!to.equals(from)) used.add(to);
                return internalName;
            }
        };
        // A writer behind the remapper, so that it visits the method bodies too.
        reader.accept(new ClassRemapper(new ClassWriter(0), remapper), 0);
    }

    private static String topLevel(String internalName) {
        var name = internalName.replace('/', '.');
        var nested = name.indexOf('$');
        return nested < 0 ? name : name.substring(0, nested);
    }

    private static boolean in(String name, String pkg) {
        return name.startsWith(pkg + ".");
    }

    /** The language {@code name} belongs to ({@code lang.<id>}), or {@code null}. */
    private static @Nullable String language(String name) {
        if (!in(name, ROOT + "lang")) return null;
        var rest = name.substring((ROOT + "lang.").length());
        var dot = rest.indexOf('.');
        return dot < 0 ? null : rest.substring(0, dot);
    }

    private static boolean neutral(String name) {
        return (in(name, ROOT + "core.kernel") || in(name, ROOT + "core.machine") || in(name, ROOT + "core.apis")
            || in(name, ROOT + "core.host")) && !in(name, ROOT + "core.host.truffle");
    }

    /** Why {@code from} may not use {@code to}, or {@code null}. */
    private static @Nullable String violation(String from, String to) {
        var toLanguage = language(to);
        if (neutral(from)) {
            if (in(to, "org.graalvm")) return "a language-neutral layer uses GraalVM";
            if (in(to, ROOT + "core.engine")) return "a language-neutral layer uses core.engine";
            if (toLanguage != null) return "a language-neutral layer uses a language";
        }
        if (in(from, ROOT + "core.host.truffle") && toLanguage != null) return "the Truffle host uses a language";
        if (in(to, "org.graalvm") && language(from) == null && !in(from, ROOT + "core.host.truffle")) {
            return "only languages and the Truffle host use GraalVM";
        }
        var fromLanguage = language(from);
        if (in(to, "org.squiddev.cobalt") && !"lua".equals(fromLanguage)) return "only Lua uses Cobalt";
        if ("lua".equals(fromLanguage) && (in(to, "org.graalvm") || in(to, ROOT + "core.host.truffle"))) {
            return "Lua uses GraalVM";
        }
        if (fromLanguage != null && toLanguage != null && !fromLanguage.equals(toLanguage)) {
            return "a language uses another language";
        }
        return null;
    }

    private static String shorten(String name) {
        return name.startsWith(ROOT) ? name.substring(ROOT.length()) : name;
    }

    @Test
    void scannedCoreAndCommon() {
        assertTrue(references.containsKey(Kernel.class.getName()), "core's classes were not scanned");
        assertTrue(references.containsKey(ModRegistry.class.getName()), "common's classes were not scanned");
        assertTrue(references.containsKey(ROOT + "lang.js.JsProvider"), "the JS language was not scanned");
        assertTrue(references.containsKey(ROOT + "lang.lua.LuaGuest"), "the Lua language was not scanned");
    }

    @Test
    void layers() {
        var found = new TreeMap<String, String>();
        references.forEach((from, used) -> {
            for (var to : used) {
                var why = violation(from, to);
                if (why != null) found.put(shorten(from) + " -> " + shorten(to), why);
            }
        });

        var unexpected = found.entrySet().stream()
            .filter(entry -> !ALLOWED.contains(entry.getKey()))
            .map(entry -> "  " + entry.getKey() + " (" + entry.getValue() + ")")
            .collect(Collectors.joining("\n"));
        var stale = ALLOWED.stream().filter(entry -> !found.containsKey(entry)).sorted()
            .map(entry -> "  " + entry).collect(Collectors.joining("\n"));

        assertAll(
            () -> assertEquals("", unexpected, "Layer violations (fix them; the allow-list must not grow):\n" + unexpected),
            () -> assertEquals("", stale, "Allow-list entries that are no longer violations (remove them):\n" + stale)
        );
    }

    @Test
    void rulesHold() {
        assertNotNull(violation(ROOT + "core.kernel.Kernel", "org.graalvm.polyglot.Value"));
        assertNotNull(violation(ROOT + "core.apis.tty.TtyHandle", ROOT + "core.engine.MachineEngines"));
        assertNotNull(violation(ROOT + "core.machine.IMachine", ROOT + "lang.js.JsProvider"));
        assertNotNull(violation(ROOT + "core.host.HostProcess", ROOT + "lang.js.JsGuest"));
        assertNotNull(violation(ROOT + "core.host.truffle.TruffleEngine", ROOT + "lang.js.JsGuest"));
        assertNotNull(violation(ROOT + "lang.lua.LuaGuest", ROOT + "lang.js.JsGuest"));

        assertNull(violation(ROOT + "core.host.truffle.TruffleEngine", "org.graalvm.polyglot.Engine"));
        assertNotNull(violation(ROOT + "core.computer.ComputerExecutor", "org.graalvm.polyglot.Value"));
        assertNotNull(violation(ROOT + "shared.computer.core.ServerContext", "org.graalvm.polyglot.Engine"));
        assertNull(violation(ROOT + "lang.js.JsGuest", "org.graalvm.polyglot.Value"));
        assertNull(violation(ROOT + "lang.js.JsGuest", ROOT + "core.host.HostMachine"));
        assertNull(violation(ROOT + "lang.js.JsGuest", ROOT + "lang.js.JsProvider"));
        assertNull(violation(ROOT + "core.computer.ComputerExecutor", ROOT + "core.computer.MachineEngines"));
        assertNull(violation(ROOT + "core.kernel.Kernel", ROOT + "core.machine.IMachine"));
    }
}
