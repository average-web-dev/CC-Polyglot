// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http

import dev.averagewebdev.ccpolyglot.core.CoreConfig
import dev.averagewebdev.ccpolyglot.core.apis.http.HttpServer.Companion.runServer
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Action
import dev.averagewebdev.ccpolyglot.core.apis.http.options.AddressRule
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.greaterThanOrEqualTo
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.*

/**
 * `fetch` and `WebSocket` (M2, 17.9 / 17.10) on a real computer with the ROM mounted, against the local test server
 * of the HTTP tests. The programs are the TypeScript fixtures `fetch.ts`, `websocket.ts` and `fetch-disabled.ts`
 * (`src/test/ts/stdio/`), and `download.ts` for the programs `wget` and `curl` (M5); the port of the server is in `/server.js`.
 * Lua's `http` and `websocket` (20.L L6d, L6e) run `src/test/lua/stdio/http.lua`, `websocket.lua` and `http-disabled.lua`, with the port in `/server.lua`;
 * CraftOS's `http` (20.3 D) runs the CC scripts `src/test/lua/craftos/http.lua` and `http-disabled.lua`.
 */
class WebGlobalsHttpTest {
    companion object {
        private const val MAX_SECONDS = 40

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

        private fun resource(name: String): String {
            val stream = WebGlobalsHttpTest::class.java.classLoader.getResourceAsStream(ComputerBootstrap.fixtures() + "/stdio/$name")
            return String(requireNotNull(stream) { name }.use { it.readAllBytes() }, Charsets.UTF_8)
        }

        private fun luaResource(name: String): String {
            val stream = WebGlobalsHttpTest::class.java.classLoader.getResourceAsStream("lua-fixtures/stdio/$name")
            return String(requireNotNull(stream) { name }.use { it.readAllBytes() }, Charsets.UTF_8)
        }

        /** A Lua test (`src/test/lua/stdio/`) run as a program by a JS runner; the port is in `/server.lua`. */
        private fun runLua(name: String, port: Int) {
            val runner = """
                import { spawnSync } from 'child_process';
                const result = spawnSync('/test.lua', [], { stdio: 'pipe' });
                if (result.status !== 0) {
                    throw new Error(`test.lua ended with ${'$'}{result.status ?? result.signal}\n${'$'}{result.stdout}${'$'}{result.stderr}`);
                }
            """.trimIndent()
            val mount = MemoryMount()
                .addFile("test.js", runner)
                .addFile("prelude.lua", luaResource("prelude.lua"))
                .addFile("test.lua", luaResource(name))
                .addFile("server.lua", "return { port = $port }")
            ComputerBootstrap.run(mount, { }, MAX_SECONDS)
        }

        /** A CC script (`src/test/lua/craftos/`) run by `craftos -s`; it passes when it prints `<name> ok`. */
        private fun runCraftOS(name: String, port: Int) {
            val stream = WebGlobalsHttpTest::class.java.classLoader.getResourceAsStream("lua-fixtures/craftos/$name")
            val script = String(requireNotNull(stream) { name }.use { it.readAllBytes() }, Charsets.UTF_8)
            val marker = name.removeSuffix(".lua") + " ok"
            val runner = """
                import { spawnSync } from 'child_process';
                const result = spawnSync('craftos', ['-s', '/cc.lua'], { stdio: 'pipe' });
                if (result.status !== 0 || !String(result.stdout).includes('$marker')) {
                    throw new Error(`craftos ended with ${'$'}{result.status ?? result.signal}\n${'$'}{result.stdout}${'$'}{result.stderr}`);
                }
            """.trimIndent()
            val mount = MemoryMount()
                .addFile("test.js", runner)
                .addFile("cc.lua", script)
                .addFile("server.lua", "return { port = $port }")
            ComputerBootstrap.run(mount, { }, MAX_SECONDS)
        }

        private fun run(name: String, port: Int) {
            val mount = MemoryMount()
                .addFile("prelude.js", resource("prelude.js"))
                .addFile("test.js", resource(name))
                .addFile("server.js", "module.exports = { port: $port };")
            ComputerBootstrap.run(mount, { }, MAX_SECONDS)
        }
    }

    @Test
    fun `fetch against the test server`() {
        runServer { server ->
            run("fetch.js", server.port)

            // The two concurrent requests were both answered, the aborted-before ones never reached the server.
            assertThat("Requests to /seq", server.stats.sequence.get(), equalTo(2))
            // Aborting a request closes its connection.
            assertThat("Requests to /hang", server.stats.hangStarted.get(), greaterThanOrEqualTo(3))
            val deadline = System.currentTimeMillis() + 5000
            while (server.stats.hangClosed.get() < server.stats.hangStarted.get() && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            assertThat("Aborted requests were closed", server.stats.hangClosed.get(), equalTo(server.stats.hangStarted.get()))
        }
    }

    @Test
    fun `WebSocket against the test server`() {
        runServer { server -> run("websocket.js", server.port) }
    }

    @Test
    fun `wget and curl against the test server`() {
        runServer { server -> run("download.js", server.port) }
    }

    @Test
    fun `Lua's http against the test server`() {
        runServer { server ->
            runLua("http.lua", server.port)
            assertThat("Requests to /seq", server.stats.sequence.get(), equalTo(2))
            val deadline = System.currentTimeMillis() + 5000
            while (server.stats.hangClosed.get() < server.stats.hangStarted.get() && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            assertThat("Requests to /hang", server.stats.hangStarted.get(), equalTo(2))
            assertThat("Given-up requests were closed", server.stats.hangClosed.get(), equalTo(2))
        }
    }

    @Test
    fun `Lua's websocket against the test server`() {
        runServer { server -> runLua("websocket.lua", server.port) }
    }

    @Test
    fun `CraftOS's http against the test server`() {
        runServer { server -> runCraftOS("http.lua", server.port) }
    }

    @Test
    fun `CraftOS has no http when HTTP is turned off`() {
        CoreConfig.httpEnabled = false
        try {
            runCraftOS("http-disabled.lua", 0)
        } finally {
            CoreConfig.httpEnabled = true
        }
    }

    @Test
    fun `Lua's http fails when HTTP is turned off`() {
        CoreConfig.httpEnabled = false
        try {
            runLua("http-disabled.lua", 0)
        } finally {
            CoreConfig.httpEnabled = true
        }
    }

    @Test
    fun `fetch and WebSocket fail when HTTP is turned off`() {
        CoreConfig.httpEnabled = false
        try {
            run("fetch-disabled.js", 0)
        } finally {
            CoreConfig.httpEnabled = true
        }
    }
}
