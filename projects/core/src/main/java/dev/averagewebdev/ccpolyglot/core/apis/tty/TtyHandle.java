// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.tty;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.tty.Tty;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A TTY as seen by scripts: its three pipes, its mode and its size.
 * <p>
 * The engine-internal side of the ROM's {@code tty} module; programs use the Node-style streams built on top of it.
 *
 * @cc.module internal/pty.Tty
 */
public final class TtyHandle {
    private final Consumer<Record> queue;
    private final Tty tty;
    private final PipeHandle stdin;
    private final PipeHandle stdout;
    private final PipeHandle stderr;
    private final boolean resizable;
    private final @Nullable IAPIEnvironment environment;

    /**
     * @param queue     Queues an event on the computer using this TTY (to wake blocked reads).
     * @param tty       The TTY.
     * @param resizable Whether scripts may change the size (a virtual TTY), or the device decides it.
     */
    public TtyHandle(Consumer<Record> queue, Tty tty, boolean resizable) {
        this(queue, tty, resizable, null);
    }

    /**
     * @param queue       Queues an event on the computer using this TTY (to wake blocked reads).
     * @param tty         The TTY.
     * @param resizable   Whether scripts may change the size (a virtual TTY), or the device decides it.
     * @param environment The computer using this TTY, whose processes may open its framebuffer ({@code null}: any
     *                    caller, as the root).
     */
    public TtyHandle(Consumer<Record> queue, Tty tty, boolean resizable, @Nullable IAPIEnvironment environment) {
        this.environment = environment;
        this.queue = queue;
        this.tty = tty;
        this.resizable = resizable;
        stdin = new PipeHandle(queue, tty.stdin(), data -> {
            tty.input(data);
            return true;
        }, tty.id());
        stdout = new PipeHandle(queue, tty.stdout(), tty.stdout()::write, null);
        stderr = new PipeHandle(queue, tty.stderr(), tty.stderr()::write, null);
    }

    public Tty tty() {
        return tty;
    }

    /**
     * The id of this TTY.
     *
     * @return The id.
     */
    @ScriptFunction
    public int getId() {
        return tty.id();
    }

    /**
     * What programs read; writing to it is like typing.
     *
     * @return The pipe.
     */
    @ScriptFunction
    public PipeHandle getStdin() {
        return stdin;
    }

    /**
     * What programs write.
     *
     * @return The pipe.
     */
    @ScriptFunction
    public PipeHandle getStdout() {
        return stdout;
    }

    /**
     * What programs write as errors.
     *
     * @return The pipe.
     */
    @ScriptFunction
    public PipeHandle getStderr() {
        return stderr;
    }

    /**
     * Whether the TTY is in raw mode (input is passed through as typed) rather than cooked mode (line editing and
     * echo).
     *
     * @return Whether raw mode is on.
     */
    @ScriptFunction
    public boolean isRaw() {
        return tty.isRaw();
    }

    /**
     * Switch raw mode on or off. Nothing typed ahead is lost: in raw mode a half-typed line can be read as it is, and
     * input typed in raw mode that was not read yet is handled again as if typed in cooked mode (echoed, as lines).
     *
     * @param raw Whether to use raw mode.
     */
    @ScriptFunction
    public void setRaw(boolean raw) {
        tty.setRaw(raw);
    }

    /**
     * The size of the TTY.
     *
     * @return The width and height in characters.
     */
    @ScriptFunction
    public TtySize getSize() {
        return new TtySize(tty.columns(), tty.rows());
    }

    /**
     * Whether the device showing this TTY shows colours (virtual TTYs do).
     *
     * @return Whether colours are shown.
     */
    @ScriptFunction
    public boolean isColor() {
        return tty.isColour();
    }

    /**
     * The cursor column of the device showing this TTY.
     *
     * @return The column, starting at 0, or {@code undefined} for a virtual TTY.
     */
    @ScriptFunction
    public Optional<@Index Integer> getCursorColumn() {
        var column = tty.column();
        return column < 0 ? Optional.empty() : Optional.of(column);
    }

