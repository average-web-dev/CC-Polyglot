// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.core.computer;

import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.JarMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A basic implementation of {@link ComputerEnvironment} and {@link GlobalEnvironment}, suitable for a context which
 * will only run a single computer.
 */
public class BasicEnvironment implements ComputerEnvironment, GlobalEnvironment {
    private final WritableMount mount;
    private int day;
    private double timeOfDay;

    public BasicEnvironment() {
        this(new MemoryMount());
    }

    public BasicEnvironment(WritableMount mount) {
        this.mount = mount;
    }

    @Override
    public WritableMount createRootMount() {
        return mount;
    }

    /** Set the world's day and time of day (hours) the computer sees; both start at 0. */
    public void setWorldTime(int day, double timeOfDay) {
        this.day = day;
        this.timeOfDay = timeOfDay;
    }

    @Override
    public int getDay() {
        return day;
    }

    @Override
    public double getTimeOfDay() {
        return timeOfDay;
    }

    @Override
    public MetricsObserver getMetrics() {
        return MetricsObserver.discard();
    }

    @Override
    public String getHostString() {
        return "CC: Polyglot 1.0 (Test environment)";
    }

    @Override
    public String getUserAgent() {
        return "CC: Polyglot/1.0";
    }

    @Override
    public Mount createResourceMount(String domain, String subPath) {
        var path = "data/" + domain + "/" + subPath;
        // Prefer the processed resources on the classpath: they contain the ROM transpiled from TypeScript, which the
        // source resource folders do not.
        var url = ComputerContext.class.getClassLoader().getResource(path);
        if (url != null && url.getProtocol().equals("file")) {
            try {
                var dir = Path.of(url.toURI());
                if (Files.isDirectory(dir)) return new FileMount(dir);
            } catch (URISyntaxException e) {
                // Fall back to locating the mount below.
            }
        }
        return createMount(ComputerContext.class, path, "main");
    }

    @Override
    public InputStream createResourceFile(String domain, String subPath) {
        return ComputerContext.class.getClassLoader().getResourceAsStream("data/" + domain + "/" + subPath);
    }

    public static Mount createMount(Class<?> klass, String path, String fallback) {
        var file = getContainingFile(klass);

        if (file.isFile()) {
            try {
                return new JarMount(file, path);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        } else {
            var wholeFile = new File(file, path);

            // If we don't exist, walk up the tree looking for resource folders
            var baseFile = file;
            while (baseFile != null && !wholeFile.exists()) {
                baseFile = baseFile.getParentFile();
                wholeFile = new File(baseFile, "src/" + fallback + "/resources/" + path);
            }

            if (!wholeFile.exists()) throw new IllegalStateException("Cannot find ROM mount at " + file);

            return new FileMount(wholeFile.toPath());
        }
    }

    private static File getContainingFile(Class<?> klass) {
        var path = klass.getProtectionDomain().getCodeSource().getLocation().getPath();
        var bangIndex = path.indexOf("!");

        // Plain old file, so step up from dev.averagewebdev.ccpolyglot.
        if (bangIndex < 0) return new File(path);

        path = path.substring(0, bangIndex);
        URL url;
        try {
            url = new URL(path);
        } catch (MalformedURLException e) {
            throw new IllegalStateException(e);
        }

        try {
            return new File(url.toURI());
        } catch (URISyntaxException e) {
            return new File(url.getPath());
        }
    }
}
