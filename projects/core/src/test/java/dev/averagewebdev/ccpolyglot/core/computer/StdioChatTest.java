// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The program {@code chat} (M5) on the real boot: a split screen over rednet; the host takes part itself. */
class StdioChatTest {
    /** {@code /run.js prog args…} runs a program on the shell's TTY and records its exit code. */
    private static MemoryMount programs() {
        return new MemoryMount().addFile("run.js", """
            var cp = require('child_process');
            exports.main = function (args) {
                var r = cp.spawnSync(args[0], args.slice(1));
                require('probe').record(r.status);
            };
            """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    @Test
    void host_talks_with_commands_and_leaves() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("echo shell screen");
            h.waitForText("shell screen");
            waitForPrompt(h);
            h.enter("/run.js chat host lobby ann");
            // The second line moves the first one up: wait until both are drawn.
            h.waitFor("both greetings", x -> x.rowOf("you joined lobby: ann") >= 0 && x.rowOf("hosting lobby as ann") >= 0);
            assertEquals(-1, h.rowOf("shell screen"), "chat takes the screen\n" + h.dump());

            h.enter("hello there");
            h.waitForText("<ann> hello there");
            h.enter("/me waves");
            h.waitForText("* ann waves");
            h.enter("/nick bob");
            h.waitForText("* ann is now bob");
            h.enter("/users");
            h.waitForText("* users: bob");
            h.enter("/nick bad nick!");
            h.waitForText("! invalid nick");
            h.enter("/help");
            h.waitForText("/quit          leave");
            h.enter("/bogus");
            h.waitForText("! unknown command /bogus");
            // The typed line is below the separator, the conversation above it.
            h.type("half a line");
            h.waitForText("> half a line");
            assertTrue(h.rowOf("> half a line") > h.rowOf("<ann> hello there"), h.dump());

            h.ctrl('C');
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
            waitForPrompt(h);
            assertTrue(h.rowOf("shell screen") >= 0, "the shell's screen is back\n" + h.dump());
        }
    }

    @Test
    void quit_command_ends_the_program() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/run.js chat host lobby ann");
            h.waitForText("you joined lobby: ann");
            h.enter("/quit");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
        }
    }

    @Test
    void join_fails_without_a_room_and_on_wrong_usage() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/run.js chat join nowhere bob");
            h.waitForProbe(1);
            assertEquals(1.0, ((Number) h.probe().get(0)).doubleValue());
            assertTrue(h.rowOf("chat: nowhere: no such room") >= 0, h.dump());
            waitForPrompt(h);
            h.enter("/run.js chat join nowhere");
            h.waitForProbe(2);
            assertEquals(2.0, ((Number) h.probe().get(1)).doubleValue());
        }
    }
}
