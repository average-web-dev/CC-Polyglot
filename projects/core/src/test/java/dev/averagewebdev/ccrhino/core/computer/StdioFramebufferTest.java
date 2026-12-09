// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The framebuffer of a screen console (#91) on the real boot: the foreground job takes the display, the shell's screen
 * comes back when the program ends (also on Ctrl+C), the TTY shows while the program is stopped, and a background job
 * may not take it.
 */
class StdioFramebufferTest {
    private static MemoryMount programs() {
        return new MemoryMount()
            .addFile("fb.js", """
                var fb = process.stdout.openFramebuffer();
                fb.blit(0, 0, 'FRAMEBUFFER', '00000000000', 'fffffffffff');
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
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    private static void start(TerminalHarness h, String command) {
        waitForPrompt(h);
        h.enter("echo shell screen");
        h.waitForText("shell screen");
        waitForPrompt(h);
        h.enter(command);
        h.waitFor("the framebuffer", x -> x.line(0).equals("FRAMEBUFFER"));
        assertEquals(-1, h.rowOf("shell screen"), "the TTY is not shown\n" + h.dump());
    }

    private static void assertShellBack(TerminalHarness h) {
        waitForPrompt(h);
        assertTrue(h.rowOf("shell screen") >= 0, "the shell's screen is back\n" + h.dump());
        assertEquals(-1, h.rowOf("FRAMEBUFFER"));
    }

    @Test
    void the_display_comes_back_when_the_program_ends() {
        try (var h = TerminalHarness.boot(programs())) {
            start(h, "/fb.js");
            h.enter("q");
            assertShellBack(h);

            start(h, "/fb.js");
            h.ctrl('C');
            assertShellBack(h);
        }
    }

    @Test
    void a_stopped_program_shows_the_tty() {
        try (var h = TerminalHarness.boot(programs())) {
            start(h, "/fb.js");
            h.ctrl('Z');
            h.waitFor("the shell while the program is stopped", x -> x.rowOf("shell screen") >= 0);
            waitForPrompt(h);
            h.enter("fg");
            h.waitFor("the framebuffer again", x -> x.line(0).equals("FRAMEBUFFER"));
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
}
