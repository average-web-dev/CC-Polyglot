// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The scrollback of the consoles (#92) with the real init, OS and bash: Shift+PageUp and the mouse wheel show what
 * scrolled off, typing returns, {@code clear} empties it, and on the alternate screen the wheel scrolls a pager.
 */
class StdioScrollbackTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("long.txt", IntStream.rangeClosed(1, 60).mapToObj(i -> "row " + i).collect(Collectors.joining("\n", "", "\n")));
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    @Test
    void scrolls_back_through_a_programs_output() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("cat /long.txt");
            h.waitFor("the end of the file", x -> x.line(17).equals("row 60"));
            waitForPrompt(h);
            assertTrue(h.cursorBlink());

            h.shift(KEY_PAGE_UP);
            h.waitFor("half a screen back", x -> x.line(0).startsWith("row 34") && x.line(0).endsWith("[+9]"));
            assertFalse(h.cursorBlink(), "no cursor while scrolled back");
            h.shift(KEY_UP);
            h.waitFor("a row further", x -> x.line(0).startsWith("row 33") && x.line(0).endsWith("[+10]"));

            h.mouseScroll(1, 1, 1);
            h.waitFor("the wheel scrolls forward", x -> x.line(0).startsWith("row 36") && x.line(0).endsWith("[+7]"));
            h.mouseScroll(-1, 1, 1);
            h.waitFor("and back", x -> x.line(0).startsWith("row 33"));

            h.type("echo hi");
            h.waitFor("typing returns to the bottom", x -> x.line(x.cursorY()).equals("/ $ echo hi"));
            assertTrue(h.cursorBlink());
            h.key(KEY_ENTER);
            h.waitFor("the echo", x -> x.line(x.cursorY() - 1).equals("hi"));
            waitForPrompt(h);

            h.shift(KEY_HOME);
            h.waitFor("the oldest row kept", x -> x.line(0).contains("[+"));
            h.shift(KEY_END);
            h.waitFor("the bottom again", x -> x.line(x.cursorY()).equals("/ $") && !x.line(0).contains("[+"));
        }
    }

    @Test
    void clear_empties_the_scrollback_unless_asked_to_keep_it() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("cat /long.txt");
            waitForPrompt(h);
            h.enter("clear -x");
            h.waitFor("a cleared screen", x -> x.cursorY() == 0 && x.line(0).equals("/ $"));
            h.shift(KEY_PAGE_UP);
            h.waitFor("the scrollback kept", x -> x.line(0).endsWith("[+9]"));
            h.shift(KEY_END);

            h.enter("clear");
            h.waitFor("a cleared screen", x -> x.cursorY() == 0 && x.line(0).equals("/ $"));
            h.shift(KEY_PAGE_UP);
            h.ticks(5);
            assertEquals("/ $", h.line(0), "nothing to scroll back to\n" + h.dump());
        }
    }

    @Test
    void the_wheel_scrolls_a_pager_on_the_alternate_screen() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("less /long.txt");
            h.waitFor("the first page", x -> x.line(0).equals("row 1") && x.line(18).contains("lines 1-18/60"));
            h.mouseScroll(1, 1, 1);
            h.waitFor("three rows down", x -> x.line(0).equals("row 4"));
            h.mouseScroll(-1, 1, 1);
            h.waitFor("and up again", x -> x.line(0).equals("row 1"));
            h.shift(KEY_PAGE_UP);
            h.ticks(5);
            assertFalse(h.line(0).contains("[+"), "no scrollback on the alternate screen\n" + h.dump());
            h.type("q");
            waitForPrompt(h);
        }
    }
}
