// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host.truffle;

import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Loads the classes of a Truffle language's runtime ({@code lang.js.JsRuntime} for JavaScript, named
 * by its {@link dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider}), with GraalJS in a class loader of its own
 * when the mod ships
 * the GraalJS jars as plain resources (the default build on NeoForge and Fabric: option C of
 * {@code benchmarks/graaljs/GATES.md} at the git tag {@code graaljs-eval}, {@code cc-tweaked.graaljs-bundle}).
 * <p>
 * {@code :core} only compiles against GraalJS: without the jars (an embedding that does not bundle them)
 * computers cannot boot.
 * <p>
 * NeoForge puts jar-in-jar libraries into module layers, where a GraalVM JDK's own {@code org.graalvm.*} system modules
 * clash with the bundled copies; on Fabric's class path another mod's copy of Truffle / GraalJS of another version
 * would win or mix with ours. A {@link URLClassLoader} below the mod's loader avoids both: GraalJS packages that a
 * module of the boot layer has (a GraalVM JDK's {@code org.graalvm.word}, {@code com.oracle.truffle.compiler}, …) come
 * from the JDK, every other GraalJS package from the jars, even if another mod puts its own copy of GraalJS / Truffle
 * in front of the mod's loader. Other classes come from the parent. The classes that use Truffle
 * ({@code lang.js} and {@code core.host.truffle}, this class aside) are defined by this loader too, from
 * the parent's class files, so that they link against the GraalJS classes of this loader. They may therefore only use
 * public API of the rest of the mod (another loader means another runtime package), such as the language-neutral host
 * ({@code core.host}), which the parent loads.
 * <p>
 * Where the jars come from: the system property {@value #CLASSPATH_PROPERTY} (dev runs), or the resources listed in
 * {@value #BUNDLED_INDEX} (copied to a new private directory in {@code java.io.tmpdir} on every start). Without either,
 * GraalJS is expected on the mod's own class path ({@code -PgraaljsIsolated=false} builds, tests).
 */
public final class TruffleLoader {
    private static final Logger LOG = LoggerFactory.getLogger(TruffleLoader.class);

    public static final String CLASSPATH_PROPERTY = "cc-polyglot.graaljs.classpath";
    static final String BUNDLED_DIR = "META-INF/cc-polyglot/graaljs/";
    static final String BUNDLED_INDEX = BUNDLED_DIR + "index.txt";
    /** The package prefixes this loader defines itself, the runtimes' ones added by {@link #runtime}. */
    private static final Set<String> isolatedPackages = ConcurrentHashMap.newKeySet();
    /** The providers in those packages, which the mod's loader loads (its {@code ServiceLoader}). */
    private static final Set<String> providers = ConcurrentHashMap.newKeySet();

    static {
        isolatedPackages.add(TruffleLoader.class.getPackageName() + ".");
    }
    private static final List<String> GRAALJS_PREFIXES = List.of("org.graalvm.", "com.oracle.truffle.", "com.oracle.svm.");
    private static final String SERVICES = "META-INF/services/";

    private static volatile @Nullable ClassLoader loader;
    private static final Set<String> warmingUp = ConcurrentHashMap.newKeySet();

    private TruffleLoader() {
    }

    /**
     * Create an instance of {@code className}, loaded with Truffle, through its public constructor that takes the
     * computer's environment.
     *
     * @param provider    The language's provider, loaded by the mod's loader.
     * @param className   The class, which must not be loaded by the mod's loader. Its package and subpackages, except
     *                    {@code provider}, are loaded with Truffle.
     * @param type        What it implements (a type of the mod's loader).
     * @param environment The computer's environment.
     * @param <T>         What it implements.
     * @return The instance.
     * @throws MachineException If GraalJS cannot be loaded, or the constructor failed with one.
     */
    public static <T> T create(Class<?> provider, String className, Class<T> type, MachineEnvironment environment) throws MachineException {
        runtime(provider, className);
        Constructor<? extends T> constructor;
        try {
            constructor = load(className).asSubclass(type).getConstructor(MachineEnvironment.class);
        } catch (IOException | ReflectiveOperationException | ClassCastException | LinkageError e) {
            LOG.error("Cannot load {}", className, e);
            throw new MachineException("Cannot load GraalJS: " + e);
        }
        try {
            return constructor.newInstance(environment);
        } catch (InvocationTargetException e) {
            throw unwrap(e);
        } catch (ReflectiveOperationException e) {
            throw new MachineException("Cannot start GraalJS: " + e);
        }
    }

    /**
     * Load GraalJS and call the static {@code warmUp()} of {@code className} on a thread of its own, once per class
     * ({@link dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider#warmUp}). A failure is only logged: the
     * first computer then reports it.
     *
     * @param provider  The language's provider, loaded by the mod's loader.
     * @param className The runtime class, as for {@link #create}.
     */
    public static void warmUpInBackground(Class<?> provider, String className) {
        runtime(provider, className);
        if (!warmingUp.add(className)) return;
        var thread = new Thread(() -> {
            var start = System.nanoTime();
            try {
                load(className).getMethod("warmUp").invoke(null);
                LOG.info("GraalJS warmed up in {} ms", (System.nanoTime() - start) / 1_000_000);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Cannot warm GraalJS up", e);
            }
        }, "CC: Polyglot GraalJS warm-up");
        thread.setDaemon(true);
        thread.start();
    }

    /** Define the package tree of the runtime {@code className} with Truffle, except {@code provider}. */
    private static void runtime(Class<?> provider, String className) {
        var dot = className.lastIndexOf('.');
        if (dot <= 0) throw new IllegalArgumentException(className + " has no package");
        providers.add(provider.getName());
        isolatedPackages.add(className.substring(0, dot + 1));
    }

    /** The exception a reflective call failed with, to rethrow as it is. */
    private static MachineException unwrap(InvocationTargetException e) {
        var cause = e.getCause();
        if (cause instanceof MachineException machine) return machine;
        if (cause instanceof RuntimeException runtime) throw runtime;
        if (cause instanceof Error error) throw error;
        return new MachineException("Cannot start GraalJS: " + cause);
    }

    private static Class<?> load(String className) throws IOException, ClassNotFoundException {
        if (!isolated(className)) throw new IllegalArgumentException(className + " is not loaded with Truffle");
        return Class.forName(className, true, loader());
    }

    private static ClassLoader loader() throws IOException {
        var current = loader;
        if (current != null) return current;
        synchronized (TruffleLoader.class) {
            if (loader == null) loader = createLoader();
            return loader;
        }
    }

    /** Whether the isolating loader defines {@code name} itself from the parent's class files. */
    private static boolean isolated(String name) {
        if (name.startsWith(TruffleLoader.class.getName())) return false;
        var nested = name.indexOf('$');
        if (providers.contains(nested < 0 ? name : name.substring(0, nested))) return false;
        for (var prefix : isolatedPackages) {
            if (name.startsWith(prefix)) return true;
        }
        return false;
    }

    private static ClassLoader createLoader() throws IOException {
        var own = TruffleLoader.class.getClassLoader();
        var jars = jars(own);
        if (jars.isEmpty()) {
            LOG.info("GraalJS from the mod's class path ({})", own);
            return own;
        }
        LOG.info("GraalJS in its own class loader: {} jars, parent {}", jars.size(), own);
        return new IsolatingLoader(jars.toArray(URL[]::new), own);
    }

    private static List<URL> jars(ClassLoader own) throws IOException {
        var urls = new ArrayList<URL>();
        var property = System.getProperty(CLASSPATH_PROPERTY);
        if (property != null && !property.isBlank()) {
            for (var path : property.split(File.pathSeparator, -1)) {
                if (!path.isBlank()) urls.add(Path.of(path).toUri().toURL());
            }
            return urls;
        }

        String index;
        try (var stream = own.getResourceAsStream(BUNDLED_INDEX)) {
            if (stream == null) return urls;
            index = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        // A fresh directory per JVM, readable by its owner only: a fixed, shared directory in java.io.tmpdir would let
        // other users of the machine plant jars that the next start loads.
        var start = System.nanoTime();
        var dir = Files.createTempDirectory("cc-polyglot-graaljs-");
        dir.toFile().deleteOnExit();
        for (var name : index.split("\n", -1)) {
            name = name.strip();
            if (name.isEmpty()) continue;
            if (name.contains("/") || name.contains("\\") || name.startsWith(".")) throw new IOException("Bad jar name " + name);
            var target = dir.resolve(name);
            try (var jar = own.getResourceAsStream(BUNDLED_DIR + name)) {
                if (jar == null) throw new IOException("Missing bundled jar " + name);
                Files.copy(jar, target);
            }
            // Best effort: Windows keeps jars open by a class loader locked.
            target.toFile().deleteOnExit();
            urls.add(target.toUri().toURL());
        }
        LOG.info("Extracted {} GraalJS jars to {} in {} ms", urls.size(), dir, (System.nanoTime() - start) / 1_000_000);
        return urls;
    }

    /** GraalJS from the jars (or the JDK), everything else from the parent (see the class comment). */
    private static final class IsolatingLoader extends URLClassLoader {
        static {
            registerAsParallelCapable();
        }

        private final Set<String> jdkPackages = ModuleLayer.boot().modules().stream()
            .flatMap(module -> module.getPackages().stream())
            .collect(Collectors.toUnmodifiableSet());

        IsolatingLoader(URL[] urls, ClassLoader parent) {
            super("cc-polyglot-graaljs", urls, parent);
        }

        private boolean isOwn(String name) {
            if (isolated(name)) return true;
            if (GRAALJS_PREFIXES.stream().noneMatch(name::startsWith)) return false;
            var dot = name.lastIndexOf('.');
            return !jdkPackages.contains(name.substring(0, dot));
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!isOwn(name)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                var type = findLoadedClass(name);
                if (type == null) type = isolated(name) ? defineFromParent(name) : findClass(name);
                if (resolve) resolveClass(type);
                return type;
            }
        }

        private Class<?> defineFromParent(String name) throws ClassNotFoundException {
            try (var stream = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (stream == null) throw new ClassNotFoundException(name);
                var bytes = stream.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }

        // Service files and other resources of the jars come first; service files only from the jars, so that Truffle
        // does not see another mod's languages or providers.
        @Override
        public @Nullable URL getResource(String name) {
            var own = findResource(name);
            return own != null ? own : super.getResource(name);
        }

        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            if (name.startsWith(SERVICES)) return findResources(name);
            var all = new ArrayList<URL>(Collections.list(findResources(name)));
            for (var url : Collections.list(getParent().getResources(name))) {
                if (!all.contains(url)) all.add(url);
            }
            return Collections.enumeration(all);
        }
    }
}
