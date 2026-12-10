// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.IntUnaryOperator;

/**
 * A teletype: the channel a program talks through, as a pair of directions plus a line discipline.
 * <p>
 * The <em>program side</em> reads {@link #stdin()} and writes {@link #stdout()} / {@link #stderr()}. The <em>device
 * side</em> (a terminal emulator on a screen or monitor, or whoever holds a virtual TTY) feeds typed input through
 * {@link #input(String)}, which passes the {@link LineDiscipline}, and consumes the output, either through a
 * {@linkplain #attach(Consumer, Consumer) sink} or, for a virtual TTY, by reading {@code stdout}/{@code stderr}.
 * <p>
 * Thread-safe: input arrives on the server thread, programs run on the computer thread.
 */
public final class Tty {
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private final int id = NEXT_ID.getAndIncrement();
    private final Pipe stdin = new Pipe();
    private final Pipe stdout = new Pipe();
    private final Pipe stderr = new Pipe();
    private final LineDiscipline discipline;

    private final boolean colour;
    private int columns;
    private int rows;
    private @Nullable Runnable onInterrupt;
    private @Nullable Runnable onSuspend;
    private @Nullable Runnable onResize;
    private @Nullable IntSupplier column;
    private @Nullable Supplier<@Nullable TerminalEmulator> modes;
    private @Nullable IntUnaryOperator palette;
    private @Nullable Supplier<@Nullable Framebuffer> framebuffer;

    /**
     * A TTY for a colour device (or a virtual one).
     *
     * @param columns The width of the TTY in characters.
     * @param rows    The height of the TTY in lines.
     */
    public Tty(int columns, int rows) {
        this(columns, rows, true);
    }

    /**
     * @param columns The width of the TTY in characters.
     * @param rows    The height of the TTY in lines.
     * @param colour  Whether the device shows colours.
     */
    public Tty(int columns, int rows, boolean colour) {
        if (columns < 1 || rows < 1) throw new IllegalArgumentException("size must be positive");
        this.colour = colour;
        this.columns = columns;
        this.rows = rows;
        discipline = new LineDiscipline(stdin, stdout::write, this::interrupt, this::suspend);
    }

    /** The id of this TTY, unique within the server. */
    public int id() {
        return id;
    }

    /** What programs read: typed input, after the line discipline. */
    public Pipe stdin() {
        return stdin;
    }

    /** What programs write. */
    public Pipe stdout() {
        return stdout;
    }

    /** What programs write as errors. */
    public Pipe stderr() {
        return stderr;
    }

    /** Feed typed input (or what a holder of a virtual TTY writes to its stdin) through the line discipline. */
    public synchronized void input(String data) {
        discipline.input(data);
    }

    /**
     * Whether input passes the line discipline unchanged. Lock-free, so input devices may ask while holding their own
     * lock.
     */
    public boolean isRaw() {
        return discipline.isRaw();
    }

    public synchronized void setRaw(boolean raw) {
        discipline.setRaw(raw);
    }

    /**
     * Send the output of this TTY to a device instead of buffering it for readers.
     *
     * @param out Receives everything written to {@code stdout} (including the echo of typed input).
     * @param err Receives everything written to {@code stderr}.
     */
    public void attach(Consumer<String> out, Consumer<String> err) {
        stdout.setSink(out);
        stderr.setSink(err);
    }

    /** Buffer the output for readers again. */
    public void detach() {
        stdout.setSink(null);
        stderr.setSink(null);
    }

    /** Whether the device shows colours (virtual TTYs do). */
    public boolean isColour() {
        return colour;
    }

    public synchronized int columns() {
        return columns;
    }

    public synchronized int rows() {
        return rows;
    }

    public void resize(int columns, int rows) {
        if (columns < 1 || rows < 1) throw new IllegalArgumentException("size must be positive");
        Runnable callback;
        synchronized (this) {
            if (this.columns == columns && this.rows == rows) return;
            this.columns = columns;
            this.rows = rows;
            callback = onResize;
        }
        if (callback != null) callback.run();
    }

