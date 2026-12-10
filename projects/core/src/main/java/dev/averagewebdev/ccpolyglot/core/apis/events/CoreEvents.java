// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.events;

import dev.averagewebdev.ccpolyglot.api.scripting.Event;
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpResponseHandle;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketHandle;
import dev.averagewebdev.ccpolyglot.core.apis.transfer.TransferredFiles;
import org.jspecify.annotations.Nullable;


/**
 * Declarations of the events queued by the core runtime and APIs, which type {@code system.on} in the generated
 * TypeScript {@code EventMap}. The components are the event's arguments, in order; they must match what the queueing
 * code passes to {@code queueEvent}.
 *
 * @see dev.averagewebdev.ccpolyglot.api.scripting.Event
 */
public final class CoreEvents {
    private CoreEvents() {
    }

    /** A timer started with {@code system.startTimer} fired. */
    @Event("timer")
    public record Timer(int id) {
    }

    /** An alarm set with {@code system.setAlarm} fired. */
    @Event("alarm")
    public record Alarm(int id) {
    }

    /**
     * Ctrl+C was typed on a TTY in cooked mode (or the terminate button was pressed): the foreground program should
     * stop.
     *
     * @param tty The TTY whose program should stop (the visible console), or 0 for every program.
     */
    @Event("terminate")
    public record Terminate(int tty) {
        /** Stop every program (no console in particular). */
        public Terminate() {
            this(0);
        }
    }

    /**
     * Ctrl+Z was typed on a TTY in cooked mode: the foreground process group of the TTY should stop ({@code SIGTSTP}).
     *
     * @param tty The TTY.
     */
    @Event("tty_suspend")
    public record TtySuspend(int tty) {
    }

    /**
     * A device was attached: on a side, or reached through a wired network.
     *
     * @param id The device's id ({@code monitor_3}).
     */
    @Event("peripheral")
    public record PeripheralAttach(String id) {
    }

    /**
     * A device was detached.
     *
     * @param id The device's id.
     */
    @Event("peripheral_detach")
    public record PeripheralDetach(String id) {
    }

    /**
     * A main-thread task finished: {@code result} is the task's value on success, or the error message on failure.
     *
     * @cc-r.param result unknown
     */
    @Event("task_complete")
    public record TaskComplete(long id, boolean success, @Nullable Object result) {
    }

    /**
     * An HTTP request succeeded.
     *
     * @param id       The request's id ({@code HttpRequestHandle#id}).
     * @param url      The URL that was requested.
     * @param response The response, with a status in the 2xx or 3xx range.
     */
    @Event("http_success")
    public record HttpSuccess(int id, String url, HttpResponseHandle response) {
    }

    /**
     * An HTTP request failed; {@code response} is set when the server answered with an error status. A request
     * aborted with {@code abort()} queues no event.
     *
     * @param id       The request's id ({@code HttpRequestHandle#id}).
     * @param url      The URL that was requested.
     * @param reason   Why the request failed.
     * @param response The server's response, when it answered with an error status.
     */
    @Event("http_failure")
    public record HttpFailure(int id, String url, String reason, @Nullable HttpResponseHandle response) {
    }

    /** The result of {@code http.checkURL}. */
    @Event("http_check")
    public record HttpCheck(String url, boolean success, @Nullable String reason) {
    }

    /**
     * A websocket connected.
     *
     * @param id        The connection's id ({@code WebsocketRequestHandle#id}).
     * @param url       The URL that was connected to.
     * @param websocket The open connection, with the same id.
     */
    @Event("websocket_success")
    public record WebsocketSuccess(int id, String url, WebsocketHandle websocket) {
    }

    /**
     * A websocket could not connect. A connection cancelled with {@code close()} queues no event.
     *
     * @param id     The connection's id.
     * @param url    The URL that was connected to.
     * @param reason Why the connection failed.
     */
    @Event("websocket_failure")
    public record WebsocketFailure(int id, String url, String reason) {
    }

    /**
     * A websocket was closed: the server closed it, answered the close frame sent by {@code close()}, or did not
     * answer it in time (code 1006); or the connection was lost (no code). Dropping the connection through the
     * request handle's {@code close()} queues no event.
     *
     * @param id     The connection's id.
     * @param url    The URL that was connected to.
     * @param reason The close reason, if there is one.
     * @param code   The close status code (1005 for a close frame without one), or none if the connection was lost.
     */
    @Event("websocket_closed")
    public record WebsocketClosed(int id, String url, @Nullable String reason, @Nullable Integer code) {
    }

    /**
     * A websocket received a message: a text frame as a string ({@code String}), a binary frame as a
     * {@code Uint8Array} ({@code byte[]}).
     *
     * @param id      The connection's id.
     * @param url     The URL that was connected to.
     * @param message The message.
     * @param binary  Whether it was sent as a binary frame.
     * @cc-r.param message string | Uint8Array
     */
    @Event("websocket_message")
    public record WebsocketMessage(int id, String url, Object message, boolean binary) {
        public static WebsocketMessage text(int id, String url, String message) {
            return new WebsocketMessage(id, url, message, false);
        }

        public static WebsocketMessage binary(int id, String url, byte[] message) {
            return new WebsocketMessage(id, url, message, true);
        }
    }

    /**
     * A promise was rejected without a handler, and no running thread owns it (a program's own unhandled rejections
     * fail that program instead). Emitted by the engine to {@code system.on} listeners only; it is not queued.
     * {@code error} is {@code Error("Unhandled promise rejection: …")} with the reason as its {@code cause}.
     *
     * @cc-r.param error Error
     */
    @Event("unhandled_rejection")
    public record UnhandledRejection(Object error) {
    }

    /** Files were dropped onto the computer's terminal. */
    @Event("file_transfer")
    public record FileTransfer(TransferredFiles files) {
    }

    /**
     * A TTY pipe that a program is waiting on became readable (data, end of input or closed). It wakes blocked
     * {@code read()} calls; programs read pipes rather than listening for it.
     */
    @Event("pipe_readable")
    public record PipeReadable(int pipe) {
    }

    /**
     * A virtual console of the screen became visible (Alt+1 … Alt+9 or {@code screen.show}).
     *
     * @param console The console, starting at 0.
     */
    @Event("console_show")
    public record ConsoleShow(int console) {
    }

    /**
     * A TTY changed its size (a monitor that grew or changed its text scale, a virtual TTY given a new size). The
     * streams of the ROM's {@code tty} module turn it into their {@code 'resize'} event.
     *
     * @param tty The TTY.
     */
    @Event("tty_resize")
    public record TtyResize(int tty) {
    }

    /**
     * Data read from a flowing TTY pipe (see {@code setFlowing}): the streams of the ROM's {@code tty} module turn it
     * into their {@code 'data'} and {@code 'end'} events.
     *
     * @param pipe The pipe.
     * @param data The text, or {@code null} at end of input.
     * @param tty  The TTY whose input it is (a TTY's {@code stdin}), or {@code null}: on GraalJS only the processes that
     *             may read the TTY's input when it is pushed (its foreground group, {@code Kernel.acceptsInput}) get it.
     * @cc-r.param data string | null
     * @cc-r.param tty number | null
     */
    @Event("pipe_data")
    public record PipeData(int pipe, @Nullable String data, @Nullable Integer tty) {
    }

    /** A full pipe drained below its capacity (or ended): its writers may go on. */
    @Event("pipe_drain")
    public record PipeDrain(int pipe) {
    }
}
