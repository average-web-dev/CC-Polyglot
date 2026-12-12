// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every {@link ScriptFunction} of {@code :core} and {@code :common} is generated. The generator only logs a method it
 * cannot make (so that an addon's broken method does not take its class down at run time); here that fails, with the
 * class, the method and why.
 * <p>
 * The methods of every class are checked, for an API and for a peripheral (a method one of them can make is fine). A
 * {@link GenericSource}'s methods take their target first and are made by {@link GenericMethod}: the concrete sources
 * here (the equipment's inventory, fluid and energy methods, so the shared {@code Abstract*Methods}) are created and
 * checked as generic methods; the loaders' own sources live in {@code :forge} / {@code :fabric}.
 */
class ScriptFunctionsTest {
    private static final String ROOT = "dev/averagewebdev/ccpolyglot/";

    private static final MethodSupplierImpl<?> API = (MethodSupplierImpl<?>) ApiMethodSupplier.create(List.of());
    private static final MethodSupplierImpl<?> PERIPHERAL = (MethodSupplierImpl<?>) PeripheralMethodSupplier.create(List.of());

    @Test
    void every_script_function_is_generated() throws IOException, URISyntaxException, ReflectiveOperationException {
        var classes = new ArrayList<Class<?>>();
        for (var root : List.of(root(Kernel.class), root(ModRegistry.class))) classes.addAll(scriptClasses(root));
        assertTrue(classes.size() > 50, "too few classes with script functions found: " + classes.size());

        var missing = new TreeMap<String, String>();
        var generic = 0;
        for (var klass : classes) {
            if (GenericSource.class.isAssignableFrom(klass)) {
                if (Modifier.isAbstract(klass.getModifiers())) continue;
                // Only the methods are looked at: the registries a source takes may be null (not the server, which
                // a constructor reads them from).
                var constructor = Arrays.stream(klass.getDeclaredConstructors())
                    .filter(c -> Arrays.stream(c.getParameterTypes()).noneMatch(t -> t.getSimpleName().equals("MinecraftServer")))
                    .findFirst().orElseThrow();
                var source = (GenericSource) constructor.newInstance(new Object[constructor.getParameterCount()]);
                generic++;
                var api = API.missingGeneric(source);
                var peripheral = PERIPHERAL.missingGeneric(source);
                for (var entry : api.entrySet()) {
                    if (peripheral.containsKey(entry.getKey())) missing.put(klass.getName() + "." + entry.getKey(), entry.getValue());
                }
                continue;
            }
            var api = API.missing(klass);
            var peripheral = PERIPHERAL.missing(klass);
            for (var entry : api.entrySet()) {
                if (peripheral.containsKey(entry.getKey())) missing.put(klass.getName() + "." + entry.getKey(), entry.getValue());
            }
        }
        assertTrue(generic >= 3, "the equipment's generic sources were not found");
        assertEquals(Map.of(), missing, "@ScriptFunctions the generator cannot make");
    }

    private static Path root(Class<?> klass) throws IOException, URISyntaxException {
        var location = Path.of(klass.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (Files.isDirectory(location)) return location;
        return FileSystems.newFileSystem(location).getPath("/");
    }

    /** The classes below {@code root} with methods annotated {@link ScriptFunction}. */
    private static List<Class<?>> scriptClasses(Path root) throws IOException {
        var packageRoot = root.resolve(ROOT);
        var out = new ArrayList<Class<?>>();
        if (!Files.isDirectory(packageRoot)) return out;
        try (var files = Files.walk(packageRoot)) {
            for (var path : (Iterable<Path>) files::iterator) {
                var file = root.relativize(path).toString();
                if (!file.endsWith(".class") || file.endsWith("package-info.class")) continue;
                var name = file.substring(0, file.length() - ".class".length()).replace('/', '.');
                Class<?> klass;
                try {
                    klass = Class.forName(name, false, ScriptFunctionsTest.class.getClassLoader());
                    if (hasScriptFunctions(klass)) out.add(klass);
                } catch (Throwable e) {
                    // Classes of another class loader (GraalJS', Cobalt's) or of the client: not on this class path.
                }
            }
        }
        return out;
    }

    private static boolean hasScriptFunctions(Class<?> klass) {
        for (var method : klass.getMethods()) {
            if (method.isAnnotationPresent(ScriptFunction.class)) return true;
        }
        return false;
    }
}
