// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http

import dev.averagewebdev.ccpolyglot.core.CoreConfig
import dev.averagewebdev.ccpolyglot.core.apis.http.HttpServer.Companion.runServer
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Action
import dev.averagewebdev.ccpolyglot.core.apis.http.options.AddressRule
import dev.averagewebdev.ccpolyglot.core.computer.TerminalHarness
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

/**
 * What `fetch` and `WebSocket` do to the lifetime of a program (a job of the real shell): an open socket and a pending
 * request keep it alive, a finished request does not, and ending the program (Ctrl+C, `process.exit`) closes the
 * connections it left open and frees their slots.
 */
class WebGlobalsLifetimeTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun before() {
            CoreConfig.httpRules = listOf(AddressRule.parse("*", OptionalInt.empty(), Action.ALLOW.toPartial()))
        }

        @JvmStatic
        @AfterAll
        fun after() {
            CoreConfig.httpRules = Collections.unmodifiableList(
                listOf(
                    AddressRule.parse("\$private", OptionalInt.empty(), Action.DENY.toPartial()),
                    AddressRule.parse("*", OptionalInt.empty(), Action.ALLOW.toPartial()),
                ),
            )
        }

        private fun programs(port: Int) = MemoryMount()
            .addFile("socket.js", "var ws = new WebSocket('ws://127.0.0.1:$port/ws'); ws.onopen = function () { console.log('opened'); };")
            .addFile("socket-exit.js", "var ws = new WebSocket('ws://127.0.0.1:$port/ws'); ws.onopen = function () { console.log('opened'); process.exit(0); };")
            .addFile("fetched.js", "fetch('http://127.0.0.1:$port/').then(function (r) { return r.text(); }).then(function (t) { console.log('got ' + t); });")
            .addFile("hang.js", "fetch('http://127.0.0.1:$port/hang').then(function () { console.log('answered'); }, function (e) { console.log('failed ' + e.message); });")

        private fun waitForPrompt(h: TerminalHarness) {
            h.waitFor("an empty '/ $' prompt") { it.line(it.cursorY()) == "/ $" }
        }

        private fun clearScreen(h: TerminalHarness) {
            h.enter("clear")
            waitForPrompt(h)
            h.waitFor("an empty screen") { x -> (0 until 19).none { x.line(it).contains("opened") } }
        }

        private fun waitUntil(what: String, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + 10_000
            while (!condition() && System.currentTimeMillis() < deadline) Thread.sleep(20)
            assertTrue(condition(), what)
        }

        private fun count(h: TerminalHarness, line: String) = (0 until 19).count { h.line(it) == line }
    }

    @Test
    fun `an open WebSocket keeps the program alive until it is terminated`() {
        runServer { server ->
            TerminalHarness.boot(programs(server.port)).use { h ->
                waitForPrompt(h)
                // More programs than the computer has websocket slots: every one of them must give its slot back.
                repeat(CoreConfig.httpMaxWebsockets + 2) { round ->
                    clearScreen(h)
                    h.enter("/socket.js")
                    h.waitFor("the socket to open (round ${round + 1})") { count(it, "opened") == 1 }
                    h.ticks(30)
                    assertTrue(h.line(h.cursorY()) != "/ $", "the program is still running\n" + h.dump())
                    assertEquals(1, server.stats.websocketsOpen.get())

                    h.ctrl('C'.code)
                    waitForPrompt(h)
                    waitUntil("the server saw the connection close") { server.stats.websocketsOpen.get() == 0 }
                }
            }
        }
    }

    @Test
    fun `process exit closes the open WebSocket`() {
        runServer { server ->
            TerminalHarness.boot(programs(server.port)).use { h ->
                waitForPrompt(h)
                repeat(CoreConfig.httpMaxWebsockets + 1) { round ->
                    clearScreen(h)
                    h.enter("/socket-exit.js")
                    h.waitFor("the socket to open (round ${round + 1})") { count(it, "opened") == 1 }
                    waitForPrompt(h)
                    waitUntil("the server saw the connection close") { server.stats.websocketsOpen.get() == 0 }
                }
            }
        }
    }

    @Test
    fun `a finished fetch does not keep the program alive`() {
        runServer { server ->
            TerminalHarness.boot(programs(server.port)).use { h ->
                waitForPrompt(h)
                h.enter("/fetched.js")
                h.waitForText("got Hello, world!")
                waitForPrompt(h)
            }
        }
    }

    @Test
    fun `a pending fetch keeps the program alive and is aborted with it`() {
        val limit = CoreConfig.httpMaxRequests
        CoreConfig.httpMaxRequests = 2
        try {
            pendingFetches()
        } finally {
            CoreConfig.httpMaxRequests = limit
        }
    }

    private fun pendingFetches() {
        runServer { server ->
            TerminalHarness.boot(programs(server.port)).use { h ->
                waitForPrompt(h)
                val started = AtomicInteger()
                // More programs than the computer has request slots: every one of them must give its slot back.
                repeat(CoreConfig.httpMaxRequests + 2) {
                    h.enter("/hang.js")
                    val expected = started.incrementAndGet()
                    waitUntil("the request reached the server") { server.stats.hangStarted.get() == expected }
                    h.ticks(20)
                    assertTrue(h.line(h.cursorY()) != "/ $", "the program waits for the response\n" + h.dump())
                    h.ctrl('C'.code)
                    waitForPrompt(h)
                    waitUntil("the server saw the request's connection close") { server.stats.hangClosed.get() == started.get() }
                }
            }
        }
    }
}
