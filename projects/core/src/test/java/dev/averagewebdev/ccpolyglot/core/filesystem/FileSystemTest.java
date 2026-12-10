// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.filesystem;

import com.google.common.io.Files;
import dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ObjectArguments;
import dev.averagewebdev.ccpolyglot.core.TestFiles;
import dev.averagewebdev.ccpolyglot.core.apis.handles.WriteHandle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FileSystemTest {
    private static final File ROOT = TestFiles.get("filesystem").toFile();
    private static final long CAPACITY = 1000000;

    private static FileSystem mkFs() throws FileSystemException {
        WritableMount writableMount = new WritableFileMount(ROOT, CAPACITY);
        return new FileSystem("hdd", writableMount);

    }

    /**
     * Ensures writing a file truncates it.
     *
     * @throws FileSystemException When the file system cannot be constructed.
     * @throws ScriptException        When script functions fail.
     * @throws IOException         When reading and writing from strings
     */
    @Test
    public void testWriteTruncates() throws FileSystemException, ScriptException, IOException {
        var fs = mkFs();

        {
            var writer = fs.openForWrite("out.txt", MountConstants.WRITE_OPTIONS);
            var handle = WriteHandle.of(writer.get(), writer, false, true);
            handle.write(new ObjectArguments("This is a long line"));
            handle.close();
        }

        assertEquals("This is a long line", Files.asCharSource(new File(ROOT, "out.txt"), StandardCharsets.UTF_8).read());

        {
            var writer = fs.openForWrite("out.txt", MountConstants.WRITE_OPTIONS);
            var handle = WriteHandle.of(writer.get(), writer, false, true);
            handle.write(new ObjectArguments("Tiny line"));
            handle.close();
        }

        assertEquals("Tiny line", Files.asCharSource(new File(ROOT, "out.txt"), StandardCharsets.UTF_8).read());
    }

    @Test
    public void testUnmountCloses() throws FileSystemException {
        var fs = mkFs();
        WritableMount mount = new WritableFileMount(new File(ROOT, "child"), CAPACITY);
        fs.mountWritable("disk", "disk", mount);

        var writer = fs.openForWrite("disk/out.txt", MountConstants.WRITE_OPTIONS);
        var handle = WriteHandle.of(writer.get(), writer, false, true);

        fs.unmount("disk");

        var err = assertThrows(ScriptException.class, () -> handle.write(new ObjectArguments("Tiny line")));
        assertEquals("attempt to use a closed file", err.getMessage());
    }

    /** Only the ROM is mounted inside /rom (#78), however the location is spelled. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { "rom", "rom/lang/js/lib/x", "ROM/lib/x", " rom/lang/js/lib/x", ".../rom/lang/js/lib/x", "ro:m/lib/x", "/Rom/" })
    public void testNoMountsInsideRom(String location) throws FileSystemException {
        var fs = new FileSystem("hdd", new MemoryMount());
        assertThrows(FileSystemException.class, () -> fs.mount("disk", location, new MemoryMount()));
        assertThrows(FileSystemException.class, () -> fs.mountWritable("disk", location, new MemoryMount()));
        assertTrue(FileSystem.isRomLocation(location));
    }

    @Test
    public void testRomMounts() throws FileSystemException {
        var fs = new FileSystem("hdd", new MemoryMount().addFile("rom-not/x.js", "").addFile("home/x.js", ""));
        fs.mountRom("rom", "rom", new MemoryMount().addFile("lib/x.js", ""));
        fs.mount("disk", "romx", new MemoryMount());
        assertThrows(FileSystemException.class, () -> fs.mountRom("rom", "home/rom", new MemoryMount()));

        assertTrue(fs.isRom("rom/lang/js/lib/x.js"));
        assertTrue(fs.isRom("ROM/Lib"));
        assertFalse(fs.isRom("home/x.js"));
        assertFalse(fs.isRom("romx"));
        assertFalse(FileSystem.isRomLocation("romx"));

        fs.unmount("rom");
        assertFalse(fs.isRom("rom/lang/js/lib/x.js"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sanitiseCases")
    public void testSanitize(String input, String output) {
        assertEquals(output, FileSystem.sanitizePath(input, false));
    }

    public static String[][] sanitiseCases() {
        return new String[][]{
            new String[]{ "a//b", "a/b" },
            new String[]{ "a/./b", "a/b" },
            new String[]{ "a/../b", "b" },
            new String[]{ "a/.../b", "a/b" },
            new String[]{ "a/. ./b", "a/b" },
            new String[]{ " a ", "a" },
            new String[]{ "a b c", "a b c" },
        };
    }
}
