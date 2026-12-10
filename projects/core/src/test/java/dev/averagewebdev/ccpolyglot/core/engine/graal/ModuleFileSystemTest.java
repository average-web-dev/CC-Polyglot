// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.NonWritableChannelException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AccessMode;
import java.nio.file.NoSuchFileException;
import java.nio.file.ReadOnlyFileSystemException;
import java.nio.file.StandardOpenOption;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 18.3: the polyglot file system GraalJS's module loader reads through ({@link ModuleFileSystem}): the computer's
 * mounts only, read-only (also where the mount is writable), with {@code /}-separated paths on every host OS. The
 * escapes a script could try are in {@code GraalJSSandboxTest}.
 */
class ModuleFileSystemTest {
    private final MemoryMount mount = new MemoryMount()
        .addFile("home/prog.js", "module.exports = 1;")
        .addFile("home/lib/index.js", "export default 1;");
    private final ModuleFileSystem modules;

    ModuleFileSystemTest() throws Exception {
        var fileSystem = new FileSystem("hdd", mount);
        modules = new ModuleFileSystem(fileSystem, new ModuleFileSystem.Resolver() {
            @Override
            public @Nullable String bare(String specifier) {
                return specifier.equals("prog") ? "/home/prog.js" : null;
            }

            @Override
            public @Nullable String generated(String path) {
                return path.equals("@native/x.js") ? "export default 'native';" : null;
            }

            @Override
            public byte[] source(String path, byte[] bytes) {
                return bytes;
            }
        });
    }

    private ModulePath path(String path) {
        return ModulePath.of(path);
    }

    @Test
    void nothing_can_be_written() {
        var prog = path("/home/prog.js");
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.newByteChannel(prog, Set.of(StandardOpenOption.WRITE)));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.newByteChannel(path("/home/new.js"), Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE)));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.newByteChannel(prog, Set.of(StandardOpenOption.APPEND)));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.createDirectory(path("/home/dir")));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.delete(prog));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.move(prog, path("/home/moved.js")));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.copy(prog, path("/home/copy.js")));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.createSymbolicLink(path("/home/link.js"), prog));
        assertThrows(ReadOnlyFileSystemException.class, () -> modules.setAttribute(prog, "lastModifiedTime", null));
        assertThrows(AccessDeniedException.class, () -> modules.checkAccess(prog, Set.of(AccessMode.WRITE)));
        assertDoesNotThrow(() -> modules.checkAccess(prog, Set.of(AccessMode.READ)));
    }

    @Test
    void files_are_read_whole_and_closed() throws Exception {
        try (var channel = modules.newByteChannel(path("/home/prog.js"), Set.of(StandardOpenOption.READ))) {
            var buffer = ByteBuffer.allocate(64);
            channel.read(buffer);
            assertEquals("module.exports = 1;", new String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8));
            assertThrows(NonWritableChannelException.class, () -> channel.write(ByteBuffer.allocate(1)));
        }
        assertEquals((long) "module.exports = 1;".length(), modules.readAttributes(path("/home/prog.js"), "size").get("size"));
    }

    @Test
    void paths_stay_inside_the_computer() throws Exception {
        assertEquals(path("/home/prog.js"), modules.toRealPath(path("/../../home/prog.js")), "no way above the root");
        assertEquals(path("/home/prog.js"), modules.toRealPath(path("/home/prog")), "the file with .js");
        assertEquals(path("/home/lib/index.js"), modules.toRealPath(path("/home/lib")), "a directory's index.js");
        assertEquals(path("/home/prog.js?v=1"), modules.toRealPath(path("/home/prog?v=1")), "a query names another instance");
        assertEquals(path("/home/prog.js"), modules.toRealPath(path("prog")), "bare specifiers through the resolver");
        assertThrows(NoSuchFileException.class, () -> modules.toRealPath(path("missing")));
        assertThrows(NoSuchFileException.class, () -> modules.toRealPath(path("/etc/passwd")));
        assertEquals(path("/etc/passwd"), modules.parsePath(URI.create("file:///etc/passwd")), "a file: URI is a computer path");
        assertThrows(UnsupportedOperationException.class, () -> modules.parsePath(URI.create("http://example.com/x.js")));
        assertEquals("file:///home/prog.js?v=1", path("/home/prog.js?v=1").toUri().toString());
        assertEquals(path("/home/prog.js?v=1"), modules.parsePath(path("/home/prog.js?v=1").toUri()));
        // Truffle makes a host path of it (Paths.get(toString())): no '?', which Windows refuses in paths.
        assertEquals("/home/prog.js%3Fv=1", path("/home/prog.js?v=1").toString());
        assertEquals("?v=1", path("/home/prog.js?v=1").query());
        assertEquals("home/prog.js", path("/home/prog.js?v=1").computerPath());
    }

    @Test
    void native_modules_are_made_up() throws Exception {
        assertEquals(path("/@native/x.js"), modules.toRealPath(path("/@native/x.js")));
        try (var channel = modules.newByteChannel(path("/@native/x.js"), Set.of(StandardOpenOption.READ))) {
            assertEquals("export default 'native';".length(), channel.size());
        }
    }
}
