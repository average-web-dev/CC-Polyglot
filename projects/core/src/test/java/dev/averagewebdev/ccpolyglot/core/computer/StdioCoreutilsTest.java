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
 * The Linux basics (M8, #73) that need a terminal, typed into the real init, OS and bash: the pagers {@code less} and
 * {@code more} (also at the end of a pipe), {@code tail -f}, and filters reading the keyboard until Ctrl+D.
 * Everything else is in {@code stdio/coreutils.ts}.
 */
class StdioCoreutilsTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("long.txt", IntStream.rangeClosed(1, 60).mapToObj(i -> "row " + i).collect(Collectors.joining("\n", "", "\n")))
            .addFile("short.txt", "only\n")
            .addFile("log", "first\n")
            .addFile("wrap.txt", "row\n".repeat(30) + "x".repeat(48) + "NEEDLE\n" + "row\n".repeat(30))
            .addFile("rotate.js", """
                var fs = require('fs');
                setTimeout(function () { fs.unlinkSync('/log'); }, 500);
                setTimeout(function () { fs.writeFileSync('/log', 'again\\n'); }, 1200);
                setTimeout(function () { fs.writeFileSync('/log', 'a much longer rewrite\\n'); }, 1900);
                """)
            .addFile("create.js", """
                setTimeout(function () { require('fs').writeFileSync('/later', 'created\\n'); }, 500);
                """)
            .addFile("resize.js", """
                var cp = require('child_process');
                var TTY = require('tty').TTY;
                function waitExit(child, tty) {
                    // Drain the TTY until the child ends ('exit': on GraalJS the parent hears of it only between events).
                    return new Promise(function (resolve) {
                        if (child.exitCode !== null || child.signalCode !== null) return resolve();
                        var drain = setInterval(function () { tty.handle.getStdout().tryRead(); }, 50);
                        child.on('exit', function () { clearInterval(drain); resolve(); });
                    });
                }
                exports.main = function () {
                    var tty = new TTY(40, 8);
                    var child = cp.spawn('less', ['/long.txt'], { stdio: tty });
                    function waitFor(text) {
                        var seen = '', chunk;
                        while ((chunk = tty.readOutput()) !== undefined) {
                            seen += chunk;
                            if (seen.indexOf(text) >= 0) return true;
                        }
                        return false;
                    }
                    var ok = [waitFor('lines 1-7/60')];
                    tty.setSize(40, 12);
                    ok.push(waitFor('lines 1-11/60'));
                    tty.input('q');
                    return waitExit(child, tty).then(function () {
                        require('probe').record(ok.join(',') + ':' + child.exitCode);
                    });
                };
                """)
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
                // Line and half-page moves scroll the text rows within a scroll region (#57): every row is right.
                h.type("jjjdk");
                h.waitFor("scrolled by rows", x -> x.line(0).equals("row 12"));
                for (var y = 0; y < 18; y++) assertEquals("row " + (12 + y), h.line(y), "row " + y + "\n" + h.dump());
                assertTrue(h.line(18).contains("lines 12-29/60"), h.dump());
                h.type("u");
                h.waitFor("scrolled back", x -> x.line(0).equals("row 3"));
                for (var y = 0; y < 18; y++) assertEquals("row " + (3 + y), h.line(y), "row " + y + "\n" + h.dump());
                h.type("g");
                h.waitFor("the start again", x -> x.line(0).equals("row 1"));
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
    void less_searches_the_lines_not_the_screen() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("less -N /long.txt");
            h.waitFor("numbered lines", x -> x.line(0).equals("     1 row 1"));
            h.type("/^row 3.$");
            h.key(KEY_ENTER);
            h.waitFor("a match at the start of a line", x -> x.line(0).equals("    30 row 30"));
            quit(h, "$ less -N /long.txt");

            // A match that goes over a wrap.
            clear(h);
            h.enter("less /wrap.txt");
            h.waitFor("the first page", x -> x.line(0).equals("row"));
            h.type("/xNEEDLE$");
            h.key(KEY_ENTER);
            h.waitFor("the wrapped line", x -> x.line(0).startsWith("xxxx") && x.line(1).equals("DLE"));
            quit(h, "$ less /wrap.txt");

            clear(h);
            h.enter("cat /long.txt | less");
            h.waitFor("the first page", x -> x.line(0).equals("row 1"));
            h.ctrl('C');
            h.waitFor("the shell's screen back", x -> x.screen().contains("$ cat /long.txt | less")
                && x.line(x.cursorY()).equals("/ $"));
            h.enter("echo back");
            h.waitFor("a working prompt", x -> x.line(x.cursorY() - 1).equals("back"));
        }
    }

    @Test
    void less_redraws_when_the_terminal_is_resized() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("/resize.js");
            h.waitForProbe(1);
            assertEquals("true,true:0", h.probe().get(0));
        }
    }

    @Test
    void a_pager_in_the_background_waits_for_the_foreground() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("less /long.txt &");
            waitForPrompt(h);
            h.ticks(10);
            h.enter("jobs");
            h.waitForText("Stopped");
            assertEquals(-1, h.rowOf("row 1"), h.dump());
            waitForPrompt(h);
            h.enter("fg");
            h.waitFor("the pager", x -> x.line(0).equals("row 1") && x.line(18).contains("q to quit"));
            quit(h, "$ fg");
        }
    }

    @Test
    void less_stops_on_ctrl_z_and_draws_again_on_fg() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("less /long.txt");
            h.waitFor("the pager", x -> x.line(0).equals("row 1") && x.line(18).contains("q to quit"));
            h.ctrl('Z');
            h.waitForText("Stopped");
            waitForPrompt(h);
            assertEquals(-1, h.rowOf("q to quit"), h.dump());
            h.enter("fg");
            h.waitFor("the pager again", x -> x.line(0).equals("row 1") && x.line(18).contains("q to quit"));
            quit(h, "$ fg");
        }
    }

    @Test
    void tail_follows_a_file_that_is_replaced_and_ends_with_its_reader() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("/rotate.js & tail -f -s 0.1 /log");
            h.waitForText("tail: /log: file has become inaccessible");
            h.waitForText("has appeared");
            h.waitForText("again");
            h.waitForText("file truncated");
            h.waitForText("a much longer rewrite");
            h.ctrl('C');
            waitForPrompt(h);

            clear(h);
            h.enter("/create.js & tail -F -s 0.1 /later");
            h.waitForText("tail: /later: No such file or directory");
            h.waitForText("created");
            h.ctrl('C');
            waitForPrompt(h);

            // head has what it wants: the pipeline ends, although the file does not grow.
            clear(h);
            h.enter("tail -f -s 0.1 /later | head -c 5; echo .");
            h.waitFor("five bytes", x -> x.line(1).equals("creat.") && x.line(2).equals("/ $"));
        }
    }

    @Test
    void files_and_text_programs_at_the_prompt() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            run(h, "touch /made; ls /made", "/made");
            run(h, "head -n 2 /long.txt", "row 1", "row 2");
            run(h, "grep -n 'row 4.$' /long.txt | head -n 1", "40:row 40");
            run(h, "uniq -c /short.txt", "      1 only");
            run(h, "df /rom | grep -c rom", "1");
            run(h, "du -b /short.txt", "5       /short.txt");
            run(h, "find /short.txt -type f", "/short.txt");
            run(h, "which ls", "/rom/os/bin/ls");
            run(h, "sleep 0.2; echo slept", "slept");
            run(h, "date -u -d @0 +%Y", "1970");
            run(h, "env A=b | grep -x A=b", "A=b");
        }
    }

    @Test
    void rom_layout() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            run(h, "ls -1 /rom", "bin/", "commands.json", "craftos/", "games/", "lib/", "man/", "motd.txt", "os/", "services/");
            run(h, "which worm", "/rom/games/worm");
            run(h, "man ls | grep -c 'One name per line'", "1");
            run(h, "man which | grep -c 'bash builtin.*type'", "1");
        }
    }

    /** Run a command line on a cleared screen and check the rows it prints. */
    private static void run(TerminalHarness h, String command, String... rows) {
        clear(h);
        h.enter(command);
        h.waitFor(command, x -> {
            for (var i = 0; i < rows.length; i++) {
                if (!x.line(i + 1).replaceAll("\\s+", " ").equals(rows[i].replaceAll("\\s+", " "))) return false;
            }
            return x.line(rows.length + 1).equals("/ $");
        });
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
    void more_reports_an_interrupt() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            clear(h);
            h.enter("more /long.txt; echo status $?");
            h.waitFor("the first screen", x -> x.line(18).startsWith("--More--"));
            h.ctrl('C');
            h.waitForText("status 130");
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

            // Typed ahead, before bash has even started the program (#85): as on Linux, all of it reaches the program.
            clear(h);
            h.enter("sort");
            h.enter("pear");
            h.enter("apple");
            h.ctrl('D');
            h.waitFor("the typed-ahead lines sorted", x -> x.screen().startsWith("/ $ sort\npear\napple\napple\npear\n/ $\n"));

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