    /** Called for Ctrl+C in cooked mode, while the input is processed (so it must not call back into this TTY). */
    public synchronized void setOnInterrupt(@Nullable Runnable onInterrupt) {
        this.onInterrupt = onInterrupt;
    }

    /** Called for Ctrl+Z in cooked mode, while the input is processed (so it must not call back into this TTY). */
    public synchronized void setOnSuspend(@Nullable Runnable onSuspend) {
        this.onSuspend = onSuspend;
    }

    /** Where the attached device reports its cursor column ({@code null}: none). */
    public synchronized void setColumnSource(@Nullable IntSupplier column) {
        this.column = column;
    }

    /** The cursor column of the attached device (starting at 0), or -1 if unknown (a virtual TTY). */
    public int column() {
        IntSupplier column;
        synchronized (this) {
            column = this.column;
        }
        return column == null ? -1 : column.getAsInt();
    }

    /**
     * Where the attached device keeps the modes programs switched on: its emulator ({@code null} while it has none).
     */
    public synchronized void setModeSource(@Nullable Supplier<@Nullable TerminalEmulator> modes) {
        this.modes = modes;
    }

    private @Nullable TerminalEmulator modeEmulator() {
        Supplier<@Nullable TerminalEmulator> modes;
        synchronized (this) {
            modes = this.modes;
        }
        return modes == null ? null : modes.get();
    }

    /**
     * The sequences that switch on the modes the attached device has on now ({@link TerminalEmulator#modes()}), or
     * {@code null} for a virtual TTY.
     */
    public @Nullable String modes() {
        Supplier<@Nullable TerminalEmulator> modes;
        synchronized (this) {
            modes = this.modes;
        }
        if (modes == null) return null;
        var emulator = modes.get();
        return emulator == null ? "" : emulator.modes();
    }

    /** Whether the attached device reports the mouse in pixels (SGR-Pixels, {@code ESC [ ? 1016 h}). */
    public boolean mousePixels() {
        var emulator = modeEmulator();
        return emulator != null && emulator.mouseEncoding() == TerminalEmulator.MouseEncoding.SGR_PIXELS;
    }

    /** Where the attached device reports the colour each ANSI colour index shows ({@code null}: none). */
    public synchronized void setPaletteSource(@Nullable IntUnaryOperator palette) {
        this.palette = palette;
    }

    /** The colour ANSI colour {@code index} (0–15) shows on the attached device, as {@code 0xRRGGBB}; -1 if unknown. */
    public int paletteColour(int index) {
        IntUnaryOperator palette;
        synchronized (this) {
            palette = this.palette;
        }
        return palette == null ? -1 : palette.applyAsInt(index);
    }

    /** Where the attached device hands out its {@link Framebuffer} ({@code null}: it has none). */
    public synchronized void setFramebufferSource(@Nullable Supplier<@Nullable Framebuffer> framebuffer) {
        this.framebuffer = framebuffer;
    }

    /** Whether the attached device has a display a program can draw on directly ({@link #openFramebuffer()}). */
    public synchronized boolean hasFramebuffer() {
        return framebuffer != null;
    }

    /**
     * Take the display of the attached device for a framebuffer (#91).
     *
     * @return The framebuffer, or {@code null} if a program holds it already or there is no display (a virtual TTY).
     */
    public @Nullable Framebuffer openFramebuffer() {
        Supplier<@Nullable Framebuffer> framebuffer;
        synchronized (this) {
            framebuffer = this.framebuffer;
        }
        return framebuffer == null ? null : framebuffer.get();
    }

    /** Called when the size changes. */
    public synchronized void setOnResize(@Nullable Runnable onResize) {
        this.onResize = onResize;
    }

    private void interrupt() {
        var callback = onInterrupt;
        if (callback != null) callback.run();
    }

    private void suspend() {
        var callback = onSuspend;
        if (callback != null) callback.run();
    }
}
