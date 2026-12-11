// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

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
 * Loads a language's runtime with the library it is built on (GraalJS, Cobalt, an addon's interpreter) in a class
 * loader of its own, so that the library neither clashes with another mod's copy of it nor ends up in a module layer
 * where a GraalVM JDK has its own (option C of {@code benchmarks/graaljs/GATES.md} at the git tag
 * {@code graaljs-eval}).
 * <p>
 * The mod ships the library's jars as plain resources under {@code META-INF/cc-polyglot/<id>/}, listed in its
 * {@code index.txt} ({@code cc-tweaked.isolated-libraries}). They are copied to a new private directory in
 * {@code java.io.tmpdir} on the first use. Dev runs name them with the system property
 * {@code cc-polyglot.<id>.classpath} instead. Without either, the library is expected on the mod's own class path
 * (tests, an embedding that puts it there): then nothing is isolated.
 * <p>
 * The loader takes the library's packages from the jars, unless a module of the boot layer has the package (a GraalVM
 * JDK's {@code org.graalvm.word}, …), even if another mod puts its own copy in front of the mod's loader. The runtime's
 * package tree (the package of the class given to {@link #create}, without the provider) and the packages added with
 * {@link #isolate} are defined by this loader too, from the parent's class files, so that they link against the
 * library of this loader. They may therefore only use public API of the rest of the mod (another loader means another
 * runtime package), such as this package, which the parent loads. Everything else comes from the parent. Service files
 * come only from the jars, so that the library does not see another mod's providers.
 */
public final class IsolatedLoader {
    private static final Logger LOG = LoggerFactory.getLogger(IsolatedLoader.class);
    private static final String SERVICES = "META-INF/services/";

    private final String id;
    private final String name;
    private final List<String> libraryPrefixes;
    /** The package prefixes this loader defines from the parent's class files. */
    private final Set<String> isolatedPackages = ConcurrentHashMap.newKeySet();
    /** Classes in those packages that the parent loads all the same (the providers). */
    private final Set<String> excluded = ConcurrentHashMap.newKeySet();
    private final Set<String> warmingUp = ConcurrentHashMap.newKeySet();
    private volatile @Nullable ClassLoader loader;

    /**
     * @param id              The library's id: the resource directory {@code META-INF/cc-polyglot/<id>/} and the
     *                        system property {@code cc-polyglot.<id>.classpath}.
     * @param name            The library's name, for messages.
     * @param libraryPrefixes The library's package prefixes ({@code "org.squiddev.cobalt."}).
     */
    public IsolatedLoader(String id, String name, List<String> libraryPrefixes) {
        if (!id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Bad library id " + id);
        this.id = id;
        this.name = name;
        this.libraryPrefixes = List.copyOf(libraryPrefixes);
    }

    /** The system property that names the library's jars (dev runs). */
    public String classpathProperty() {
        return "cc-polyglot." + id + ".classpath";
    }

    private String bundledDir() {
        return "META-INF/cc-polyglot/" + id + "/";
    }

    /**
     * Define the package tree of {@code packageName} with the library too (the Truffle host for GraalJS). Before the
     * first {@link #create}.
     *
     * @param packageName The package.
     * @param except      Classes of it that the parent loads all the same.
     * @return This loader.
     */
    public IsolatedLoader isolate(String packageName, Class<?>... except) {
        isolatedPackages.add(packageName + ".");
        for (var type : except) excluded.add(type.getName());
        return this;
    }

    /**
     * Create an instance of {@code className}, loaded with the library, through its public constructor that takes the
     * computer's environment.
     *
     * @param provider    The language's provider, loaded by the mod's loader.
     * @param className   The class, which must not be loaded by the mod's loader. Its package and subpackages, except
     *                    {@code provider}, are loaded with the library.
     * @param type        What it implements (a type of the mod's loader).
     * @param environment The computer's environment.
     * @param <T>         What it implements.
     * @return The instance.
     * @throws MachineException If the library cannot be loaded, or the constructor failed with one.
     */
    public <T> T create(Class<?> provider, String className, Class<T> type, MachineEnvironment environment) throws MachineException {
        runtime(provider, className);
        Constructor<? extends T> constructor;
        try {
            constructor = load(className).asSubclass(type).getConstructor(MachineEnvironment.class);
        } catch (IOException | ReflectiveOperationException | ClassCastException | LinkageError e) {
            LOG.error("Cannot load {}", className, e);
            throw new MachineException("Cannot load " + name + ": " + e);
        }
        try {
            return constructor.newInstance(environment);
        } catch (InvocationTargetException e) {
            throw unwrap(e);
        } catch (ReflectiveOperationException e) {
            throw new MachineException("Cannot start " + name + ": " + e);
        }
    }

    /**
     * Load the library and call the static {@code warmUp()} of {@code className} on a thread of its own, once per
     * class ({@link dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider#warmUp}). A failure is only logged: the
     * first computer then reports it.
     *
     * @param provider  The language's provider, loaded by the mod's loader.
     * @param className The runtime class, as for {@link #create}.
     */
    public void warmUpInBackground(Class<?> provider, String className) {
        runtime(provider, className);
        if (!warmingUp.add(className)) return;
        var thread = new Thread(() -> {
            var start = System.nanoTime();
            try {
                load(className).getMethod("warmUp").invoke(null);
                LOG.info("{} warmed up in {} ms", name, (System.nanoTime() - start) / 1_000_000);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Cannot warm {} up", name, e);
            }
        }, "CC: Polyglot " + name + " warm-up");
        thread.setDaemon(true);
        thread.start();
    }

    /** Define the package tree of the runtime {@code className} with the library, except {@code provider}. */
    private void runtime(Class<?> provider, String className) {
        var dot = className.lastIndexOf('.');
        if (dot <= 0) throw new IllegalArgumentException(className + " has no package");
        excluded.add(provider.getName());
        isolatedPackages.add(className.substring(0, dot + 1));
    }

    /** The exception a reflective call failed with, to rethrow as it is. */
    private MachineException unwrap(InvocationTargetException e) {
        var cause = e.getCause();
        if (cause instanceof MachineException machine) return machine;
        if (cause instanceof RuntimeException runtime) throw runtime;
        if (cause instanceof Error error) throw error;
        return new MachineException("Cannot start " + name + ": " + cause);
    }

    /** Load {@code className}, one of the isolated classes, with the library. */
    Class<?> load(String className) throws IOException, ClassNotFoundException {
        if (!isolated(className)) throw new IllegalArgumentException(className + " is not loaded with " + name);
        return Class.forName(className, true, loader());
    }

    private ClassLoader loader() throws IOException {
        var current = loader;
        if (current != null) return current;
        synchronized (this) {
            if (loader == null) loader = createLoader();
            return loader;
        }
    }

    /** Whether the isolating loader defines {@code className} itself from the parent's class files. */
    private boolean isolated(String className) {
        var nested = className.indexOf('$');
        if (excluded.contains(nested < 0 ? className : className.substring(0, nested))) return false;
        for (var prefix : isolatedPackages) {
            if (className.startsWith(prefix)) return true;
        }
        return false;
    }

    private ClassLoader createLoader() throws IOException {
        var own = IsolatedLoader.class.getClassLoader();
        var jars = jars(own);
        if (jars.isEmpty()) {
            LOG.info("{} from the mod's class path ({})", name, own);
            return own;
        }
        LOG.info("{} in its own class loader: {} jars, parent {}", name, jars.size(), own);
        return new Isolating(this, jars.toArray(URL[]::new), own);
    }

    private List<URL> jars(ClassLoader own) throws IOException {
        var urls = new ArrayList<URL>();
        var property = System.getProperty(classpathProperty());
        if (property != null && !property.isBlank()) {
            for (var path : property.split(File.pathSeparator, -1)) {
                if (!path.isBlank()) urls.add(Path.of(path).toUri().toURL());
            }
            return urls;
        }

        String index;
        try (var stream = own.getResourceAsStream(bundledDir() + "index.txt")) {
            if (stream == null) return urls;
            index = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        // A fresh directory per JVM, readable by its owner only: a fixed, shared directory in java.io.tmpdir would let
        // other users of the machine plant jars that the next start loads.
        var start = System.nanoTime();
        var dir = Files.createTempDirectory("cc-polyglot-" + id + "-");
        dir.toFile().deleteOnExit();
        for (var jarName : index.split("\n", -1)) {
            jarName = jarName.strip();
            if (jarName.isEmpty()) continue;
            if (jarName.contains("/") || jarName.contains("\\") || jarName.startsWith(".")) {
                throw new IOException("Bad jar name " + jarName);
            }
            var target = dir.resolve(jarName);
            try (var jar = own.getResourceAsStream(bundledDir() + jarName)) {
                if (jar == null) throw new IOException("Missing bundled jar " + jarName);
                Files.copy(jar, target);
            }
            // Best effort: Windows keeps jars open by a class loader locked.
            target.toFile().deleteOnExit();
            urls.add(target.toUri().toURL());
        }
        LOG.info("Extracted {} {} jars to {} in {} ms", urls.size(), name, dir, (System.nanoTime() - start) / 1_000_000);
        return urls;
    }

    /** The library from the jars (or the JDK), everything else from the parent (see the class comment). */
    private static final class Isolating extends URLClassLoader {
        static {
            registerAsParallelCapable();
        }

        private final IsolatedLoader owner;
        private final Set<String> jdkPackages = ModuleLayer.boot().modules().stream()
            .flatMap(module -> module.getPackages().stream())
            .collect(Collectors.toUnmodifiableSet());

        Isolating(IsolatedLoader owner, URL[] urls, ClassLoader parent) {
            super("cc-polyglot-" + owner.id, urls, parent);
            this.owner = owner;
        }

        private boolean isOwn(String className) {
            if (owner.isolated(className)) return true;
            if (owner.libraryPrefixes.stream().noneMatch(className::startsWith)) return false;
            var dot = className.lastIndexOf('.');
            return !jdkPackages.contains(className.substring(0, dot));
        }

        @Override
        protected Class<?> loadClass(String className, boolean resolve) throws ClassNotFoundException {
            if (!isOwn(className)) return super.loadClass(className, resolve);
            synchronized (getClassLoadingLock(className)) {
                var type = findLoadedClass(className);
                if (type == null) type = owner.isolated(className) ? defineFromParent(className) : findClass(className);
                if (resolve) resolveClass(type);
                return type;
            }
        }

        private Class<?> defineFromParent(String className) throws ClassNotFoundException {
            try (var stream = getParent().getResourceAsStream(className.replace('.', '/') + ".class")) {
                if (stream == null) throw new ClassNotFoundException(className);
                var bytes = stream.readAllBytes();
                return defineClass(className, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(className, e);
            }
        }

        // Service files and other resources of the jars come first; service files only from the jars.
        @Override
        public @Nullable URL getResource(String resource) {
            var own = findResource(resource);
            return own != null ? own : super.getResource(resource);
        }

        @Override
        public Enumeration<URL> getResources(String resource) throws IOException {
            if (resource.startsWith(SERVICES)) return findResources(resource);
            var all = new ArrayList<URL>(Collections.list(findResources(resource)));
            for (var url : Collections.list(getParent().getResources(resource))) {
                if (!all.contains(url)) all.add(url);
            }
            return Collections.enumeration(all);
        }
    }
}
