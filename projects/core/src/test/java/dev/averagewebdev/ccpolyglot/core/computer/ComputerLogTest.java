// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.TerminalEmulator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The computer log for debugging: the lines the consoles show, the processes, errors with their stack. */
class ComputerLogTest {
    @TempDir
    Path directory;

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    @Test
    void the_emulator_reports_lines_as_they_are_shown() {
        var emulator = new TerminalEmulator(new Terminal(10, 4, true));
        var lines = new ArrayList<String>();
        emulator.setLineListener(lines::add);
        // Colours, a carriage return writing over the line, a line wrapped across rows, a line erased and redrawn.
        emulator.writeOut("\u001b[31mred\u001b[0m text\n");
        emulator.writeOut("abcdef\rXY\n");
        emulator.writeOut("0123456789abc\n");
        emulator.writeOut("$ l\u001b[2K\r$ ls -l\n");
        emulator.writeErr("failed  \n");
        assertEquals(List.of("red text", "XYcdef", "0123456789abc", "$ ls -l", "failed"), lines);

        // A full-screen program's lines are not lines of output.
        lines.clear();
        emulator.writeOut("\u001b[?1049hmenu\nitem\n\u001b[?1049lback\n");
        assertEquals(List.of("back"), lines);
    }

    @Test
    void the_log_has_plain_text_with_the_time_and_source() throws IOException {
        var file = directory.resolve("logs/computer-1.log");
        try (var log = new ComputerLog(file)) {
            log.write("tty0", "\u001b[1;32mgreen\u001b[0m and \u001b]0;title\u0007plain\u0007\nsecond line");
        }
        var lines = read(file).lines().toList();
        assertEquals(2, lines.size(), read(file));
        assertTrue(lines.get(0).matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3} \\[tty0] green and plain"), lines.get(0));
        assertTrue(lines.get(1).endsWith(" [tty0] second line"), lines.get(1));
    }

    @Test
    void a_full_log_moves_to_the_previous_file() throws IOException {
        var file = directory.resolve("computer-2.log");
        var line = "x".repeat(1000);
        try (var log = new ComputerLog(file)) {
            for (var i = 0; i < 1100; i++) log.write("tty0", line);
            log.write("tty0", "the last one");
            assertTrue(Files.size(file) <= ComputerLog.MAX_SIZE, "the log stays below its limit");
            assertTrue(Files.size(log.previousFile()) <= ComputerLog.MAX_SIZE, "and so does the one before");
            assertTrue(read(file).strip().endsWith("the last one"));
        }
    }

    @Test
    void a_failing_program_is_logged_with_its_exit_code_and_stack() throws IOException {
        var file = directory.resolve("computer-0.log");
        var mount = new MemoryMount().addFile("fail.js", """
            console.log('\\u001b[32mhello\\u001b[0m from fail');
            function boom() {
                throw new Error('kaputt');
            }
            boom();
            """);
        try (var h = TerminalHarness.boot(mount, computer -> computer.setLog(new ComputerLog(file)))) {
            h.waitFor("the prompt", x -> x.line(x.cursorY()).equals("/ $"));
            h.enter("/fail.js");
            h.waitForText("kaputt");
            h.waitFor("the prompt again", x -> x.line(x.cursorY()).equals("/ $"));
        }

        var log = read(file);
        assertFalse(log.contains("\u001b"), "no escape sequences:\n" + log);
        assertTrue(log.contains("[computer] Turned on"), log);
        assertTrue(log.contains("[tty0] CC: Polyglot"), "the banner: " + log);
        assertTrue(log.contains("[tty0] / $ /fail.js"), "the command line as typed: " + log);
        assertTrue(log.contains("[tty0] hello from fail"), "the program's output: " + log);
        assertTrue(log.lines().anyMatch(l -> l.contains("[tty0] ") && l.contains("kaputt")), "its error as shown: " + log);
        assertTrue(log.lines().anyMatch(l -> l.contains("[kernel] pid ") && l.contains(" started ") && l.endsWith("/fail.js")),
            "its start: " + log);
        assertTrue(log.contains(" failed: Error: kaputt"), "its failure: " + log);
        assertTrue(log.lines().anyMatch(l -> l.contains("at boom")), "with the stack: " + log);
        assertTrue(log.lines().anyMatch(l -> l.contains("[kernel] pid ") && l.contains(" exited with code 1: ")
            && l.endsWith("/fail.js")), "its end: " + log);
    }
}