    /**
     * The escape sequences that switch on the modes programs asked the device showing this TTY for and that are on now
     * (alternate screen, mouse reports, bracketed paste): job control saves them when a program is stopped and writes
     * them again when it continues.
     *
     * @return The sequences (empty if none is on), or {@code undefined} for a virtual TTY.
     */
    @ScriptFunction
    public Optional<String> getModes() {
        return Optional.ofNullable(tty.modes());
    }

    /**
     * Whether the device showing this TTY reports the mouse in pixels (SGR-Pixels, {@code ESC [ ? 1016 h}): the
     * coordinates of its mouse reports are then pixels of its framebuffer grid (6 × 9 per cell), not cells.
     *
     * @return Whether mouse reports are in pixels; false for a virtual TTY.
     */
    @ScriptFunction
    public boolean isMousePixels() {
        return tty.mousePixels();
    }

    /**
     * The colour the device showing this TTY uses for a colour index (what {@code ESC ] 4} set, else the default).
     *
     * @param index The colour index, 0–15 (as in {@code ESC [ 38;5;n m}).
     * @return The colour as {@code 0xRRGGBB}, or {@code undefined} for a virtual TTY.
     * @throws ScriptException If the index is out of range.
     */
    @ScriptFunction
    public Optional<Integer> getPaletteColor(int index) throws ScriptException {
        if (index < 0 || index > 15) throw new ScriptException("Color index must be 0-15, got " + index);
        var rgb = tty.paletteColour(index);
        return rgb < 0 ? Optional.empty() : Optional.of(rgb);
    }

    /**
     * Change the size of a virtual TTY. If it changes, a {@code tty_resize} event is queued.
     *
     * @param columns The width in characters.
     * @param rows    The height in characters.
     * @throws ScriptException If the TTY belongs to a device, or the size is not positive.
     */
    @ScriptFunction
    public void setSize(int columns, int rows) throws ScriptException {
        if (!resizable) throw new ScriptException("The size of this TTY is set by its device");
        if (columns < 1 || rows < 1) throw new ScriptException("Size must be positive");
        var changed = tty.columns() != columns || tty.rows() != rows;
        tty.resize(columns, rows);
        if (changed) queue.accept(new CoreEvents.TtyResize(tty.id()));
    }

    /**
     * Whether the size can be changed with {@link #setSize}.
     *
     * @return Whether this is a virtual TTY.
     */
    @ScriptFunction
    public boolean isResizable() {
        return resizable;
    }

    /**
     * Whether the device showing this TTY has a display a program can draw on directly ({@link #openFramebuffer()}):
     * screen consoles and monitors do, virtual TTYs do not.
     *
     * @return Whether there is a framebuffer.
     */
    @ScriptFunction
    public boolean hasFramebuffer() {
        return tty.hasFramebuffer();
    }

    /**
     * Take the display of the device showing this TTY for direct drawing (#91), until the framebuffer is closed or the
     * calling process ends. While a session controls the TTY, only a process of its foreground group may take it.
     *
     * @return The framebuffer.
     * @throws ScriptException {@code ENODEV} for a TTY without a display, {@code EPERM} for a process outside the
     *                         foreground group, {@code EBUSY} if a program holds the display already.
     */
    @ScriptFunction
    public FramebufferHandle openFramebuffer() throws ScriptException {
        if (!tty.hasFramebuffer()) throw error("ENODEV", "no such device, this TTY has no display");
        var kernel = environment == null ? null : environment.kernel();
        var caller = environment == null ? Kernel.ROOT : environment.callingProcess();
        if (kernel != null && caller != Kernel.ROOT) {
            var foreground = kernel.foreground(tty.id());
            var process = kernel.process(caller);
            if (foreground != null && (process == null || process.pgid() != foreground)) {
                throw error("EPERM", "operation not permitted, only the foreground job may take the display");
            }
        }
        var framebuffer = tty.openFramebuffer();
        if (framebuffer == null) throw error("EBUSY", "resource busy or locked, the display is in use");
        return new FramebufferHandle(framebuffer, kernel, caller);
    }

    private static ScriptException error(String code, String message) {
        return new ScriptException(code + ": " + message, Map.of("code", code));
    }

    /**
     * The size of a TTY.
     *
     * @param columns The width in characters.
     * @param rows    The height in characters.
     */
    public record TtySize(int columns, int rows) {
    }
}
