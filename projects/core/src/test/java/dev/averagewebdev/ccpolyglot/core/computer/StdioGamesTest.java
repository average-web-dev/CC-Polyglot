// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/** The games in /rom/games (M10) on the real boot: they take the screen, follow the keys and mouse, and give it back. */
class StdioGamesTest {
    /** {@code /run.js prog args…} runs a program on the shell's TTY and records its exit code. */
    private static MemoryMount programs() {
        return new MemoryMount()
            .addFile("run.js", """
                var cp = require('child_process');
                exports.main = function (args) {
                    var r = cp.spawnSync(args[0], args.slice(1));
                    require('probe').record(r.status);
                };
                """)
            .addFile("resize.js", """
                var cp = require('child_process');
                var TTY = require('tty').TTY;
                function firstRow(chunk) {
                    var m = /cc-blit;[^;]*;[^;]*;([^\\x1b]*)/.exec(chunk);
                    return m ? m[1].length : -1;
                }
                function waitExit(child, tty) {
                    // Drain the TTY until the child ends ('exit': on GraalJS the parent hears of it only between events).
                    return new Promise(function (resolve) {
                        if (child.exitCode !== null || child.signalCode !== null) return resolve();
                        var drain = setInterval(function () { tty.handle.getStdout().tryRead(); }, 50);
                        child.on('exit', function () { clearInterval(drain); resolve(); });
                    });
                }
                exports.main = function (args) {
                    var tty = new TTY(30, 12);
                    var child = cp.spawn(args[0], [], { stdio: tty });
                    var widths = [firstRow(tty.readOutput())];
                    tty.setSize(44, 14);
                    var chunk;
                    while ((chunk = tty.readOutput()) !== undefined) {
                        var w = firstRow(chunk);
                        if (w === 44) { widths.push(w); break; }
                    }
                    tty.input('\\x03');
                    return waitExit(child, tty).then(function () {
                        require('probe').record(widths.join(',') + ':' + child.exitCode);
                    });
                };
                """)
            .addFile("shrink.js", """
                var cp = require('child_process');
                var TTY = require('tty').TTY;
                function waitFor(tty, text) {
                    var chunk;
                    while ((chunk = tty.readOutput()) !== undefined) if (chunk.indexOf(text) >= 0) return true;
                    return false;
                }
                function waitExit(child, tty) {
                    // Drain the TTY until the child ends ('exit': on GraalJS the parent hears of it only between events).
                    return new Promise(function (resolve) {
                        if (child.exitCode !== null || child.signalCode !== null) return resolve();
                        var drain = setInterval(function () { tty.handle.getStdout().tryRead(); }, 50);
                        child.on('exit', function () { clearInterval(drain); resolve(); });
                    });
                }
                exports.main = function (args) {
                    var tty = new TTY(30, 12);
                    var child = cp.spawn(args[0], [], { stdio: tty });
                    var ok = [waitFor(tty, 'score 0')];
                    tty.input(args[1]);
                    tty.setSize(20, 6);
                    ok.push(waitFor(tty, 'too small'));
                    tty.setSize(30, 12);
                    ok.push(waitFor(tty, 'score'));
                    tty.input('\\x03');
                    return waitExit(child, tty).then(function () {
                        require('probe').record(ok.join(',') + ':' + child.exitCode);
                    });
                };
                """)
            .addFile("a.nfp", "e0\n f\n");
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    private static void run(TerminalHarness h, String command) {
        waitForPrompt(h);
        h.enter("echo shell screen");
        h.waitForText("shell screen");
        waitForPrompt(h);
        h.enter(command);
    }

    private static void assertShellBack(TerminalHarness h) {
        waitForPrompt(h);
        assertTrue(h.rowOf("shell screen") >= 0, "the shell's screen is back\n" + h.dump());
        assertFalse(h.mouseReporting(), "mouse reports are off again");
    }

    @Test
    void hello_greets_and_rejects_options() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/run.js hello Ada");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
            assertTrue(h.rowOf("Hello, Ada!") >= 0, h.dump());
            h.enter("/run.js hello --nope");
            h.waitForProbe(2);
            assertEquals(2.0, ((Number) h.probe().get(1)).doubleValue());
            assertTrue(h.rowOf("hello: unknown option '--nope'") >= 0, h.dump());
            h.enter("hello");
            h.waitForText("Hello, world!");
        }
    }

    @Test
    void worm_plays_loses_restarts_and_quits() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js worm");
            h.waitForText("Press an arrow key");
            assertEquals(-1, h.rowOf("shell screen"), "worm shows the alternate screen\n" + h.dump());
            h.key(KEY_DOWN);
            h.waitFor("the worm moving", x -> !x.screen().contains("Press an arrow key"));
            h.waitForText("Game over");
            h.key(KEY_ENTER);
            h.waitForText("Press an arrow key");
            h.key(KEY_RIGHT);
            h.type("p");
            h.waitForText("Paused");
            h.type("q");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
            assertShellBack(h);
        }
    }

    @Test
    void worm_stops_on_ctrl_z_and_draws_again_on_fg() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "worm");
            h.waitForText("Press an arrow key");
            h.ctrl('Z');
            h.waitForText("Stopped");
            assertShellBack(h);
            assertEquals(-1, h.rowOf("Press an arrow key"), h.dump());
            h.enter("fg");
            // The alternate screen is blank again: worm draws all of it on SIGCONT.
            h.waitForText("Press an arrow key");
            h.type("q");
            assertShellBack(h);
        }
    }

    @Test
    void worm_ends_on_ctrl_c_and_rejects_arguments() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js worm");
            h.waitForText("Press an arrow key");
            h.ctrl('C');
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
            assertShellBack(h);
            h.enter("/run.js worm --fast");
            h.waitForProbe(2);
            assertEquals(2.0, ((Number) h.probe().get(1)).doubleValue());
            assertTrue(h.rowOf("worm: unknown option '--fast'") >= 0, h.dump());
        }
    }

    @Test
    void falling_drops_pieces_and_quits() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js falling");
            h.waitForText("score 0");
            assertEquals(-1, h.rowOf("shell screen"), h.dump());
            h.key(KEY_LEFT);
            h.key(KEY_UP);
            h.key(KEY_SPACE);
            h.waitFor("a hard drop scored", x -> !x.screen().contains("score 0"));
            h.type("p");
            h.waitForText("Paused");
            h.type("p");
            for (var i = 0; i < 40; i++) h.key(KEY_SPACE);
            h.waitForText("Game over");
            h.key(KEY_ENTER);
            h.waitForText("score 0");
            h.type("q");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
            assertShellBack(h);
        }
    }

    @Test
    void falling_and_worm_adapt_to_the_terminal_size() {
        try (var h = TerminalHarness.boot(programs(), 30, 12)) {
            run(h, "/run.js falling");
            h.waitForText("score 0");
            h.type("q");
            h.waitForProbe(1);
            waitForPrompt(h);
            h.enter("/run.js worm");
            h.waitForText("worm  score 0");
            h.type("q");
            h.waitForProbe(2);
        }
        try (var h = TerminalHarness.boot(programs(), 24, 10)) {
            run(h, "/run.js falling");
            h.waitForText("falling: too small");
            h.type("q");
            h.waitForProbe(1);
        }
        try (var h = TerminalHarness.boot(programs(), 80, 30)) {
            run(h, "/run.js falling");
            h.waitForText("next");
            h.type("q");
            h.waitForProbe(1);
        }
    }

    @Test
    void the_games_redraw_when_the_terminal_is_resized() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/resize.js /rom/games/worm");
            h.waitForProbe(1);
            assertEquals("30,44:0", h.probe().get(0));
            h.enter("/resize.js /rom/games/falling");
            h.waitForProbe(2);
            assertEquals("30,44:0", h.probe().get(1));
        }
    }

    @Test
    void paint_draws_with_keys_and_mouse_and_saves_nfp() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js paint /out.nfp");
            h.waitForText("/out.nfp  pencil");
            assertEquals(-1, h.rowOf("shell screen"), h.dump());
            assertTrue(h.mouseReporting(), "paint asks for the mouse");
            // Pencil with the keyboard: a red pixel at the cursor, then one blue pixel to its right.
            h.key(KEY_SPACE);
            h.key(KEY_RIGHT);
            h.type("4");
            h.key(KEY_SPACE);
            // Mouse: pick palette colour 'a' (purple) and draw by dragging with the left button.
            // Mouse coordinates of the harness are 1-based.
            var palette = 19 - 2;
            h.mouseDown(1, 3 * 10 + 1, palette + 1);
            h.mouseUp(1, 3 * 10 + 1, palette + 1);
            h.mouseDown(1, 1, 4);
            h.mouseDrag(1, 4, 4);
            h.mouseUp(1, 4, 4);
            h.waitFor("the status line to show the cursor", x -> x.rowOf("3,2") >= 0);
            h.type("s");
            h.waitForText("Wrote /out.nfp");
            h.type("q");
            h.waitForProbe(1);
            assertShellBack(h);
            h.enter("cat /out.nfp");
            h.waitForText("e4");
            h.waitForText("aaaa");
        }
    }

    @Test
    void paint_loads_a_file_warns_about_unsaved_changes_and_undoes() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js paint /a.nfp");
            // Paint's status line, not the command line: the keys must reach paint.
            h.waitForText("/a.nfp  pencil");
            h.key(KEY_RIGHT);
            h.key(KEY_SPACE);
            h.waitForText("a.nfp*");
            h.type("u");
            h.waitForText("Undone");
            h.key(KEY_SPACE);
            h.type("q");
            h.waitForText("Unsaved changes");
            h.ctrl('C');
            h.waitForProbe(1);
            assertShellBack(h);
            h.enter("/run.js paint --bogus");
            h.waitForProbe(2);
            assertEquals(2.0, ((Number) h.probe().get(1)).doubleValue());
        }
    }

    /** A pocket computer (26 × 20): the hint does not cover the score, the messages fit. */
    @Test
    void the_games_fit_a_pocket_computer() {
        try (var h = TerminalHarness.boot(programs(), 26, 20)) {
            run(h, "/run.js worm");
            h.waitForText("Press an arrow key");
            assertEquals(" worm  score 0  best 0", h.line(0), h.dump());
            h.type("q");
            h.waitForProbe(1);
            waitForPrompt(h);
            h.enter("/run.js falling");
            h.waitForText("score 0  lines 0");
            for (var i = 0; i < 30; i++) h.key(KEY_SPACE);
            h.waitForText("Game over");
            assertTrue(h.rowOf("Enter: again") >= 0, h.dump());
            h.type("q");
            h.waitForProbe(2);
        }
    }

    /** Landed pieces rest on the frame's bottom row: the row under the last grid row is the frame, not the well. */
    @Test
    void falling_pieces_land_on_the_frame() {
        try (var h = TerminalHarness.boot(programs(), 30, 12)) {
            run(h, "/run.js falling");
            h.waitForText("score 0");
            h.key(KEY_SPACE);
            h.waitFor("a hard drop scored", x -> !x.screen().contains("score 0"));
            var colours = new StringBuilder();
            for (var y = 0; y < 12; y++) colours.append(h.backgrounds(y)).append('\n');
            // The lowest row with the piece's colour is directly above the grey frame row.
            var rows = colours.toString().split("\n");
            var grey = rows.length;
            for (var y = 0; y < rows.length; y++) if (rows[y].contains("77777")) grey = y;
            assertTrue(grey < rows.length, "frame row found\n" + colours);
            assertFalse(rows[grey - 1].chars().allMatch(c -> c == 'f' || c == '7'), "a piece rests on the frame\n" + colours);
        }
    }

    @Test
    void the_games_pause_while_the_terminal_is_too_small_and_come_back() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/shrink.js /rom/games/worm d");
            h.waitForProbe(1);
            assertEquals("true,true,true:0", h.probe().get(0));
            h.enter("/shrink.js /rom/games/falling x");
            h.waitForProbe(2);
            assertEquals("true,true,true:0", h.probe().get(1));
        }
    }

    @Test
    void paint_asks_before_open_reports_errors_and_shows_help() {
        try (var h = TerminalHarness.boot(programs())) {
            run(h, "/run.js paint");
            h.waitForText("(unnamed)");
            h.key(KEY_SPACE);
            h.type("o");
            h.waitForText("Unsaved changes: o again");
            h.type("o");
            h.waitForText("Open: ");
            h.type("/nope.nfp");
            h.key(KEY_ENTER);
            h.waitForText("/nope.nfp:");
            h.type("o");
            h.type("o");
            h.waitForText("Open: ");
            h.key(KEY_ESCAPE);
            h.waitForText("Cancelled");
            h.type("s");
            h.waitForText("Save as: ");
            h.type("/rom/x.nfp");
            h.key(KEY_ENTER);
            h.waitForText("/rom/x.nfp:");
            h.type("?");
            h.waitForText("undo / redo");
            h.type("x");
            h.waitFor("the help closed", x -> !x.screen().contains("undo / redo"));
            h.ctrl('C');
            h.waitForProbe(1);
            assertShellBack(h);
        }
    }

    @Test
    void paint_shows_the_chosen_colour_on_a_narrow_terminal() {
        try (var h = TerminalHarness.boot(programs(), 26, 20)) {
            run(h, "/run.js paint");
            h.waitForText("colour e");
            h.type("4");
            h.waitForText("colour 4");
            h.type("q");
            h.waitForProbe(1);
        }
    }
}
