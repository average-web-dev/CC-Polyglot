// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.computer;

import dan200.computercraft.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static dan200.computercraft.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Linux basics (M8, #73) that need a terminal, typed into the real bios, OS and bash: the pagers {@code less} and
 * {@code more} (also at the end of a pipe), {@code tail -f}, and filters reading the keyboard until Ctrl+D.
 * Everything else is in {@code stdio/coreutils.ts}.
 */
class StdioCoreutilsTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("long.txt", IntStream.rangeClosed(1, 60).mapToObj(i -> "row " + i).collect(Collectors.joining("\n", "", "\n")))
            .addFile("short.txt", "only\n")
            .addFile("log", "first\n")
            .addFile("writer.js", """
                var fs = require('fs');
                setTimeout(function () { fs.appendFileSync('/log', 'second\\n'); }, 500);
                setTimeout(function () { fs.writeFileSync('/log', 'new\\n'); }, 1500);
                """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    private static void clear(TerminalHarness h) {
        h.enter("clear");
        h.waitFor("a cleared screen", x -> x.cursorY() == 0 && x.line(0).equals("/ $"));
    }

    /** Quit a pager and check that the shell has its screen, and the keyboard in the usual mode, again. */
    private static void quit(TerminalHarness h, String shown) {
        h.type("q");
        h.waitFor("the shell's screen back", x -> x.screen().contains(shown) && x.line(x.cursorY()).equals("/ $"));
        h.enter("echo back");
        h.waitFor("a working prompt", x -> x.line(x.cursorY() - 1).equals("back"));
        waitForPrompt(h);
    }

    @Test
    void less_pages_searches_and_gives_the_screen_back() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            for (var command : new String[]{ "less /long.txt", "cat /long.txt | less", "less < /long.txt" }) {
                clear(h);
                h.enter(command);
                h.waitFor("the first page of " + command, x -> x.line(0).equals("row 1") && x.line(17).equals("row 18")
                    && x.line(18).contains("lines 1-18/60"));
                h.type(" ");
                h.waitFor("the next page", x -> x.line(0).equals("row 19"));
                h.type("G");
                h.waitFor("the end", x -> x.line(17).equals("row 60") && x.line(18).contains("(END)"));
                h.type("g");
                h.waitFor("the start", x -> x.line(0).equals("row 1"));
                h.type("/row 2.$");
                h.waitFor("the pattern being typed", x -> x.line(18).equals("/row 2.$"));
                h.key(KEY_ENTER);
                h.waitFor("the first match", x -> x.line(0).equals("row 20"));
                h.type("n");
                h.waitFor("the next match", x -> x.line(0).equals("row 21"));
                h.type("N");
                h.waitFor("the previous match", x -> x.line(0).equals("row 20"));
                h.type("/nothing");
                h.key(KEY_ENTER);
                h.waitFor("no match", x -> x.line(18).contains("Pattern not found"));
                quit(h, "$ " + command);
            }

            clear(h);
            h.enter("less -N /short.txt");
            h.waitFor("numbered lines", x -> x.line(0).equals("     1 only"));
            quit(h, "$ less -N /short.txt");

            clear(h);
            h.enter("less -F /short.txt");
            h.waitFor("a short file printed at once", x -> x.line(1).equals("only") && x.line(2).equals("/ $"));
            h.enter("less");
            h.waitForText("less: missing filename");
            waitForPrompt(h);
        }
    }

    @Test
    void more_stops_after_every_screen() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            for (var command : new String[]{ "more /long.txt", "cat /long.txt | more" }) {
                clear(h);
                h.enter(command);
                h.waitFor("the first screen of " + command, x -> x.line(17).equals("row 18") && x.line(18).startsWith("--More--("));
                h.key(KEY_ENTER);
                h.waitFor("one more line", x -> x.line(17).equals("row 19") && x.line(18).startsWith("--More--"));
                h.type(" ");
                h.waitFor("one more screen", x -> x.line(17).equals("row 37") && x.line(18).startsWith("--More--"));
                h.type("q");
                h.waitFor("the text left on the screen", x -> x.line(x.cursorY()).equals("/ $") && x.rowOf("row 37") >= 0);
                assertEquals(-1, h.rowOf("--More--"), h.dump());
                assertEquals(-1, h.rowOf("row 38"), h.dump());
            }
        }
    }

    @Test
    void tail_follows_a_file_until_interrupted() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("/writer.js & tail -f -s 0.1 /log");
            h.waitForText("first");
            h.waitForText("second");
            h.waitForText("tail: /log: file truncated");
            h.waitForText("new");
            h.ctrl('C');
            waitForPrompt(h);

            // A filter after tail -f gets the lines as they come.
            clear(h);
            h.enter("/writer.js & tail -f -s 0.1 /log | grep -n sec");
            h.waitForText("2:second");
            h.ctrl('C');
            waitForPrompt(h);
        }
    }

    @Test
    void filters_read_the_keyboard_until_ctrl_d() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("sort");
            h.waitFor("sort running", x -> x.cursorY() == 1);
            h.enter("pear");
            h.enter("apple");
            h.ticks(2);
            h.ctrl('D');
            h.waitFor("the sorted lines", x -> x.line(3).equals("apple") && x.line(4).equals("pear") && x.line(5).equals("/ $"));

            clear(h);
            h.enter("tee /typed");
            h.waitFor("tee running", x -> x.cursorY() == 1);
            h.enter("kept");
            h.waitFor("the line copied at once", x -> x.line(2).equals("kept"));
            h.ctrl('D');
            waitForPrompt(h);
            h.enter("wc -l /typed");
            h.waitForText("1 /typed");
        }
    }
}
