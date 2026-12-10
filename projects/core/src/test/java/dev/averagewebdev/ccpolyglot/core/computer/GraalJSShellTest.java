// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 18.5: the ROM's process model on GraalJS, a context per process. The real bios boots the OS and bash; every
 * command is a process of its own (/rom/lang/js/os/process), started and waited for through the kernel: pipes, redirects,
 * job control (Ctrl+C, Ctrl+Z, fg, bg), signals and services.
 */
class GraalJSShellTest {
    private static MemoryMount programs() {
        return new MemoryMount()
            .addFile("who.js", """
                console.log('pid ' + process.pid + ' ppid ' + process.ppid + ' tty ' + process.stdout.isTTY);
                """)
            .addFile("fails.js", """
                export function main() { throw new Error('it failed'); }
                """)
            .addFile("exit3.js", """
                process.on('exit', (code) => console.log('exit listener ' + code));
                process.exitCode = 3;
                """)
            .addFile("trap.js", """
                process.on('SIGTERM', () => { console.log('got SIGTERM'); process.exit(7); });
                console.log('trap ready');
                setInterval(() => {}, 1000);
                """)
            .addFile("forever.js", """
                console.log('forever started');
                setInterval(() => {}, 1000);
                """)
            .addFile("parent.js", """
                const { spawn } = require('child_process');
                spawn('/polite.js', [], { stdio: 'inherit' });
                spawn('/stubborn.js', [], { stdio: 'inherit' });
                setTimeout(() => process.exit(0), 1000);
                """)
            .addFile("polite.js", """
                process.on('SIGTERM', () => { require('fs').writeFileSync('/cleaned', 'polite cleaned up'); process.exit(0); });
                console.log('polite ready');
                setInterval(() => {}, 1000);
                """)
            .addFile("stubborn.js", """
                process.on('SIGTERM', () => console.log('stubborn ignores SIGTERM'));
                console.log('stubborn ready');
                setInterval(() => {}, 1000);
                """)
            .addFile("gone.js", """
                const system = require('system');
                const alive = () => system.processes().some((p) => p.argv.some((a) => a.includes('stubborn')));
                const timer = setInterval(() => { if (!alive()) { console.log('stubborn gone'); clearInterval(timer); } }, 100);
                """)
            .addFile("srv/beacon.js", """
                const service = require('service');
                console.log('beacon up as ' + service.current());
                setInterval(() => {}, 1000);
                """);
    }

    private static void waitForPrompt(TerminalHarness h, String cwd) {
        h.waitFor("an empty '" + cwd + " $' prompt", x -> x.line(x.cursorY()).equals(cwd + " $"), 400);
    }

    @Test
    void bash_boots_and_runs_programs_as_processes() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("echo hello from graal");
            h.waitForText("hello from graal");
            waitForPrompt(h, "/");
            h.enter("/who.js");
            h.waitFor("the program's process", x -> x.screen().matches("(?s).*pid \\d+ ppid \\d+ tty true.*"));
            waitForPrompt(h, "/");
            h.enter("/exit3.js; echo status $?");
            h.waitForText("exit listener 3");
            h.waitForText("status 3");
            waitForPrompt(h, "/");
            h.enter("/fails.js");
            h.waitForText("it failed");
            waitForPrompt(h, "/");
        }
    }

    @Test
    void pipes_and_redirects() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("echo one two | wc -w");
            h.waitFor("the word count", x -> x.screen().contains("\n2") || x.screen().lines().anyMatch(l -> l.trim().equals("2")));
            waitForPrompt(h, "/");
            h.enter("/who.js > /out.txt; cat /out.txt | grep pid");
            h.waitFor("the redirected output", x -> x.screen().contains("tty false"));
            waitForPrompt(h, "/");
        }
    }

    @Test
    void ctrl_c_and_ctrl_z() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("/forever.js");
            h.waitForText("forever started");
            h.ctrl('C');
            waitForPrompt(h, "/");
            h.enter("/forever.js");
            h.waitFor("the second run", x -> x.screen().split("forever started", -1).length == 3);
            h.ctrl('Z');
            h.waitForText("Stopped");
            waitForPrompt(h, "/");
            h.enter("fg");
            h.ticks(10);
            h.ctrl('C');
            waitForPrompt(h, "/");
            h.enter("jobs; echo done");
            h.waitForText("done");
        }
    }

    @Test
    void signals_reach_listeners() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("/trap.js &");
            h.waitForText("trap ready");
            h.enter("kill %1; wait; echo status $?");
            h.waitForText("got SIGTERM");
            h.waitForText("status 7");
            waitForPrompt(h, "/");
        }
    }

    @Test
    void a_jobs_children_get_sigterm_then_sigkill() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("/parent.js");
            h.waitForText("polite ready");
            h.waitForText("stubborn ready");
            h.waitForText("stubborn ignores SIGTERM");
            waitForPrompt(h, "/");
            h.enter("cat /cleaned");
            h.waitForText("polite cleaned up");
            waitForPrompt(h, "/");
            h.enter("/gone.js");
            h.waitForText("stubborn gone");
            waitForPrompt(h, "/");
        }
    }

    @Test
    void the_repl_awaits_at_the_top_level() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("js");
            h.waitForText("GraalJS");
            h.enter("let v = await new Promise(r => setTimeout(() => r(40), 50)); v + 2");
            h.waitFor("the awaited result", x -> x.screen().lines().anyMatch(l -> l.trim().equals("42")));
            h.enter("v * 10");
            h.waitFor("the variable kept", x -> x.screen().lines().anyMatch(l -> l.trim().equals("400")));
            h.enter("import { basename } from 'path'; import * as os from 'os'; basename('/a/b.txt') + ' ' + typeof os.uptime");
            h.waitFor("the imported names", x -> x.screen().contains("b.txt function"));
            h.enter("basename('/x/y')");
            h.waitFor("an imported name kept", x -> x.screen().lines().anyMatch(l -> l.contains("'y'") || l.trim().equals("y")));
            h.enter(".exit");
            waitForPrompt(h, "/");
        }
    }

    @Test
    void services_run_as_processes_of_the_root() {
        try (var h = TerminalHarness.bootGraal(programs())) {
            waitForPrompt(h, "/");
            h.enter("mkdir -p /etc/services; echo '{\"exec\": [\"/srv/beacon.js\"]}' > /etc/services/beacon.json");
            waitForPrompt(h, "/");
            h.enter("systemctl start beacon; systemctl status beacon");
            h.waitFor("the service running", x -> x.screen().contains("running"));
            waitForPrompt(h, "/");
            h.enter("cat /var/log/beacon.log");
            h.waitForText("beacon up as beacon");
            waitForPrompt(h, "/");
            h.enter("systemctl stop beacon; systemctl status beacon");
            h.waitFor("the service stopped", x -> x.screen().contains("inactive"));
            assertTrue(h.screen().contains("inactive"), h.screen());
        }
    }
}
