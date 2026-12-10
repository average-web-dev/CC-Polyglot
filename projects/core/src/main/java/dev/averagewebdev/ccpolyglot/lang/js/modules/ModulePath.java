// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.modules;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.ProviderMismatchException;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * A path of a computer's file system as GraalJS's module loader sees it ({@link ModuleFileSystem}): always
 * {@code /}-separated and rooted at the computer's root, whatever the host's file system is, so a module's URI is
 * {@code file:///rom/lib/fs.js} on every OS. It is only a value: it reaches no host file.
 * <p>
 * Its last name may carry a query ({@code prog.js?v=2}), as in Node: the same file, but another module (a fresh
 * instance). The query is part of the path (and of its URI), not of the {@linkplain #computerPath file}. Inside the
 * path it is written {@code prog.js%3Fv=2} ({@link #QUERY_MARK}): Truffle turns module paths into host paths
 * ({@code Paths.get(path.toString())}, to look for its internal resources), and {@code ?} is no path character on
 * Windows. {@link #toUri} writes the query as a URI query again.
 */
public final class ModulePath implements Path {
    static final String SEPARATOR = "/";
    static final ModulePath ROOT = new ModulePath(true, new String[0]);
    private static final ModulePath EMPTY = new ModulePath(false, new String[0]);

    private final boolean absolute;
    private final String[] names;

    private ModulePath(boolean absolute, String[] names) {
        this.absolute = absolute;
        this.names = names;
    }

    /** Parse a {@code /}-separated path ({@code \} counts as a separator too, empty segments are dropped). */
    public static ModulePath of(String path) {
        path = path.replace(QUERY, QUERY_MARK);
        var absolute = path.startsWith("/") || path.startsWith("\\");
        var names = Arrays.stream(path.split("[/\\\\]+")).filter(s -> !s.isEmpty()).toArray(String[]::new);
        if (names.length == 0) return absolute ? ROOT : EMPTY;
        return new ModulePath(absolute, names);
    }

    /** The path of a {@code file:} URI, or {@code null} for another scheme. */
    static @Nullable ModulePath of(URI uri) {
        if (!"file".equals(uri.getScheme()) || uri.getPath() == null) return null;
        var query = uri.getQuery();
        return of(query == null ? uri.getPath() : uri.getPath() + QUERY + query);
    }

    public static final String QUERY = "?";
    /** How a query starts inside a path: the URL encoding of {@code ?}, which every host OS allows in a file name. */
    static final String QUERY_MARK = "%3F";

    /** The computer's form of this path's file: no leading slash, no query ({@code rom/lib/fs.js}). */
    public String computerPath() {
        var names = normalizedNames();
        if (!names.isEmpty()) {
            var last = names.getLast();
            var query = last.indexOf(QUERY_MARK);
            if (query >= 0) names.set(names.size() - 1, last.substring(0, query));
        }
        return String.join(SEPARATOR, names);
    }

    /** The query of the last name ({@code ?v=2}), or the empty string. */
    public String query() {
        if (names.length == 0) return "";
        var last = names[names.length - 1];
        var query = last.indexOf(QUERY_MARK);
        return query < 0 ? "" : QUERY + last.substring(query + QUERY_MARK.length());
    }

    private List<String> normalizedNames() {
        var out = new ArrayList<String>();
        for (var name : names) {
            if (name.equals(".")) continue;
            if (name.equals("..")) {
                if (!out.isEmpty() && !out.getLast().equals("..")) {
                    out.removeLast();
                } else if (!absolute) {
                    out.add(name);
                }
                continue;
            }
            out.add(name);
        }
        return out;
    }

    private static ModulePath cast(Path other) {
        if (other instanceof ModulePath path) return path;
        throw new ProviderMismatchException();
    }

    @Override
    public FileSystem getFileSystem() {
        return Paths.INSTANCE;
    }

    @Override
    public boolean isAbsolute() {
        return absolute;
    }

    @Override
    public @Nullable Path getRoot() {
        return absolute ? ROOT : null;
    }

    @Override
    public @Nullable Path getFileName() {
        return names.length == 0 ? null : new ModulePath(false, new String[]{ names[names.length - 1] });
    }

    @Override
    public @Nullable Path getParent() {
        if (names.length == 0) return null;
        if (names.length == 1) return absolute ? ROOT : null;
        return new ModulePath(absolute, Arrays.copyOf(names, names.length - 1));
    }

    @Override
    public int getNameCount() {
        return names.length;
    }

    @Override
    public Path getName(int index) {
        if (index < 0 || index >= names.length) throw new IllegalArgumentException();
        return new ModulePath(false, new String[]{ names[index] });
    }

    @Override
    public Path subpath(int beginIndex, int endIndex) {
        if (beginIndex < 0 || endIndex > names.length || beginIndex >= endIndex) throw new IllegalArgumentException();
        return new ModulePath(false, Arrays.copyOfRange(names, beginIndex, endIndex));
    }

    @Override
    public boolean startsWith(Path other) {
        var path = cast(other);
        if (path.absolute != absolute || path.names.length > names.length) return false;
        for (var i = 0; i < path.names.length; i++) {
            if (!path.names[i].equals(names[i])) return false;
        }
        return true;
    }

    @Override
    public boolean endsWith(Path other) {
        var path = cast(other);
        if (path.absolute) return equals(path);
        if (path.names.length > names.length) return false;
        var offset = names.length - path.names.length;
        for (var i = 0; i < path.names.length; i++) {
            if (!path.names[i].equals(names[offset + i])) return false;
        }
        return true;
    }

    @Override
    public Path normalize() {
        return new ModulePath(absolute, normalizedNames().toArray(String[]::new));
    }

    @Override
    public Path resolve(Path other) {
        var path = cast(other);
        if (path.absolute) return path;
        if (path.names.length == 0) return this;
        var joined = Arrays.copyOf(names, names.length + path.names.length);
        System.arraycopy(path.names, 0, joined, names.length, path.names.length);
        return new ModulePath(absolute, joined);
    }

    @Override
    public Path relativize(Path other) {
        var path = cast(other);
        if (path.absolute != absolute) throw new IllegalArgumentException("Cannot relativize " + other + " against " + this);
        var common = 0;
        while (common < names.length && common < path.names.length && names[common].equals(path.names[common])) common++;
        var out = new ArrayList<String>();
        for (var i = common; i < names.length; i++) out.add("..");
        out.addAll(Arrays.asList(path.names).subList(common, path.names.length));
        return new ModulePath(false, out.toArray(String[]::new));
    }

    @Override
    public URI toUri() {
        try {
            var path = "/" + String.join(SEPARATOR, names);
            var query = path.lastIndexOf(QUERY_MARK);
            // An empty authority: file:///rom/lib/fs.js, as GraalJS writes file URIs.
            return query < 0 || path.indexOf('/', query) >= 0 ? new URI("file", "", path, null, null)
                : new URI("file", "", path.substring(0, query), path.substring(query + QUERY_MARK.length()), null);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Path toAbsolutePath() {
        return absolute ? this : ROOT.resolve(this);
    }

    @Override
    public Path toRealPath(LinkOption... options) {
        throw new UnsupportedOperationException("ModuleFileSystem.toRealPath resolves paths");
    }

    @Override
    public WatchKey register(WatchService watcher, WatchEvent.Kind<?>[] events, WatchEvent.Modifier... modifiers) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int compareTo(Path other) {
        return toString().compareTo(cast(other).toString());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ModulePath path && path.absolute == absolute && Arrays.equals(path.names, names);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(names) * 31 + (absolute ? 1 : 0);
    }

    @Override
    public String toString() {
        var joined = String.join(SEPARATOR, names);
        return absolute ? "/" + joined : joined;
    }

    /** The {@link FileSystem} a {@link ModulePath} names: only its separator; it opens nothing. */
    private static final class Paths extends FileSystem {
        static final Paths INSTANCE = new Paths();

        @Override
        public FileSystemProvider provider() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close() {
        }

        @Override
        public boolean isOpen() {
            return true;
        }

        @Override
        public boolean isReadOnly() {
            return true;
        }

        @Override
        public String getSeparator() {
            return SEPARATOR;
        }

        @Override
        public Iterable<Path> getRootDirectories() {
            return List.of(ROOT);
        }

        @Override
        public Iterable<FileStore> getFileStores() {
            return List.of();
        }

        @Override
        public Set<String> supportedFileAttributeViews() {
            return Set.of("basic");
        }

        @Override
        public Path getPath(String first, String... more) {
            return of(more.length == 0 ? first : first + SEPARATOR + String.join(SEPARATOR, more));
        }

        @Override
        public PathMatcher getPathMatcher(String syntaxAndPattern) {
            throw new UnsupportedOperationException();
        }

        @Override
        public UserPrincipalLookupService getUserPrincipalLookupService() {
            throw new UnsupportedOperationException();
        }

        @Override
        public WatchService newWatchService() throws IOException {
            throw new UnsupportedOperationException();
        }
    }
}
