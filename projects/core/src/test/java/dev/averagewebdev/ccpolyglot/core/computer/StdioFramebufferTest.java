// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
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
                """)
            // Marks where the mouse was pressed (red), dragged (blue) and released (orange), in canvas pixels; q quits.
            .addFile("paint.js", """
                var Canvas = require('canvas').Canvas;
                var canvas = new Canvas();
                var colours = { press: 1, drag: 4, release: 14 };
                canvas.on('mouse', function (e) {
                    if (!e.pixels) return;
                    canvas.setPixel(e.x, e.y, colours[e.action] || 0);
                    canvas.render();
                });
                // Ready once the mouse request went through the TTY: a green pixel top left.
                setTimeout(function () { canvas.setPixel(0, 0, 13); canvas.render(); }, 200);
                process.stdin.on('data', function (data) { if (data === 'q') process.exit(0); });
                """)
            // Marks moves (blue) from 'mousemove'; 'mouse' must never get one (red). m stops the moves, q quits.
            .addFile("hover.js", """
                var Canvas = require('canvas').Canvas;
                var canvas = new Canvas();
                canvas.on('mouse', function (e) {
                    canvas.setPixel(e.x, e.y, e.action === 'move' ? 1 : 14);
                    canvas.render();
                });
                function onMove(e) {
                    if (e.action === 'move' && e.button === undefined && e.pixels) canvas.setPixel(e.x, e.y, 4);
                    canvas.render();
                }
                canvas.on('mousemove', onMove);
                setTimeout(function () { canvas.setPixel(0, 0, 13); canvas.render(); }, 200);
                process.stdin.on('data', function (data) {
                    if (data === 'm') {
                        canvas.off('mousemove', onMove);
                        canvas.setPixel(0, 0, 5);
                        canvas.render();
                    }
                    if (data === 'q') process.exit(0);
                });
                """)
            // Asks for the mouse in pixels (and with argument "move" for moves) without a framebuffer; prints each report.
            .addFile("mouse.js", """
                var CSI = require('tty').CSI;
                process.stdin.setRawMode(true);
                process.stdout.write(CSI.mouse(true, { pixels: true, move: process.argv[2] === 'move' }));
                console.log('mouse on');
                process.stdin.on('mouse', function (e) {
                    console.log('mouse ' + e.action + ' ' + e.x + ',' + e.y + ' ' + e.pixels);
                });
                process.stdin.on('data', function (data) { if (data === 'q') process.exit(0); });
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
    void canvas_mouse_events_are_in_pixels() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/paint.js");
            h.waitFor("the canvas", x -> x.pixel(0, 0) == 13);
            // Every pixel counts, also inside one cell.
            h.pixelDown(1, 7, 20);
            h.waitFor("the press", x -> x.pixel(7, 20) == RED);
            h.pixelDrag(1, 8, 20);
            h.waitFor("the drag", x -> x.pixel(8, 20) == BLUE);
            h.pixelUp(1, 9, 21);
            h.waitFor("the release", x -> x.pixel(9, 21) == MARK);
            h.type("q");
            waitForPrompt(h);
        }
    }

    @Test
    void canvas_mousemove_events() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/hover.js");
            h.waitFor("the canvas", x -> x.pixel(0, 0) == 13);
            assertTrue(h.mouseMotion(), "a 'mousemove' listener asks for every motion");
            h.pixelMove(10, 20);
            h.waitFor("the move", x -> x.pixel(10, 20) == BLUE);
            h.pixelMove(11, 20);
            h.waitFor("the next pixel", x -> x.pixel(11, 20) == BLUE);
            // Clicks still go to 'mouse' only.
            h.pixelDown(1, 12, 20);
            h.waitFor("the press", x -> x.pixel(12, 20) == MARK);
            h.pixelUp(1, 12, 20);

            h.type("m");
            h.waitFor("the listener removed", x -> x.pixel(0, 0) == 5);
            h.waitFor("moves off, clicks still on", x -> !x.mouseMotion() && x.mouseReporting());
            h.pixelMove(30, 30);
            h.pixelDown(1, 31, 30);
            h.waitFor("the press after it", x -> x.pixel(31, 30) == MARK);
            assertEquals(0, h.pixel(30, 30), "no move after the last 'mousemove' listener went");

            h.type("q");
            waitForPrompt(h);
            assertFalse(h.mouseMotion());
            assertFalse(h.mouseReporting());
        }
    }

    @Test
    void stdin_mouse_moves() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/mouse.js move");
            h.waitForText("mouse on");
            assertTrue(h.mouseMotion());
            h.pixelMove(100, 50);
            h.waitForText("mouse move 100,50 true");
            h.pixelMove(101, 50);
            h.waitForText("mouse move 101,50 true");
            h.type("q");
            waitForPrompt(h);
            assertFalse(h.mouseMotion(), "the program's end switched the moves off");
        }
    }

    @Test
    void the_mouse_in_pixels_without_a_framebuffer() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/mouse.js");
            h.waitForText("mouse on");
            assertFalse(h.mouseMotion());
            h.pixelMove(90, 50);
            h.pixelDown(1, 100, 50);
            h.waitForText("mouse press 100,50 true");
            h.pixelUp(1, 101, 50);
            h.waitForText("mouse release 101,50 true");
            h.type("q");
            waitForPrompt(h);
            // The program's end switched the mouse off again: nothing reaches the shell.
            h.pixelDown(1, 100, 50);
            h.pixelUp(1, 100, 50);
            h.enter("echo done");
            h.waitForText("done");
            assertFalse(h.dump().contains("[<"), "no mouse report reached the shell\n" + h.dump());
            assertFalse(h.dump().contains("mouse move"), "no moves without asking\n" + h.dump());
        }
    }

    @Test
    void the_clock_draws_on_the_display() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            // The exit status shows how clock ended if it ends before its face is seen (flaky on Windows CI: 0 is a
            // quit key, 137 SIGKILL from the watchdog or the heap guard).
            h.enter("clock; echo exit $?");
            // The red disc in the middle of the face (51 x 19 cells: the face is 306 x 160 pixels).
            h.waitFor("the clock's face", x -> x.pixel(153, 80) == RED);
            h.enter("q");
            waitForPrompt(h);
            h.enter("clock Nowhere/Nothing");
            h.waitForText("clock: unknown time zone: Nowhere/Nothing");
        }
    }

    @Test
    void the_clock_stops_on_ctrl_z() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("clock");
            h.waitFor("the clock's face", x -> x.pixel(153, 80) == RED);
            // Raw mode passes Ctrl+Z through as a key: clock stops itself.
            h.ctrl('Z');
            h.waitFor("the shell while clock is stopped", x -> x.pixel(0, 0) < 0 && x.screen().contains("Stopped"));
            waitForPrompt(h);
            h.enter("fg");
            h.waitFor("the clock's face again", x -> x.pixel(153, 80) == RED);
            h.type("q");
            waitForPrompt(h);
        }
    }
}
