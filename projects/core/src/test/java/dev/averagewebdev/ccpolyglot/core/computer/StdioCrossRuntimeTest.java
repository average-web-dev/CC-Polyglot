// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.lang.test.TestPrograms;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Programs of two languages on one computer (Phase 19.5): JavaScript and the test language ({@code lang.test}, a
 * runtime off the shared host with a thread per process), typed into the real init, OS and bash. The kernel starts each
 * in the runtime of its language; they share pipes and TTYs, signals, job control, the process table and messages.
 */
class StdioCrossRuntimeTest {
    static {
        TestPrograms.register("/bin/upper.test", self -> {
            for (var text = self.read(); text != null; text = self.read()) self.write(text.toUpperCase(Locale.ROOT));
            return 0;
        });
        TestPrograms.register("/bin/exit.test", self -> Integer.parseInt(self.args().getFirst()));
        TestPrograms.register("/bin/hang.test", self -> {
            self.write("hanging\n");
            while (true) self.sleep(50);
        });
        TestPrograms.register("/bin/trap.test", self -> {
            var caught = new AtomicBoolean();
            self.onSignal(Signal.SIGTERM, () -> caught.set(true));
            self.write("trapping\n");
            while (!caught.get()) self.sleep(50);
            self.write("caught SIGTERM\n");
            return 5;
        });
        TestPrograms.register("/bin/pong.test", self -> {
            var message = self.receive();
            var n = ((MapValue) message.data()).getLong("n");
            self.send(message.from(), ScriptValue.from(ScriptObject.of(Map.of("n", n + 1))));
            return 7;
        });
    }

    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("bin/upper.test", "")
            .addFile("bin/exit.test", "")
            .addFile("bin/hang.test", "")
            .addFile("bin/trap.test", "")
            .addFile("bin/pong.test", "")
            .addFile("bin/bad", "#!/bin/nothing\n")
            .addFile("hello.txt", "hello world\n")
            .addFile("pingpong.js", """
                const kernel = require('internal/kernel');
                const info = kernel.spawn({ argv: ['bash', '/bin/pong.test'], cwd: '/' });
                kernel.start(info.pid, { program: '/bin/pong.test' });
                kernel.send(info.pid, { n: 41 });
                const reply = kernel.receive();
                console.log('reply ' + reply.data.n + (reply.from === info.pid ? ' from pong' : ' from someone else'));
                console.log('pong exited ' + kernel.waitpid(info.pid).code);
                """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '/ $' prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    private static void clear(TerminalHarness h) {
        h.enter("clear");
        h.waitFor("a cleared screen", x -> x.cursorY() == 0 && x.line(0).equals("/ $"));
    }

    @Test
    void a_pipeline_runs_programs_of_both_languages() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            clear(h);
            h.enter("cat /hello.txt | /bin/upper.test | cat; echo status $?");
            h.waitForText("HELLO WORLD");
            h.waitForText("status 0");
            waitForPrompt(h);
            h.enter("/bin/exit.test 3; echo status $?");
            h.waitForText("status 3");
            waitForPrompt(h);
            h.enter("/bin/bad; echo status $?");
            h.waitForText("bash: /bin/bad: cannot execute: exec format error");
            h.waitForText("status 126");
            waitForPrompt(h);
        }
    }

    @Test
    void job_control_and_signals_reach_the_other_runtime() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            clear(h);
            h.enter("/bin/hang.test");
            h.waitForText("hanging");
            h.ctrl('C');
            waitForPrompt(h);
            h.enter("echo status $?");
            h.waitForText("status 130");
            waitForPrompt(h);

            clear(h);
            h.enter("/bin/hang.test");
            h.waitForText("hanging");
            h.ctrl('Z');
            h.waitForText("[1]+  Stopped                 /bin/hang.test");
            waitForPrompt(h);
            clear(h);
            h.enter("ps");
            h.waitFor("the stopped process in ps", x -> x.screen().lines().anyMatch(line -> line.matches(".*\\sT\\s+\\d+:\\d+\\s+hang\\.test\\s*\\|?")));
            waitForPrompt(h);
            h.enter("fg");
            h.waitFor("hang in the foreground", x -> x.line(x.cursorY() - 1).equals("/bin/hang.test"));
            h.ctrl('C');
            waitForPrompt(h);
            h.enter("echo status $?");
            h.waitForText("status 130");
            waitForPrompt(h);

            clear(h);
            h.enter("/bin/trap.test &");
            // A background job's output lands after the prompt.
            h.waitForText("trapping");
            h.enter("kill %1");
            h.waitForText("caught SIGTERM");
            h.enter("true");
            h.waitForText("[1]+  Exit 5                  /bin/trap.test");
            waitForPrompt(h);
        }
    }

    @Test
    void processes_of_both_languages_exchange_messages() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            h.enter("/pingpong.js");
            h.waitForText("reply 42 from pong");
            h.waitForText("pong exited 7");
            waitForPrompt(h);
        }
    }
}
