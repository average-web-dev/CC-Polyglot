// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.engine.MachineEngines;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static dev.averagewebdev.ccrhino.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The {@code js} REPL (#42) typed into the real bios, OS and bash: results, variables, unfinished input, errors,
 * completion, the dot commands, Ctrl+C on a running input, Ctrl+D, the history file. The evaluator alone is tested by
 * {@code stdio/repl.ts}.
 */
class StdioReplTest {
    private static final boolean GRAAL = !MachineEngines.RHINO.equals(ComputerBootstrap.ENGINE);

    /**
     * An input that runs until Ctrl+C. On GraalJS a blocking call blocks the REPL's whole process, so Ctrl+C (a key in
     * raw mode) is only read after it: there it is a pending promise.
     */
    private static final String WAIT = GRAAL ? "require('system/promises').sleep(100000)" : "require('system').sleep(100000)";

    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("work/lib.js", "module.exports = { answer: 42 };\n")
            .addFile("work/session.js", "let loaded = 20;\nloaded + 1\n")
            .addFile("leaked.js", """
                exports.main = function () {
                    require('probe').record(typeof globalThis.kept + ',' + typeof globalThis.implicit);
                };
                """);
    }

    private static void waitForShell(TerminalHarness h, String cwd) {
        h.waitFor("an empty '" + cwd + " $' prompt", x -> x.line(x.cursorY()).equals(cwd + " $"));
    }

    private static void start(TerminalHarness h) {
        h.enter("js");
        h.waitForText("Welcome to the JavaScript REPL");
        waitForPrompt(h);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '>' prompt", x -> x.line(x.cursorY()).equals(">"));
    }

    /** Wait until a row of the screen is exactly {@code text} (a result, not the echoed input). */
    private static void waitForLine(TerminalHarness h, String text) {
        h.waitFor("a row '" + text + "'", x -> {
            for (var y = 0; y < 19; y++) if (x.line(y).equals(text)) return true;
            return false;
        });
    }

    /** On a cleared screen, enter an input and wait for its result row and the next prompt. */
    private static void eval(TerminalHarness h, String input, String result) {
        h.enter("console.clear()");
        h.waitFor("a cleared screen", x -> x.line(0).equals("undefined") && x.line(1).equals(">"));
        h.enter(input);
        waitForLine(h, result);
        waitForPrompt(h);
    }

    @Test
    void results_variables_multiline_and_errors() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            start(h);
            h.enter("1 + 41");
            waitForLine(h, "42");
            h.enter("let answer = 6 * 7");
            waitForLine(h, "undefined");
            h.enter("answer + 1");
            waitForLine(h, "43");
            h.enter("var sys = require('system'); sys.sleep(1); 'statements'");
            waitForLine(h, "'statements'");
            h.enter("function twice(x) {");
            h.waitFor("the continuation prompt", x -> x.line(x.cursorY()).equals("..."));
            h.enter("  return x * 2;");
            h.enter("}");
            waitForPrompt(h);
            h.enter("twice(50)");
            waitForLine(h, "100");
            h.enter("_ + 1");
            waitForLine(h, "101");
            h.enter("[1, 2,");
            h.enter(" 3].length");
            waitForLine(h, "3");
            h.enter("missing + 1");
            h.waitForText("Uncaught ReferenceError");
            waitForPrompt(h);
            eval(h, "answer", "42");
            h.enter("Promise.resolve('settled')");
            waitForLine(h, "'settled'");
            h.enter("Promise.reject(new Error('refused'))");
            h.waitForText("Uncaught Error: refused");
            waitForPrompt(h);
            h.enter("_error.message");
            waitForLine(h, "'refused'");
            h.enter(".exit");
            waitForShell(h, "/");
        }
    }

    @Test
    void completion() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            start(h);
            h.type("Math.fl");
            h.key(KEY_TAB);
            h.waitForText("> Math.floor");
            h.key(KEY_ENTER);
            waitForLine(h, "[Function: floor]");
            h.enter("let longVariable = 7");
            waitForPrompt(h);
            h.type("longVa");
            h.key(KEY_TAB);
            h.waitForText("> longVariable");
            h.key(KEY_ENTER);
            waitForLine(h, "7");
            h.type("require('readl");
            h.key(KEY_TAB);
            h.waitForText("> require('readline");
            h.type("').createInterface.name");
            h.key(KEY_ENTER);
            waitForLine(h, "'createInterface'");
        }
    }

    @Test
    void dot_commands_and_require() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            h.enter("cd /work");
            waitForShell(h, "/work");
            start(h);
            h.enter(".help");
            h.waitForText(".load     Run a file in the REPL");
            waitForPrompt(h);
            eval(h, "require('./lib').answer", "42");
            eval(h, "let kept = 'k'; implicit = 'i'", "'i'");
            h.enter(".save saved.js");
            h.waitForText("Session saved to: saved.js");
            waitForPrompt(h);
            h.enter(".clear");
            h.waitForText("Clearing context...");
            waitForPrompt(h);
            eval(h, "typeof kept + typeof implicit", "'undefinedundefined'");
            h.enter(".load saved.js");
            waitForLine(h, "'i'");
            waitForPrompt(h);
            eval(h, "kept", "'k'");
            h.enter(".load session.js");
            waitForLine(h, "21");
            waitForPrompt(h);
            h.enter(".load missing.js");
            h.waitForText("Failed to load: missing.js");
            waitForPrompt(h);
            h.enter("let unfinished = [");
            h.waitFor("the continuation prompt", x -> x.line(x.cursorY()).equals("..."));
            h.enter(".break");
            waitForPrompt(h);
            h.enter(".nothing");
            h.waitForText("Invalid REPL keyword: .nothing");
            waitForPrompt(h);
            h.enter(".exit");
            waitForShell(h, "/work");

            // The REPL's variables were never globals of the computer.
            h.enter("/leaked.js");
            h.waitForProbe(1);
            assertEquals("undefined,undefined", h.probe().get(0));
        }
    }

    @Test
    void ctrl_c_stops_a_running_input() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            start(h);
            h.enter("let before = 1");
            waitForPrompt(h);
            for (var input : new String[]{ WAIT, "new Promise(function () {})", GRAAL
                ? "(function loop() { return require('system/promises').sleep(1).then(loop); })()"
                : "while (true) require('system').sleep(1)" }) {
                h.enter(input);
                h.ticks(5);
                h.ctrl('C');
                h.waitForText("Script execution was interrupted by Ctrl+C");
                waitForPrompt(h);
                eval(h, "before + 1", "2");
            }

            // A program the input runs is ended first, so nothing is left behind.
            h.enter(GRAAL ? "new Promise(function (done) { require('child_process').exec('sleep 100', done); })"
                : "require('child_process').execSync('sleep 100')");
            h.ticks(10);
            h.ctrl('C');
            h.waitForText("Script execution was interrupted by Ctrl+C");
            waitForPrompt(h);
            eval(h, "require('system').processes().filter(p => p.ppid === process.pid"
                + " || /sleep/.test(p.argv.join(' '))).length", "0");

            // On an empty line Ctrl+C asks, a second time it exits.
            h.ctrl('C');
            h.waitForText("(To exit, press Ctrl+C again");
            waitForPrompt(h);
            h.ctrl('C');
            waitForShell(h, "/");
        }
    }

    /** Lines typed while an input runs wait for it; Ctrl+C drops them; piped input ends only after the last input. */
    @Test
    void type_ahead_and_piped_input() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            start(h);
            h.enter("require('system').sleep(20); 'slow'");
            h.enter("'typed ahead'");
            waitForLine(h, "'slow'");
            waitForLine(h, "'typed ahead'");
            waitForPrompt(h);

            h.enter("console.clear()");
            h.waitFor("a cleared screen", x -> x.line(0).equals("undefined") && x.line(1).equals(">"));
            h.enter(WAIT);
            h.ticks(3);
            h.enter("'dropped'");
            h.ctrl('C');
            h.waitForText("Script execution was interrupted by Ctrl+C");
            waitForPrompt(h);
            eval(h, "'still interruptible'", "'still interruptible'");
            h.enter(WAIT);
            h.ticks(3);
            h.ctrl('C');
            h.waitForText("Script execution was interrupted by Ctrl+C");
            waitForPrompt(h);
            for (var y = 0; y < 19; y++) assertNotEquals("'dropped'", h.line(y), "a dropped line ran");
            h.enter(".exit");
            waitForShell(h, "/");

            h.enter("clear");
            h.enter("echo \"require('system').sleep(5); 'piped' + 1\" | js");
            h.waitForText("'piped1'");
            waitForShell(h, "/");
        }
    }

    @Test
    void ctrl_d_exits_and_the_history_stays() {
        try (var h = TerminalHarness.boot(files())) {
            waitForShell(h, "/");
            start(h);
            h.enter("'first'");
            waitForLine(h, "'first'");
            h.enter("'second'");
            waitForLine(h, "'second'");
            h.ctrl('D');
            waitForShell(h, "/");

            start(h);
            h.key(KEY_UP);
            h.waitFor("the last input of the session before", x -> x.line(x.cursorY()).equals("> 'second'"));
            h.key(KEY_UP);
            h.waitFor("the one before it", x -> x.line(x.cursorY()).equals("> 'first'"));
            h.ctrl('U');
            h.enter(".exit");
            waitForShell(h, "/");
        }
    }
}
