// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The shell's command language and help (M7, #72 / #79 / #59), typed into the real bios, OS and bash: pipes,
 * redirects, lists, quoting and globs, background jobs and job control, the builtins, Tab completion from the
 * programs' metadata, and man.
 */
class StdioShellLanguageTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("count.js", """
                var n = 0;
                setInterval(function () { require('fs').writeFileSync('/count', String(++n)); }, 50);
                """)
            .addFile("script.sh", """
                cd /rom
                export FROM_SCRIPT=yes
                """)
            .addFile("dir/a.txt", "x")
            .addFile("dir/b.txt", "x")
            .addFile("dir/c.md", "x");
    }

    private static void waitForPrompt(TerminalHarness h, String cwd) {
        h.waitFor("an empty '" + cwd + " $' prompt", x -> x.line(x.cursorY()).equals(cwd + " $"));
    }

    /** Type a line and wait until the shell has echoed it (so that a later prompt check sees the next prompt). */
    private static void enter(TerminalHarness h, String line) {
        h.enter(line);
        h.waitFor("'" + line + "' echoed", x -> x.screen().contains("$ " + line));
    }

    private static void clear(TerminalHarness h) {
        h.enter("clear");
        h.waitFor("a cleared screen", x -> x.cursorY() == 0 && x.line(0).equals("/ $"));
    }

    /** The acceptance line of #72: `ls | grep x > f`, and the other redirects, lists, quoting and globs. */
    @Test
    void pipes_redirects_lists_quoting_and_globs() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            clear(h);
            enter(h, "ls /dir | grep txt > /found");
            waitForPrompt(h, "/");
            h.enter("cat /found");
            h.waitFor("the piped and redirected output", x -> x.rowOf("a.txt") >= 0 && x.rowOf("b.txt") >= 0);
            assertEquals(-1, h.rowOf("c.md"), h.dump());
            waitForPrompt(h, "/");

            clear(h);
            h.enter("echo one > /f; echo two >> /f; grep -c o < /f");
            h.waitFor("lines counted from a file on stdin", x -> x.line(1).equals("2"));
            waitForPrompt(h, "/");
            h.enter("nope 2> /err; cat /err");
            h.waitForText("bash: nope: command not found");
            waitForPrompt(h, "/");
            h.enter("ls /missing 2>&1 | grep -c missing");
            h.waitFor("stderr into the pipe", x -> x.line(x.cursorY() - 1).equals("1"));
            waitForPrompt(h, "/");

            clear(h);
            h.enter("false && echo no || echo yes; true && echo and");
            h.waitFor("&& and ||", x -> x.line(1).equals("yes") && x.line(2).equals("and"));
            waitForPrompt(h, "/");
            h.enter("X=hi; echo \"a  $X\" 'b  $X' c\\ d /dir/*.txt");
            h.waitForText("a  hi b  $X c d /dir/a.txt /dir/b.txt");
            waitForPrompt(h, "/");
            h.enter("echo $?; false; echo $?");
            h.waitFor("the last status", x -> x.line(x.cursorY() - 2).equals("0") && x.line(x.cursorY() - 1).equals("1"));
            waitForPrompt(h, "/");
            h.enter("echo 'unterminated");
            h.waitFor("the syntax error", x -> x.screen().contains("bash: unexpected end of line"));
            waitForPrompt(h, "/");
        }
    }

    /** The acceptance lines of #59: `sleep 10 &` + `jobs` + `fg`; Ctrl+Z stops, `bg` continues; `wait`. */
    @Test
    void background_jobs_and_job_control() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            clear(h);
            h.enter("sleep 10 &");
            h.waitFor("the job number and pid", x -> x.line(1).matches("\\[1] \\d+"));
            waitForPrompt(h, "/");
            h.enter("jobs");
            h.waitForText("[1]+  Running                 sleep 10 &");
            waitForPrompt(h, "/");
            h.enter("fg");
            h.waitFor("sleep in the foreground", x -> x.line(x.cursorY() - 1).equals("sleep 10"));
            h.ctrl('C');
            waitForPrompt(h, "/");
            clear(h);
            enter(h, "jobs");
            waitForPrompt(h, "/");
            assertFalse(h.screen().contains("Running"), "fg took it out of the table\n" + h.dump());

            clear(h);
            h.enter("/count.js");
            h.ticks(4);
            h.ctrl('Z');
            h.waitForText("[1]+  Stopped                 /count.js");
            waitForPrompt(h, "/");
            h.enter("bg");
            h.waitForText("[1]+ /count.js &");
            waitForPrompt(h, "/");
            h.enter("cat /count");
            h.waitFor("the count", x -> x.line(x.cursorY() - 1).matches("\\d+"));
            var before = Integer.parseInt(h.line(h.cursorY() - 1));
            h.ticks(10);
            h.enter("cat /count");
            h.waitFor("the count going on in the background", x -> x.line(x.cursorY() - 1).matches("\\d+")
                && Integer.parseInt(x.line(x.cursorY() - 1)) > before);
            waitForPrompt(h, "/");
            enter(h, "kill %1");
            waitForPrompt(h, "/");
            h.enter("jobs");
            h.waitFor("the job reported as ended", x -> x.screen().contains("Terminated              /count.js"));
            waitForPrompt(h, "/");

            clear(h);
            enter(h, "sleep 0.3 & sleep 0.2 &");
            waitForPrompt(h, "/");
            h.enter("wait; echo waited $?");
            h.waitForText("waited 0");
            waitForPrompt(h, "/");
            h.enter("fg");
            h.waitForText("bash: fg: current: no such job");
            waitForPrompt(h, "/");
        }
    }

    /**
     * A background list runs in a subshell whose programs are in the background too: when they end, they leave the
     * terminal's modes to the foreground program (review of M7, finding 1). `wait` skips stopped jobs and Ctrl+C stops
     * it.
     */
    @Test
    void background_subshells_and_wait() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            clear(h);
            enter(h, "sleep 0.3 && echo x > /x &");
            waitForPrompt(h, "/");
            h.enter("vi /new.txt");
            h.waitFor("vi", x -> x.line(1).startsWith("~"));
            // The list ends meanwhile (0.3 s = 6 ticks).
            h.ticks(15);
            h.type("ihello");
            h.waitFor("vi still in raw mode on the alternate screen", x -> x.line(0).startsWith("hello")
                && x.line(1).startsWith("~"));
            h.key(KEY_ESCAPE);
            h.type(":q!");
            h.key(KEY_ENTER);
            waitForPrompt(h, "/");
            h.enter("cat /x");
            h.waitFor("the subshell ran", x -> x.line(x.cursorY() - 1).equals("x"));
            waitForPrompt(h, "/");

            clear(h);
            h.enter("/count.js");
            h.ticks(4);
            h.ctrl('Z');
            h.waitForText("[1]+  Stopped                 /count.js");
            waitForPrompt(h, "/");
            h.enter("wait; echo status $?");
            h.waitForText("bash: wait: job 1 is stopped");
            h.waitForText("status 148");
            waitForPrompt(h, "/");
            enter(h, "kill -s KILL %1");
            waitForPrompt(h, "/");
            enter(h, "true");
            h.waitForText("[1]+  Killed                  /count.js");
            waitForPrompt(h, "/");
            assertEquals(0, lines(h, "Killed"), "reported by the shell only\n" + h.dump());

            clear(h);
            enter(h, "sleep 10 &");
            waitForPrompt(h, "/");
            enter(h, "wait; echo status $?");
            h.ticks(4);
            assertNotEquals("/ $", h.line(h.cursorY()), "wait waits\n" + h.dump());
            h.ctrl('C');
            h.waitForText("status 130");
            waitForPrompt(h, "/");
        }
    }

    /**
     * A job stopped with Ctrl+Z belongs to the shell: when it is killed, the shell reports it at its next prompt, once,
     * whether the kernel's news comes before that prompt or after it.
     */
    @Test
    void killed_stopped_job_is_reported_at_a_prompt() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            for (var command : new String[]{ "kill -s KILL %1; sleep 0.2", "kill -s KILL %1" }) {
                clear(h);
                h.enter("/count.js");
                h.ticks(4);
                h.ctrl('Z');
                h.waitForText("[1]+  Stopped                 /count.js");
                waitForPrompt(h, "/");
                enter(h, command);
                waitForPrompt(h, "/");
                enter(h, "true");
                h.waitForText("[1]+  Killed                  /count.js");
                waitForPrompt(h, "/");
                assertEquals(1, h.screen().split("Killed", -1).length - 1, command + "\n" + h.dump());
                assertEquals(0, lines(h, "Killed"), command + "\n" + h.dump());
            }
        }
    }

    /** How many lines of the screen are exactly {@code text}. */
    private static int lines(TerminalHarness h, String text) {
        var n = 0;
        for (var y = 0; y < 30; y++) if (h.line(y).equals(text)) n++;
        return n;
    }

    @Test
    void builtins() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            clear(h);
            enter(h, "alias ll='ls -a'");
            waitForPrompt(h, "/");
            h.enter("type ll cd ls");
            h.waitForText("ll is aliased to `ls -a'");
            h.waitForText("cd is a shell builtin");
            h.waitForText("ls is /rom/os/bin/ls");
            waitForPrompt(h, "/");
            enter(h, "unalias ll");
            waitForPrompt(h, "/");
            h.enter("ll");
            h.waitForText("bash: ll: command not found");
            waitForPrompt(h, "/");

            clear(h);
            h.enter("source /script.sh; pwd; echo $FROM_SCRIPT");
            h.waitFor("source runs in this shell", x -> x.line(1).equals("/rom") && x.line(2).equals("yes"));
            waitForPrompt(h, "/rom");
            enter(h, "cd -");
            waitForPrompt(h, "/");
            h.enter("history 3");
            h.waitFor("the last lines", x -> x.line(x.cursorY() - 1).endsWith("history 3")
                && x.line(x.cursorY() - 2).endsWith("cd -"));
            waitForPrompt(h, "/");

            clear(h);
            h.enter("help");
            h.waitForText("See `man bash`.");
            waitForPrompt(h, "/");
            clear(h);
            h.enter("help cd");
            h.waitForText("Usage: cd [dir]");
            waitForPrompt(h, "/");
            h.enter("cd /nope /x");
            h.waitForText("bash: cd: unexpected argument '/x'");
            waitForPrompt(h, "/");
        }
    }

    /** Tab completes the options and arguments of programs from their `command` metadata (#79). */
    @Test
    void tab_completes_options_and_arguments() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h, "/");
            clear(h);
            h.type("ls --a");
            h.key(KEY_TAB);
            h.waitFor("the option completed", x -> x.line(0).equals("/ $ ls --all"));
            h.ctrl('U');

            h.type("redstone set t");
            h.key(KEY_TAB);
            h.waitFor("a choice completed", x -> x.line(0).equals("/ $ redstone set top"));
            h.ctrl('U');

            h.type("systemctl st");
            h.key(KEY_TAB);
            h.key(KEY_TAB);
            h.waitFor("the subcommands listed", x -> x.rowOf("start") >= 0 && x.screen().contains("status")
                && x.screen().contains("stop"));
            h.ctrl('U');

            h.type("cat /dir/a");
            h.key(KEY_TAB);
            h.waitFor("a file completed", x -> x.screen().contains("$ cat /dir/a.txt"));
            h.ctrl('U');

            h.type("man -s 3 f");
            h.key(KEY_TAB);
            h.waitFor("a module page completed", x -> x.screen().contains("$ man -s 3 fs"));
            h.ctrl('U');
        }
    }

    /** `man ls` pages the program's help and its man page; q quits. */
    @Test
    void man_pages() {
        try (var h = TerminalHarness.boot(files(), 51, 10)) {
            waitForPrompt(h, "/");
            h.enter("man ls");
            h.waitFor("the page", x -> x.line(0).startsWith("Usage: ls"));
            h.waitFor("the status line", x -> x.line(9).startsWith(" ls(1) lines 1-9/"));
            h.key(KEY_SPACE);
            h.waitFor("the next page", x -> !x.line(0).startsWith("Usage: ls"));
            h.type("q");
            waitForPrompt(h, "/");
            assertTrue(h.rowOf("/ $ man ls") >= 0, "the shell's screen is back\n" + h.dump());

            h.enter("man -s 3 fs");
            h.waitFor("the module's page", x -> x.line(9).startsWith(" fs(3)"));
            h.type("q");
            waitForPrompt(h, "/");
            h.enter("man nope");
            h.waitForText("man: no manual entry for nope");
            waitForPrompt(h, "/");
            h.enter("man ls | grep -c Usage");
            h.waitFor("plain text in a pipe", x -> x.line(x.cursorY() - 1).equals("1"));
            waitForPrompt(h, "/");
        }
    }
}
