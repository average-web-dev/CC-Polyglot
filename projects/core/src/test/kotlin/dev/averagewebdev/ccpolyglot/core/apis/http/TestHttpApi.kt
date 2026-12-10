// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text
import dev.averagewebdev.ccpolyglot.core.CoreConfig
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI
import dev.averagewebdev.ccpolyglot.core.apis.handles.ReadHandle
import dev.averagewebdev.ccpolyglot.core.apis.http.HttpServer.Companion.runServer
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Action
import dev.averagewebdev.ccpolyglot.core.apis.http.options.AddressRule
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpRequestHandle
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpResponseHandle
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketRequestHandle
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketHandle
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketReceiveResult
import dev.averagewebdev.ccpolyglot.test.core.computer.ScriptTaskRunner
import io.netty.buffer.Unpooled
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.*
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.lang.ref.Reference
import java.nio.ByteBuffer
import java.util.*
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class TestHttpApi {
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
    }

    @Test
    fun `Connects to a HTTP server`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}"
                val httpApi = addApi(HTTPAPI(environment))
                val request = call(httpApi, "request", url) as HttpRequestHandle

                val result = pullEvent("http_success")
                assertThat(result, array(equalTo("http_success"), equalTo(request.id()), equalTo(url), isA(HttpResponseHandle::class.java)))

                val handle = result[3] as HttpResponseHandle
                val reader = handle.extra.iterator().next() as ReadHandle
                assertThat(reader.readAll(), equalTo<Any>("Hello, world!"))
            }
        }
    }

    @Test
    fun `Connects to websocket`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val websocket = connectEvent[3] as WebsocketHandle
                call(websocket, "send", "Hello", false)

                // receive() returns a WebsocketReceiveResult record.
                val message = websocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                assertThat("Received a message", message.success, equalTo(true))
                // A text frame arrives as a string (see CoreEvents.WebsocketMessage).
                assertThat("Received a return message", message.message, equalTo<Any>("HELLO"))
                assertThat("Message is text", message.binary, equalTo(false))

                websocket.close(Optional.of(1000), Optional.of("done"))
                assertThrows<ScriptException>("Cannot send while closing") {
                    call(websocket, "send", "late", false)
                }

                // The server answers our close frame with its own.
                val closeEvent = pullEvent("websocket_closed")
                assertThat(closeEvent, array(equalTo("websocket_closed"), equalTo(pending.id()), equalTo(url), equalTo("done"), equalTo(1000)))
            }
        }
    }

    @Test
    fun `Closing without a code reports 1005`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                websocket.close(Optional.empty(), Optional.empty())
                val closeEvent = pullEvent("websocket_closed")
                assertThat(closeEvent, array(equalTo("websocket_closed"), equalTo(pending.id()), equalTo(url), nullValue(), equalTo(1005)))
            }
        }
    }

    @Test
    fun `Closes the websocket if the server does not answer the close frame`() {
        runServer(closeWebsocket = false) { server ->
            ScriptTaskRunner.runTest(timeout = 10.seconds) {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                websocket.close(Optional.of(1000), Optional.empty())
                val closeEvent = pullEvent("websocket_closed")
                assertThat(closeEvent, array(equalTo("websocket_closed"), equalTo(pending.id()), equalTo(url), nullValue(), equalTo(1006)))

                Reference.reachabilityFence(websocket)
            }
        }
    }

    @Test
    fun `Rejects invalid close codes and reasons`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val httpApi = addApi(HTTPAPI(environment))
                call(httpApi, "websocket", "ws://127.0.0.1:${server.port}/ws") as WebsocketRequestHandle
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                assertThrows<ScriptException> { websocket.close(Optional.of(1006), Optional.empty()) }
                assertThrows<ScriptException> { websocket.close(Optional.of(1000), Optional.of("x".repeat(124))) }
                websocket.close(Optional.of(4000), Optional.empty())
            }
        }
    }

    @Test
    fun `Errors if too many websocket messages are sent`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val websocket = connectEvent[3] as WebsocketHandle
                val error = assertThrows<ScriptException> {
                    for (i in 0 until 10_000) {
                        call(websocket, "send", "Hello", false)
                    }
                }

                websocket.close(Optional.empty(), Optional.empty())

                assertThat(error.message, equalTo("Too many ongoing websocket messages"))
            }
        }
    }

    @Test
    fun `Closes if a websocket message is too large`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val out = ByteArray(AddressRule.WEBSOCKET_MESSAGE + 1)
                Random(0xDEADBEEF).nextBytes(out)
                server.broadcast(BinaryWebSocketFrame(Unpooled.wrappedBuffer(out)))

                val closeEvent = pullEvent()
                assertThat(closeEvent, array(equalTo("websocket_closed"), equalTo(pending.id()), equalTo(url), equalTo("Received a too-large message"), nullValue()))
            }
        }
    }

    @Test
    fun `Queues an event when the socket is externally closed`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val websocket = connectEvent[3] as WebsocketHandle

                server.stop()

                val closeEvent = pullEvent("websocket_closed")
                assertThat(
                    "Websocket was closed",
                    closeEvent,
                    array(equalTo("websocket_closed"), equalTo(pending.id()), equalTo(url), equalTo("Connection closed"), equalTo(null)),
                )

                assertThrows<ScriptException>("Throws an exception when sending") {
                    call(websocket, "send", "hello", false)
                }
            }
        }
    }

    /** Wait until a server-side counter reaches [expected]. */
    private suspend fun awaitCount(counter: AtomicInteger, expected: Int) {
        while (counter.get() < expected) delay(10)
    }

    private fun bodyOf(event: Array<out Any?>): String {
        val reader = (event[3] as HttpResponseHandle).extra.iterator().next() as ReadHandle
        return reader.readAll() as String
    }

    @Test
    fun `Requests to one URL resolve independently`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/seq"
                val httpApi = addApi(HTTPAPI(environment))
                val first = call(httpApi, "request", url) as HttpRequestHandle
                val second = call(httpApi, "request", url) as HttpRequestHandle
                assertThat("Ids differ", first.id(), not(equalTo(second.id())))

                val events = (0 until 2).map { pullEvent("http_success") }
                val byId = events.associateBy { it[1] as Int }
                assertThat("Each request got its own event", byId.keys, equalTo(setOf(first.id(), second.id())))
                for (event in events) assertThat(event[2], equalTo(url))
                assertThat("Each request got its own response", events.map { bodyOf(it) }.toSet(), equalTo(setOf("1", "2")))
            }
        }
    }

    @Test
    fun `Bad arguments are argument errors`() {
        ScriptTaskRunner.runTest {
            val httpApi = addApi(HTTPAPI(environment))
            fun error(vararg args: Any?): ScriptError = assertThrows<ScriptException> { call(httpApi, "request", *args) }.error

            val body = error(mapOf("url" to "http://127.0.0.1/", "body" to 5))
            assertThat(body.kind, equalTo(ScriptError.Kind.ARGUMENT_TYPE))
            assertThat(body.fields["name"], equalTo(Text.of("options.body")))

            val timeout = error(mapOf("url" to "http://127.0.0.1/", "timeout" to 61))
            assertThat(timeout.kind, equalTo(ScriptError.Kind.ARGUMENT_RANGE))
            assertThat(timeout.fields["name"], equalTo(Text.of("options.timeout")))

            val nan = error(mapOf("url" to "http://127.0.0.1/", "timeout" to Double.NaN))
            assertThat(nan.kind, equalTo(ScriptError.Kind.ARGUMENT_RANGE))

            val positional = error("http://127.0.0.1/", true)
            assertThat(positional.kind, equalTo(ScriptError.Kind.ARGUMENT_TYPE))
            assertThat(positional.fields["name"], equalTo(Text.of("body")))

            val url = error(5)
            assertThat(url.kind, equalTo(ScriptError.Kind.ARGUMENT_TYPE))
        }
    }

    private fun postedBody(body: Any?, options: Boolean): ByteArray? {
        var posted: ByteArray? = null
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/echo"
                val httpApi = addApi(HTTPAPI(environment))
                if (options) {
                    call(httpApi, "request", mapOf("url" to url, "body" to body)) as HttpRequestHandle
                } else {
                    call(httpApi, "request", url, body) as HttpRequestHandle
                }
                pullEvent("http_success")
                posted = server.stats.lastBody.get()
            }
        }
        return posted
    }

    @Test
    fun `String bodies are sent as UTF-8`() {
        for (options in listOf(false, true)) {
            assertThat("options=$options", postedBody("€", options), equalTo(byteArrayOf(0xE2.toByte(), 0x82.toByte(), 0xAC.toByte())))
        }
    }

    @Test
    fun `Binary bodies are sent byte-exact`() {
        val bytes = byteArrayOf(0, 1, 0x7F, 0x80.toByte(), 0xC3.toByte(), 0xFF.toByte())
        for (options in listOf(false, true)) {
            val body = ByteBuffer.wrap(bytes).asReadOnlyBuffer()
            assertThat("options=$options", postedBody(body, options), equalTo(bytes))
        }
    }

    @Test
    fun `Failures carry the id of the request`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/missing"
                val httpApi = addApi(HTTPAPI(environment))
                val request = call(httpApi, "request", url) as HttpRequestHandle

                val failure = pullEvent("http_failure")
                assertThat(failure, array(equalTo("http_failure"), equalTo(request.id()), equalTo(url), equalTo("Not Found"), isA(HttpResponseHandle::class.java)))
            }
        }
    }

    @Test
    fun `Rejected requests throw instead of returning a handle`() {
        ScriptTaskRunner.runTest {
            val httpApi = addApi(HTTPAPI(environment))
            val error = assertThrows<ScriptException> { call(httpApi, "request", "ftp://example.com") as HttpRequestHandle }
            assertThat(error.message, equalTo("Invalid protocol 'ftp'"))
            assertThrows<ScriptException> { call(httpApi, "websocket", "http://example.com") as WebsocketRequestHandle }
        }
    }

    @Test
    fun `Aborting a request before the response closes the connection and queues no event`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/hang"
                val httpApi = addApi(HTTPAPI(environment))
                val request = call(httpApi, "request", url) as HttpRequestHandle
                awaitCount(server.stats.hangStarted, 1)

                assertThat("Abort succeeds", request.abort(), equalTo(true))
                awaitCount(server.stats.hangClosed, 1)
                assertThat("Aborting twice is a no-op", request.abort(), equalTo(false))

                assertThat("No event was queued", pullEventOrTimeout(300.milliseconds), nullValue())
            }
        }
    }

    @Test
    fun `Aborting one request leaves another one to the same URL running`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/hang"
                val httpApi = addApi(HTTPAPI(environment))
                val first = call(httpApi, "request", url) as HttpRequestHandle
                val second = call(httpApi, "request", url) as HttpRequestHandle
                awaitCount(server.stats.hangStarted, 2)

                assertThat(second.abort(), equalTo(true))
                awaitCount(server.stats.hangClosed, 1)
                delay(100)
                assertThat("The other request is still open", server.stats.hangClosed.get(), equalTo(1))

                assertThat(first.abort(), equalTo(true))
                awaitCount(server.stats.hangClosed, 2)
            }
        }
    }

    @Test
    fun `Aborting a finished request does nothing`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}"
                val httpApi = addApi(HTTPAPI(environment))
                val request = call(httpApi, "request", url) as HttpRequestHandle
                pullEvent("http_success")
                assertThat(request.abort(), equalTo(false))
            }
        }
    }

    @Test
    fun `Aborting frees the slot of a request in the limiter`() {
        val maxRequests = CoreConfig.httpMaxRequests
        CoreConfig.httpMaxRequests = 1
        try {
            runServer { server ->
                ScriptTaskRunner.runTest {
                    val httpApi = addApi(HTTPAPI(environment))
                    val hang = call(httpApi, "request", "http://127.0.0.1:${server.port}/hang") as HttpRequestHandle
                    awaitCount(server.stats.hangStarted, 1)

                    // These wait for the only slot. Aborting one of them while queued must not leak a slot later.
                    val queuedAborted = call(httpApi, "request", "http://127.0.0.1:${server.port}/seq") as HttpRequestHandle
                    val queued = call(httpApi, "request", "http://127.0.0.1:${server.port}/") as HttpRequestHandle
                    assertThat(queuedAborted.abort(), equalTo(true))
                    assertThat("Nothing ran yet", pullEventOrTimeout(200.milliseconds), nullValue())
                    assertThat("The aborted request never ran", server.stats.sequence.get(), equalTo(0))

                    assertThat(hang.abort(), equalTo(true))
                    val result = pullEvent("http_success")
                    assertThat("The queued request took the slot", result[1], equalTo(queued.id()))

                    // The slot is free again, so one more request still runs.
                    val last = call(httpApi, "request", "http://127.0.0.1:${server.port}/") as HttpRequestHandle
                    assertThat(pullEvent("http_success")[1], equalTo(last.id()))
                }
            }
        } finally {
            CoreConfig.httpMaxRequests = maxRequests
        }
    }

    @Test
    fun `Websocket events are told apart by id`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val first = call(httpApi, "websocket", url) as WebsocketRequestHandle
                val second = call(httpApi, "websocket", url) as WebsocketRequestHandle
                assertThat("Ids differ", first.id(), not(equalTo(second.id())))

                val connected = (0 until 2).map { pullEvent("websocket_success") }.associateBy { it[1] as Int }
                assertThat(connected.keys, equalTo(setOf(first.id(), second.id())))
                val firstSocket = connected[first.id()]!![3] as WebsocketHandle
                val secondSocket = connected[second.id()]!![3] as WebsocketHandle
                assertThat("Handles carry the id", firstSocket.id(), equalTo(first.id()))

                // receive() only takes the messages of its own socket, though both come from one URL.
                call(firstSocket, "send", "one", false)
                val got1 = firstSocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                call(secondSocket, "send", "two", false)
                val got2 = secondSocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                assertThat(got1.message, equalTo("ONE"))
                assertThat(got2.message, equalTo("TWO"))

                firstSocket.close(Optional.empty(), Optional.empty())
                secondSocket.close(Optional.empty(), Optional.empty())
            }
        }
    }

    @Test
    fun `Websocket messages carry the id`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", url) as WebsocketRequestHandle
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                call(websocket, "send", "Hi", false)
                val message = pullEvent("websocket_message")
                assertThat(message, array(equalTo("websocket_message"), equalTo(pending.id()), equalTo(url), equalTo("HI"), equalTo(false)))
                websocket.close(Optional.empty(), Optional.empty())
            }
        }
    }

    @Test
    fun `Closing a websocket before it connects cancels the attempt`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", "ws://127.0.0.1:${server.port}/hang") as WebsocketRequestHandle
                awaitCount(server.stats.hangStarted, 1)

                pending.close()
                awaitCount(server.stats.hangClosed, 1)
                assertThat("No event was queued", pullEventOrTimeout(300.milliseconds), nullValue())
            }
        }
    }

    @Test
    fun `Closing the websocket request handle closes an open connection`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val httpApi = addApi(HTTPAPI(environment))
                val pending = call(httpApi, "websocket", "ws://127.0.0.1:${server.port}/ws") as WebsocketRequestHandle
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                pending.close()
                assertThrows<ScriptException>("The websocket is closed") {
                    call(websocket, "send", "hello", false)
                }
                assertThat("No event was queued", pullEventOrTimeout(300.milliseconds), nullValue())
            }
        }
    }
}
