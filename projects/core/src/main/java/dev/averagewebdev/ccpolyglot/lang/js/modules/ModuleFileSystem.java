// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.modules;

import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AccessMode;
import java.nio.file.DirectoryStream;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.ReadOnlyFileSystemException;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The polyglot file system of a GraalJS process (Phase 18.3, part of the JS binding): what GraalJS's module loader
 * (native ES modules) reads modules from. It is a read-only view of the computer's own {@link FileSystem} (its mounts,
 * nothing of the host) plus the sources the binding makes up: the native modules as ES modules and the ES module
 * faces of CommonJS files ({@link Resolver#source}). Nothing can be written, created, deleted, moved or linked, also
 * where the computer's mount is writable: programs write files through {@code fs}, not through the loader. Paths are
 * {@link ModulePath}s, the same on every host OS.
 * <p>
 * GraalJS hands a bare specifier ({@code import 'fs'}) to the file system as a relative path; this is where it is
 * resolved ({@link Resolver#bare}): a ROM core module, a native module, a module on {@code require.paths}. Relative and
 * absolute specifiers arrive as absolute paths; a path names the file itself, the file with {@code .js}, or the
 * directory's {@code index.js} ({@link #locate}).
 */
public final class ModuleFileSystem implements org.graalvm.polyglot.io.FileSystem {
    private static final FileTime EPOCH = FileTime.fromMillis(0);
    /** Where bare specifiers that resolve to nothing point: no file is ever there. */
    private static final String UNRESOLVED = "@unresolved";

    /** What the binding decides. */
    public interface Resolver {
        /** The absolute path ({@code /rom/lib/fs.js}) a bare specifier names, or {@code null} if it names nothing. */
        @Nullable String bare(String specifier);

        /** The made-up source at a computer path (a native module), or {@code null} if no module is made up there. */
        @Nullable String generated(String path);

        /**
         * What the loader reads from the file at {@code path} (a computer path, no query) holding {@code bytes}: the
         * bytes as they are (an ES module, JSON), or the source of an ES module standing for it (a CommonJS module).
         */
        byte[] source(String path, byte[] bytes) throws IOException;
    }

    private final @Nullable FileSystem fileSystem;
    private final Resolver resolver;

    public ModuleFileSystem(@Nullable FileSystem fileSystem, Resolver resolver) {
        this.fileSystem = fileSystem;
        this.resolver = resolver;
    }

    // ── Paths ────────────────────────────────────────────────────────────────────

    @Override
    public Path parsePath(URI uri) {
        // node:util reaches us as a URI: it names a ROM core module, like the bare specifier.
        if (NODE_SCHEME.equals(uri.getScheme())) return toAbsolutePath(ModulePath.of(uri.toString()));
        var path = ModulePath.of(uri);
        if (path == null) throw new UnsupportedOperationException("Only file: URIs name modules: " + uri.getScheme());
        return path;
    }

    private static final String NODE_SCHEME = "node";

    @Override
    public Path parsePath(String path) {
        return ModulePath.of(path);
    }

    @Override
    public Path toAbsolutePath(Path path) {
        if (path.isAbsolute()) return path;
        var resolved = resolver.bare(path.toString());
        return resolved == null ? ModulePath.ROOT.resolve(ModulePath.of(UNRESOLVED)).resolve(path) : ModulePath.of(resolved);
    }

    @Override
    public Path toRealPath(Path path, LinkOption... options) throws IOException {
        Path absolute = path;
        if (!path.isAbsolute()) {
            var resolved = resolver.bare(path.toString());
            if (resolved == null) throw new NoSuchFileException(path.toString(), null, "Cannot find module");
            absolute = ModulePath.of(resolved);
        }
        return locate((ModulePath) absolute.normalize());
    }

    /**
     * The module file a path names: the file itself, the file with {@code .js}, or the directory's {@code index.js}
     * (the query stays on it). Every operation goes by it: GraalJS asks whether {@code ./dep} exists before it
     * canonicalises it.
     */
    public ModulePath locate(ModulePath path) throws IOException {
        var file = path.computerPath();
        var query = path.query();
        if (exactKind(file) == Kind.FILE) return path;
        if (exactKind(file + ".js") == Kind.FILE) return ModulePath.of("/" + file + ".js" + query);
        if (exactKind(file + "/index.js") == Kind.FILE) return ModulePath.of("/" + file + "/index.js" + query);
        throw new NoSuchFileException(path.toString(), null, "Cannot find module");
    }

    /** The module file {@code path} names ({@link #locate}), or {@code null}. */
    private @Nullable ModulePath target(Path path) {
        try {
            return locate((ModulePath) toAbsolutePath(path).normalize());
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public void setCurrentWorkingDirectory(Path currentWorkingDirectory) {
        // Relative paths are always relative to the root: the loader resolves module ids itself.
    }

    @Override
    public String getSeparator() {
        return ModulePath.SEPARATOR;
    }

    @Override
    public String getPathSeparator() {
        return ":";
    }

    @Override
    public Charset getEncoding(Path path) {
        return StandardCharsets.UTF_8;
    }

    @Override
    public Path getTempDirectory() {
        throw new UnsupportedOperationException("No temporary directory");
    }

    // ── Reading ──────────────────────────────────────────────────────────────────

    private enum Kind { FILE, DIRECTORY }

    /** The file a path names: a relative path is a bare specifier, resolved as by {@link #toAbsolutePath}. */
    private String computerPath(Path path) {
        if (!(path instanceof ModulePath)) throw new IllegalArgumentException("Not a module path: " + path);
        return ((ModulePath) toAbsolutePath(path).normalize()).computerPath();
    }

    private Kind kindOf(Path path) throws IOException {
        if (target(path) != null) return Kind.FILE;
        var kind = exactKind(computerPath(path));
        if (kind == null) throw new NoSuchFileException(path.toString());
        return kind;
    }

    /** What is at the computer path {@code name} itself, or {@code null}. */
    private @Nullable Kind exactKind(String name) {
        if (name.equals(UNRESOLVED) || name.startsWith(UNRESOLVED + "/")) return null;
        if (resolver.generated(name) != null) return Kind.FILE;
        var fileSystem = this.fileSystem;
        if (fileSystem == null) return name.isEmpty() ? Kind.DIRECTORY : null;
        return RomCache.get(fileSystem, name, "kind", () -> {
            try {
                if (!fileSystem.exists(name)) return null;
                return fileSystem.isDir(name) ? Kind.DIRECTORY : Kind.FILE;
            } catch (FileSystemException e) {
                return null;
            }
        });
    }

    @Override
    public void checkAccess(Path path, Set<? extends AccessMode> modes, LinkOption... options) throws IOException {
        kindOf(path);
        if (modes.contains(AccessMode.WRITE) || modes.contains(AccessMode.EXECUTE)) throw new AccessDeniedException(path.toString());
    }

    @Override
    public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws IOException {
        for (var option : options) {
            if (option != StandardOpenOption.READ && option != LinkOption.NOFOLLOW_LINKS) throw new ReadOnlyFileSystemException();
        }
        if (kindOf(path) != Kind.FILE) throw new AccessDeniedException(path.toString(), null, "Is a directory");
        return new ReadOnlyChannel(read(path));
    }

    private byte[] read(Path path) throws IOException {
        var target = target(path);
        if (target == null) throw new NoSuchFileException(path.toString());
        var name = target.computerPath();
        var source = resolver.generated(name);
        if (source != null) return source.getBytes(StandardCharsets.UTF_8);
        try {
            var bytes = RomCache.get(fileSystem, name, "source", () -> {
                try {
                    return resolver.source(name, readFile(target));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            return Objects.requireNonNull(bytes);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private byte[] readFile(ModulePath path) throws IOException {
        var name = path.computerPath();
        var fileSystem = this.fileSystem;
        if (fileSystem == null) throw new NoSuchFileException(path.toString());
        try (var wrapper = fileSystem.openForRead(name)) {
            return Channels.newInputStream(wrapper.get()).readAllBytes();
        } catch (FileSystemException e) {
            throw new NoSuchFileException(path.toString(), null, e.getMessage());
        }
    }

    @Override
    public DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
        if (exactKind(computerPath(dir)) != Kind.DIRECTORY) throw new NotDirectoryException(dir.toString());
        var entries = new ArrayList<Path>();
        var fileSystem = this.fileSystem;
        if (fileSystem != null) {
            try {
                for (var name : fileSystem.list(computerPath(dir))) {
                    var entry = dir.resolve(name);
                    if (filter.accept(entry)) entries.add(entry);
                }
            } catch (FileSystemException e) {
                throw new NoSuchFileException(dir.toString(), null, e.getMessage());
            }
        }
        return new DirectoryStream<>() {
            @Override
            public Iterator<Path> iterator() {
                return entries.iterator();
            }

            @Override
            public void close() {
            }
        };
    }

    @Override
    public Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) throws IOException {
        var colon = attributes.indexOf(':');
        var view = colon < 0 ? "basic" : attributes.substring(0, colon);
        if (!view.equals("basic")) throw new UnsupportedOperationException("Only basic attributes: " + view);
        var kind = kindOf(path);
        var size = kind == Kind.FILE ? sizeOf(path) : 0L;
        var all = new HashMap<String, Object>();
        all.put("isRegularFile", kind == Kind.FILE);
        all.put("isDirectory", kind == Kind.DIRECTORY);
        all.put("isSymbolicLink", false);
        all.put("isOther", false);
        all.put("size", size);
        all.put("lastModifiedTime", EPOCH);
        all.put("lastAccessTime", EPOCH);
        all.put("creationTime", EPOCH);
        all.put("fileKey", computerPath(path));
        var names = colon < 0 ? attributes : attributes.substring(colon + 1);
        if (names.equals("*")) return all;
        var out = new HashMap<String, Object>();
        for (var name : names.split(",")) {
            var value = all.get(name);
            if (value == null) throw new IllegalArgumentException("Unknown attribute " + name);
            out.put(name, value);
        }
        return out;
    }

    /** The size of what {@link #read} gives (a CommonJS module is read as its ES module face). */
    private long sizeOf(Path path) throws IOException {
        return read(path).length;
    }

    // ── Nothing changes ──────────────────────────────────────────────────────────

    @Override
    public void createDirectory(Path dir, FileAttribute<?>... attrs) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void delete(Path path) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void setAttribute(Path path, String attribute, Object value, LinkOption... options) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void copy(Path source, Path target, java.nio.file.CopyOption... options) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void move(Path source, Path target, java.nio.file.CopyOption... options) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void createLink(Path link, Path existing) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public void createSymbolicLink(Path link, Path target, FileAttribute<?>... attrs) {
        throw new ReadOnlyFileSystemException();
    }

    @Override
    public Path readSymbolicLink(Path link) throws IOException {
        throw new java.nio.file.NotLinkException(link.toString());
    }

    @Override
    public boolean isSameFile(Path path1, Path path2, LinkOption... options) {
        // Another query is another module.
        return toAbsolutePath(path1).normalize().equals(toAbsolutePath(path2).normalize());
    }

    /** The bytes of a file, read once; the computer's file handles are closed at once. */
    private static final class ReadOnlyChannel implements SeekableByteChannel {
        private final byte[] bytes;
        private int position;
        private boolean open = true;

        ReadOnlyChannel(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        public int read(ByteBuffer dst) {
            if (position >= bytes.length) return -1;
            var count = Math.min(dst.remaining(), bytes.length - position);
            dst.put(bytes, position, count);
            position += count;
            return count;
        }

        @Override
        public int write(ByteBuffer src) {
            throw new NonWritableChannelException();
        }

        @Override
        public long position() {
            return position;
        }

        @Override
        public SeekableByteChannel position(long newPosition) {
            position = (int) Math.min(newPosition, bytes.length);
            return this;
        }

        @Override
        public long size() {
            return bytes.length;
        }

        @Override
        public SeekableByteChannel truncate(long size) {
            throw new NonWritableChannelException();
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}
