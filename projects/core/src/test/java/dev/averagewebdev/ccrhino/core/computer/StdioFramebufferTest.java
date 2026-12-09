// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pixel framebuffer of a screen console (#91) on the real boot: the foreground job takes the display, the shell's
 * screen comes back when the program ends (also on Ctrl+C), the TTY shows while the program is stopped, a background
 * job may not take it, and every console keeps a framebuffer of its own.
 */
class StdioFramebufferTest {
    private static final int RED = 1;
    private static final int BLUE = 4;
    private static final int MARK = 14;

    private static MemoryMount programs() {
        return new MemoryMount()
            // Fills the first cell with the colour given, and a while later the second cell (also while hidden).
            .addFile("fb.js", """
                var colour = Number(process.argv[2] || 1);
                var fb = process.stdout.openFramebuffer();
                fb.fill(0, 0, 6, 9, colour);
                setTimeout(function () { fb.fill(6, 0, 6, 9, 14); }, 1500);
                process.stdin.on('data', function (data) { if (data.trim() === 'q') process.exit(0); });
                """)
            .addFile("try.js", """
                try {
                    process.stdout.openFramebuffer().close();
                    console.log('opened');
                } catch (e) {
                    console.log('code ' + e.code);
                }
                """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.pixel(0, 0) < 0 && x.line(x.cursorY()).equals("/ $"));
    }

    private static void start(TerminalHarness h, String command, int colour) {
        waitForPrompt(h);
        h.enter("echo shell screen");
        h.waitForText("shell screen");
        waitForPrompt(h);
        h.enter(command + " " + colour);
        h.waitFor("the framebuffer", x -> x.pixel(0, 0) == colour);
    }

    private static void assertShellBack(TerminalHarness h) {
        waitForPrompt(h);
        assertTrue(h.rowOf("shell screen") >= 0, "the shell's screen is back\n" + h.dump());
    }

    @Test
    void the_display_comes_back_when_the_program_ends() {
        try (var h = TerminalHarness.boot(programs())) {
            start(h, "/fb.js", RED);
            assertEquals(0, h.pixel(6, 0), "the rest starts black");
            h.enter("q");
            assertShellBack(h);

            start(h, "/fb.js", RED);
            h.ctrl('C');
            assertShellBack(h);
        }
    }

    @Test
    void a_stopped_program_shows_the_tty() {
        try (var h = TerminalHarness.boot(programs())) {
            start(h, "/fb.js", RED);
            h.ctrl('Z');
            h.waitFor("the shell while the program is stopped", x -> x.pixel(0, 0) < 0 && x.rowOf("shell screen") >= 0);
            waitForPrompt(h);
            h.enter("fg");
            h.waitFor("the framebuffer again", x -> x.pixel(0, 0) == RED);
            h.ctrl('C');
            assertShellBack(h);
        }
    }

    @Test
    void only_the_foreground_job_takes_the_display() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/try.js");
            h.waitForText("opened");
            waitForPrompt(h);
            h.enter("/try.js &");
            h.waitForText("code EPERM");
        }
    }

    @Test
    void every_console_has_a_framebuffer_of_its_own() {
        try (var h = TerminalHarness.boot(programs())) {
            start(h, "/fb.js", RED);

            // A second program holds the second console's framebuffer at the same time.
            h.alt('2');
            start(h, "/fb.js", BLUE);

            // Back on the first console before the second program draws its mark: it keeps drawing while hidden.
            h.alt('1');
            h.waitFor("the first console's framebuffer", x -> x.pixel(0, 0) == RED);
            h.waitFor("the first program's mark", x -> x.pixel(6, 0) == MARK);

            h.alt('2');
            h.waitFor("the second console's framebuffer as it was left", x -> x.pixel(0, 0) == BLUE);
            h.waitFor("the mark drawn while hidden", x -> x.pixel(6, 0) == MARK);

            h.enter("q");
            assertShellBack(h);
            h.alt('1');
            h.waitFor("the first console's framebuffer, still held", x -> x.pixel(0, 0) == RED);
            h.enter("q");
            assertShellBack(h);
        }
    }

    @Test
    void the_clock_draws_on_the_display() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("clock");
            // The red disc in the middle of the face (51 x 19 cells: the face is 306 x 160 pixels).
            h.waitFor("the clock's face", x -> x.pixel(153, 80) == RED);
            h.enter("q");
            waitForPrompt(h);
            h.enter("clock Nowhere/Nothing");
            h.waitForText("clock: unknown time zone: Nowhere/Nothing");
        }
    }
}
