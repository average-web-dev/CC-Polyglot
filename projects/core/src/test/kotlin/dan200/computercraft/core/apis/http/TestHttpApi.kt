// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.apis.http

import dan200.computercraft.api.scripting.Coerced
import dan200.computercraft.api.scripting.ScriptException
import dan200.computercraft.api.scripting.ScriptValues
import dan200.computercraft.api.scripting.ObjectArguments
import dan200.computercraft.core.CoreConfig
import dan200.computercraft.core.apis.HTTPAPI
import dan200.computercraft.core.apis.handles.ReadHandle
import dan200.computercraft.core.apis.http.HttpServer.Companion.runServer
import dan200.computercraft.core.apis.http.options.Action
import dan200.computercraft.core.apis.http.options.AddressRule
import dan200.computercraft.core.apis.http.request.HttpResponseHandle
import dan200.computercraft.core.apis.http.websocket.WebsocketHandle
import dan200.computercraft.core.apis.http.websocket.WebsocketReceiveResult
import dan200.computercraft.test.core.computer.ScriptTaskRunner
import io.netty.buffer.Unpooled
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.*
import org.junit.jupiter.api.AfterAll
import java.nio.ByteBuffer
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.*
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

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
                val request = httpApi.request(ObjectArguments(url))

                val result = pullEvent("http_success")
                assertThat(result, array(equalTo("http_success"), equalTo(request.id()), equalTo(url), isA(HttpResponseHandle::class.java)))

                val handle = result[3] as HttpResponseHandle
                val reader = handle.extra.iterator().next() as ReadHandle
                assertThat(reader.readAll(), equalTo("Hello, world!"))
            }
        }
    }

    @Test
    fun `Connects to websocket`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = httpApi.websocket(ObjectArguments(url))

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val websocket = connectEvent[3] as WebsocketHandle
                websocket.send(Coerced(ScriptValues.encode("Hello")), Optional.of(false))

                // receive() returns a WebsocketReceiveResult record.
                val message = websocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                assertThat("Received a message", message.success, equalTo(true))
                // The websocket_message event carries a ByteBuffer (see CoreEvents.WebsocketMessage).
                assertThat("Received a return message", message.message as ByteBuffer, equalTo(ByteBuffer.wrap("HELLO".toByteArray())))
                assertThat("Message is text", message.binary, equalTo(false))

                websocket.close()

                val closeEvent = pullEventOrTimeout(500.milliseconds, "websocket_closed")
                assertThat("No event was queued", closeEvent, equalTo(null))
            }
        }
    }

    @Test
    fun `Errors if too many websocket messages are sent`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = httpApi.websocket(ObjectArguments(url))

                val connectEvent = pullEvent()
                assertThat(connectEvent, array(equalTo("websocket_success"), equalTo(pending.id()), equalTo(url), isA(WebsocketHandle::class.java)))

                val websocket = connectEvent[3] as WebsocketHandle
                val error = assertThrows<ScriptException> {
                    for (i in 0 until 10_000) {
                        websocket.send(Coerced(ScriptValues.encode("Hello")), Optional.of(false))
                    }
                }

                websocket.close()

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
                val pending = httpApi.websocket(ObjectArguments(url))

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
                val pending = httpApi.websocket(ObjectArguments(url))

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
                    websocket.send(Coerced(ScriptValues.encode("hello")), Optional.of(false))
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
        return reader.readAll()!!
    }

    @Test
    fun `Requests to one URL resolve independently`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/seq"
                val httpApi = addApi(HTTPAPI(environment))
                val first = httpApi.request(ObjectArguments(url))
                val second = httpApi.request(ObjectArguments(url))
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
    fun `Failures carry the id of the request`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/missing"
                val httpApi = addApi(HTTPAPI(environment))
                val request = httpApi.request(ObjectArguments(url))

                val failure = pullEvent("http_failure")
                assertThat(failure, array(equalTo("http_failure"), equalTo(request.id()), equalTo(url), equalTo("Not Found"), isA(HttpResponseHandle::class.java)))
            }
        }
    }

    @Test
    fun `Rejected requests throw instead of returning a handle`() {
        ScriptTaskRunner.runTest {
            val httpApi = addApi(HTTPAPI(environment))
            val error = assertThrows<ScriptException> { httpApi.request(ObjectArguments("ftp://example.com")) }
            assertThat(error.message, equalTo("Invalid protocol 'ftp'"))
            assertThrows<ScriptException> { httpApi.websocket(ObjectArguments("http://example.com")) }
        }
    }

    @Test
    fun `Aborting a request before the response closes the connection and queues no event`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "http://127.0.0.1:${server.port}/hang"
                val httpApi = addApi(HTTPAPI(environment))
                val request = httpApi.request(ObjectArguments(url))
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
                val first = httpApi.request(ObjectArguments(url))
                val second = httpApi.request(ObjectArguments(url))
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
                val request = httpApi.request(ObjectArguments(url))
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
                    val hang = httpApi.request(ObjectArguments("http://127.0.0.1:${server.port}/hang"))
                    awaitCount(server.stats.hangStarted, 1)

                    // These wait for the only slot. Aborting one of them while queued must not leak a slot later.
                    val queuedAborted = httpApi.request(ObjectArguments("http://127.0.0.1:${server.port}/seq"))
                    val queued = httpApi.request(ObjectArguments("http://127.0.0.1:${server.port}/"))
                    assertThat(queuedAborted.abort(), equalTo(true))
                    assertThat("Nothing ran yet", pullEventOrTimeout(200.milliseconds), nullValue())
                    assertThat("The aborted request never ran", server.stats.sequence.get(), equalTo(0))

                    assertThat(hang.abort(), equalTo(true))
                    val result = pullEvent("http_success")
                    assertThat("The queued request took the slot", result[1], equalTo(queued.id()))

                    // The slot is free again, so one more request still runs.
                    val last = httpApi.request(ObjectArguments("http://127.0.0.1:${server.port}/"))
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
                val first = httpApi.websocket(ObjectArguments(url))
                val second = httpApi.websocket(ObjectArguments(url))
                assertThat("Ids differ", first.id(), not(equalTo(second.id())))

                val connected = (0 until 2).map { pullEvent("websocket_success") }.associateBy { it[1] as Int }
                assertThat(connected.keys, equalTo(setOf(first.id(), second.id())))
                val firstSocket = connected[first.id()]!![3] as WebsocketHandle
                val secondSocket = connected[second.id()]!![3] as WebsocketHandle
                assertThat("Handles carry the id", firstSocket.id(), equalTo(first.id()))

                // receive() only takes the messages of its own socket, though both come from one URL.
                firstSocket.send(Coerced(ScriptValues.encode("one")), Optional.of(false))
                val got1 = firstSocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                secondSocket.send(Coerced(ScriptValues.encode("two")), Optional.of(false))
                val got2 = secondSocket.receive(Optional.empty()).await()!![0] as WebsocketReceiveResult
                assertThat(got1.message as ByteBuffer, equalTo(ByteBuffer.wrap("ONE".toByteArray())))
                assertThat(got2.message as ByteBuffer, equalTo(ByteBuffer.wrap("TWO".toByteArray())))

                firstSocket.close()
                secondSocket.close()
            }
        }
    }

    @Test
    fun `Websocket messages carry the id`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val url = "ws://127.0.0.1:${server.port}/ws"
                val httpApi = addApi(HTTPAPI(environment))
                val pending = httpApi.websocket(ObjectArguments(url))
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                websocket.send(Coerced(ScriptValues.encode("Hi")), Optional.of(false))
                val message = pullEvent("websocket_message")
                assertThat(message, array(equalTo("websocket_message"), equalTo(pending.id()), equalTo(url), equalTo(ByteBuffer.wrap("HI".toByteArray())), equalTo(false)))
                websocket.close()
            }
        }
    }

    @Test
    fun `Closing a websocket before it connects cancels the attempt`() {
        runServer { server ->
            ScriptTaskRunner.runTest {
                val httpApi = addApi(HTTPAPI(environment))
                val pending = httpApi.websocket(ObjectArguments("ws://127.0.0.1:${server.port}/hang"))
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
                val pending = httpApi.websocket(ObjectArguments("ws://127.0.0.1:${server.port}/ws"))
                val websocket = pullEvent("websocket_success")[3] as WebsocketHandle

                pending.close()
                assertThrows<ScriptException>("The websocket is closed") {
                    websocket.send(Coerced(ScriptValues.encode("hello")), Optional.of(false))
                }
                assertThat("No event was queued", pullEventOrTimeout(300.milliseconds), nullValue())
            }
        }
    }
}
