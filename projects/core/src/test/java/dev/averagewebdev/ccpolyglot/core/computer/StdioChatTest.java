// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The program {@code chat} (M5) on the real boot: a split screen over rednet; the host takes part itself. The messages
 * are CC: Tweaked's chat: a client written as CC's ({@code cc-client.js}) joins our room, ours joins a host written as
 * CC's ({@code cc-host.js}).
 */
class StdioChatTest {
    /** {@code /run.js prog args…} runs a program on the shell's TTY and records its exit code. */
    private static MemoryMount programs() {
        return new MemoryMount().addFile("run.js", """
            var cp = require('child_process');
            exports.main = function (args) {
                var r = cp.spawnSync(args[0], args.slice(1));
                require('probe').record(r.status);
            };
            """)
            // CC's chat client: logs in as "cc", answers the host's pings, says hello, logs out when told.
            .addFile("cc-client.js", """
                var rednet = require('rednet');
                var rp = require('rednet/promises');
                var me = 4242;
                exports.main = async function () {
                    var host;
                    while (host === undefined) host = await rp.lookup('chat', 'lobby', { timeout: 0.5 });
                    var send = function (sType, extra) {
                        return rp.send(host, Object.assign({ sType: sType, nUserID: me }, extra), 'chat');
                    };
                    var alive = setInterval(function () {}, 60000);
                    rednet.on('message', function (m) {
                        var msg = m.message;
                        if (m.protocol !== 'chat' || m.sender !== host || msg === null || msg.nUserID !== me) return;
                        if (msg.sType === 'ping to client') send('pong to server');
                        if (msg.sType === 'text' && msg.sText === '<ann> bye cc') {
                            send('logout').then(function () { clearInterval(alive); });
                        }
                    });
                    await send('login', { sUsername: 'cc' });
                    await send('chat', { sText: 'hi from cc' });
                };
                """)
            // CC's chat host, cut down: greets, pings, echoes, kicks on "kick me".
            .addFile("cc-host.js", """
                var rednet = require('rednet');
                var rp = require('rednet/promises');
                exports.main = function () {
                    rednet.host('chat', 'ccroom');
                    var nicks = new Map();
                    var send = function (to, user, sType, sText) {
                        var message = { sType: sType, nUserID: user };
                        if (sText !== undefined) message.sText = sText;
                        return rp.send(to, message, 'chat');
                    };
                    rednet.on('message', function (m) {
                        var msg = m.message;
                        if (m.protocol !== 'chat' || msg === null || typeof msg !== 'object') return;
                        if (msg.sType === 'login') {
                            nicks.set(msg.nUserID, msg.sUsername);
                            send(m.sender, msg.nUserID, 'text', '* ' + msg.sUsername + ' has joined the chat');
                            send(m.sender, msg.nUserID, 'ping to client');
                        } else if (msg.sType === 'pong to server') {
                            send(m.sender, msg.nUserID, 'text', '* pong received');
                        } else if (msg.sType === 'chat' && msg.sText === 'kick me') {
                            send(m.sender, msg.nUserID, 'kick');
                        } else if (msg.sType === 'chat') {
                            send(m.sender, msg.nUserID, 'text', '<' + nicks.get(msg.nUserID) + '> ' + msg.sText);
                        }
                    });
                    setInterval(function () {}, 60000);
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
            h.waitFor("both greetings", x -> x.rowOf("* Connected Users: ann") >= 0 && x.rowOf("hosting lobby as ann") >= 0);
            assertEquals(-1, h.rowOf("shell screen"), "chat takes the screen\n" + h.dump());

            h.enter("hello there");
            h.waitForText("<ann> hello there");
            h.enter("/me waves");
            h.waitForText("* ann waves");
            h.enter("/nick bob");
            h.waitForText("* ann is now known as bob");
            h.enter("/users");
            h.waitForText("* Connected Users:");
            h.waitForText("* bob");
            h.enter("/help");
            h.waitForText("/quit          leave");
            h.enter("/bogus");
            h.waitForText("* Unrecognised command: /bogus");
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
            h.waitForText("* Connected Users: ann");
            h.enter("/quit");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
        }
    }

    @Test
    void ccs_client_joins_our_room() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/cc-client.js &");
            waitForPrompt(h);
            h.enter("/run.js chat host lobby ann");
            h.waitForText("* cc has joined the chat");
            h.waitForText("<cc> hi from cc");
            h.enter("bye cc");
            h.waitForText("* cc has left the chat");
            h.enter("/quit");
            h.waitForProbe(1);
            assertEquals(0.0, ((Number) h.probe().get(0)).doubleValue());
        }
    }

    @Test
    void we_join_ccs_room() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h);
            h.enter("/cc-host.js &");
            waitForPrompt(h);
            h.enter("/run.js chat join ccroom bob");
            h.waitForText("* bob has joined the chat");
            // Our client answered the host's ping.
            h.waitForText("* pong received");
            h.enter("hello");
            h.waitForText("<bob> hello");
            h.enter("kick me");
            h.waitForText("* disconnected by the host");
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
