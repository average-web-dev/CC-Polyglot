// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Creates the GraalJS machine ({@code -Dcc-rhino.engine=graaljs}, Phase 18.2), with GraalJS in a class loader of its
 * own when the mod ships the GraalJS jars as plain resources (the default build on NeoForge and, since Phase 18.6, on
 * Fabric: option C of {@code benchmarks/graaljs/GATES.md}, {@code cc-tweaked.graaljs-bundle}).
 * <p>
 * {@code :core} only compiles against GraalJS (Phase 18.6): without the jars (an embedding that does not bundle them)
 * the machine cannot be created and Rhino still works.
 * <p>
 * NeoForge puts jar-in-jar libraries into module layers, where a GraalVM JDK's own {@code org.graalvm.*} system modules
 * clash with the bundled copies; on Fabric's class path another mod's copy of Truffle / GraalJS of another version
 * would win or mix with ours. A {@link URLClassLoader} below the mod's loader avoids both: GraalJS packages that a module of the boot layer has (a GraalVM JDK's {@code org.graalvm.word},
 * {@code com.oracle.truffle.compiler}, …) come from the JDK, every other GraalJS package from the jars, even if another
 * mod puts its own copy of GraalJS / Truffle in front of the mod's loader. Other classes come from the parent. The
 * machine's own classes ({@code dev.averagewebdev.ccrhino.core.engine.graal}) are defined by this loader too, from the
 * parent's class files, so that they link against the GraalJS classes of this loader. They may therefore only use
 * public API of the rest of the mod (another loader means another runtime package).
 * <p>
 * Where the jars come from: the system property {@value #CLASSPATH_PROPERTY} (dev runs), or the resources listed in
 * {@value #BUNDLED_INDEX} (copied to a new private directory in {@code java.io.tmpdir} on every start). Without either,
 * GraalJS is expected on the mod's own class path ({@code -PgraaljsIsolated=false} builds, tests).
 */
public final class GraalJSLoader {
    private static final Logger LOG = LoggerFactory.getLogger(GraalJSLoader.class);

    public static final String CLASSPATH_PROPERTY = "cc-rhino.graaljs.classpath";
    static final String BUNDLED_DIR = "META-INF/cc-rhino/graaljs/";
    static final String BUNDLED_INDEX = BUNDLED_DIR + "index.txt";
    private static final String MACHINE = "dev.averagewebdev.ccrhino.core.engine.graal.GraalJSMachine";
    private static final String ISOLATED_PACKAGE = "dev.averagewebdev.ccrhino.core.engine.graal.";
    private static final List<String> GRAALJS_PREFIXES = List.of("org.graalvm.", "com.oracle.truffle.", "com.oracle.svm.");
    private static final String SERVICES = "META-INF/services/";

    private static volatile @Nullable Constructor<? extends IMachine> constructor;
    private static volatile @Nullable Method withOwnBios;
    private static volatile @Nullable Method warmUp;
    private static final AtomicBoolean warmingUp = new AtomicBoolean();

    private GraalJSLoader() {
    }

    /** An {@link IMachine.Factory} for the GraalJS machine, which runs {@code bios} as the root process (tests). */
    public static IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
        try {
            return constructor().newInstance(environment, bios);
        } catch (InvocationTargetException e) {
            throw unwrap(e);
        } catch (ReflectiveOperationException e) {
            throw new MachineException("Cannot start GraalJS: " + e);
        }
    }

    /**
     * An {@link IMachine.Factory} for the GraalJS machine of a computer in the game: the ROM's bios cannot run on
     * GraalJS before Phase 18.5, so {@code bios} is ignored and the machine boots a GraalJS bios of its own.
     */
    public static IMachine createWithOwnBios(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
        constructor();
        try {
            return (IMachine) Objects.requireNonNull(withOwnBios).invoke(null, environment);
        } catch (InvocationTargetException e) {
            throw unwrap(e);
        } catch (ReflectiveOperationException e) {
            throw new MachineException("Cannot start GraalJS: " + e);
        }
    }

    /**
     * Load GraalJS and warm its shared engine up on a thread of its own ({@link IMachine.Factory#warmUp}), once. A
     * failure is only logged: the first computer then reports it.
     */
    public static void warmUpInBackground() {
        if (!warmingUp.compareAndSet(false, true)) return;
        var thread = new Thread(() -> {
            var start = System.nanoTime();
            try {
                constructor();
                Objects.requireNonNull(warmUp).invoke(null);
                LOG.info("GraalJS warmed up in {} ms", (System.nanoTime() - start) / 1_000_000);
            } catch (IOException | MachineException | ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Cannot warm GraalJS up", e);
            }
        }, "CC: Rhino GraalJS warm-up");
        thread.setDaemon(true);
        thread.start();
    }

    /** The exception a reflective call failed with, to rethrow as it is. */
    private static MachineException unwrap(InvocationTargetException e) throws IOException {
        var cause = e.getCause();
        if (cause instanceof IOException io) throw io;
        if (cause instanceof MachineException machine) return machine;
        if (cause instanceof RuntimeException runtime) throw runtime;
        if (cause instanceof Error error) throw error;
        return new MachineException("Cannot start GraalJS: " + cause);
    }

    private static Constructor<? extends IMachine> constructor() throws IOException, MachineException {
        var ctor = constructor;
        if (ctor != null) return ctor;
        synchronized (GraalJSLoader.class) {
            if (constructor == null) {
                try {
                    var type = Class.forName(MACHINE, true, loader()).asSubclass(IMachine.class);
                    withOwnBios = type.getMethod("withOwnBios", MachineEnvironment.class);
                    warmUp = type.getMethod("warmUp");
                    constructor = type.getConstructor(MachineEnvironment.class, InputStream.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    LOG.error("Cannot load the GraalJS machine", e);
                    throw new MachineException("Cannot load GraalJS: " + e);
                }
            }
            return constructor;
        }
    }

    private static ClassLoader loader() throws IOException {
        var own = GraalJSLoader.class.getClassLoader();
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
        var dir = Files.createTempDirectory("cc-rhino-graaljs-");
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
            super("cc-rhino-graaljs", urls, parent);
        }

        private boolean isOwn(String name) {
            if (name.startsWith(ISOLATED_PACKAGE)) return true;
            if (GRAALJS_PREFIXES.stream().noneMatch(name::startsWith)) return false;
            var dot = name.lastIndexOf('.');
            return !jdkPackages.contains(name.substring(0, dot));
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!isOwn(name)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                var type = findLoadedClass(name);
                if (type == null) type = name.startsWith(ISOLATED_PACKAGE) ? defineFromParent(name) : findClass(name);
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
