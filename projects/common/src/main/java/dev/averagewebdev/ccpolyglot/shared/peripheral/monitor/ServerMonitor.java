// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.peripheral.monitor;

import com.google.common.annotations.VisibleForTesting;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.DisplayCopy;
import dev.averagewebdev.ccpolyglot.core.tty.Framebuffer;
import dev.averagewebdev.ccpolyglot.core.tty.InputEncoder;
import dev.averagewebdev.ccpolyglot.core.tty.TerminalEmulator;
import dev.averagewebdev.ccpolyglot.core.tty.Tty;
import dev.averagewebdev.ccpolyglot.shared.computer.terminal.NetworkedTerminal;
import dev.averagewebdev.ccpolyglot.shared.util.TickScheduler;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The server side of a monitor: its TTY, rendered by an emulator into an off-screen buffer, which is copied onto the
 * terminal players see once per tick ({@link #tick()}). While a program holds the monitor's {@link Framebuffer}, the
 * framebuffer is copied instead and the TTY renders on off screen.
 */
public class ServerMonitor implements Framebuffer.Host {
    /** The monitor's top left block; it moves when the monitor grows to the left or upwards (see {@link #moveTo}). */
    private volatile MonitorBlockEntity origin;

    private final boolean colour;
    private int textScale = 2;
    private @Nullable NetworkedTerminal terminal;
    /** The TTY of this monitor: what programs write to it is rendered on the terminal; touches arrive as mouse input. */
    private final Tty tty;
    private final InputEncoder encoder = new InputEncoder();
    private @Nullable TerminalEmulator emulator;
    /** What the emulator renders into; copied onto {@link #terminal} once per tick. */
    private @Nullable Terminal buffer;
    private @Nullable Framebuffer framebuffer;
    private boolean framebufferShown;
    /** Whether the buffer or the framebuffer changed since the last copy. */
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private final AtomicBoolean resized = new AtomicBoolean(false);
    private final AtomicBoolean changed = new AtomicBoolean(false);

    ServerMonitor(boolean colour, MonitorBlockEntity origin) {
        this.colour = colour;
        this.origin = origin;
        tty = new Tty(1, 1, colour);
        tty.setColumnSource(() -> {
            var buffer = this.buffer;
            return buffer == null ? -1 : buffer.getCursorX();
        });
        tty.setPaletteSource(index -> {
            var emulator = this.emulator;
            return emulator == null ? -1 : emulator.paletteColour(index);
        });
        tty.setModeSource(() -> emulator);
        tty.setFramebufferSource(this::openFramebuffer);
    }

    synchronized void rebuild() {
        Terminal oldTerm = getTerminal();
        var oldWidth = oldTerm == null ? -1 : oldTerm.getWidth();
        var oldHeight = oldTerm == null ? -1 : oldTerm.getHeight();

        var textScale = this.textScale * 0.5;
        var termWidth = (int) Math.max(
            (double) Math.round((origin.getWidth() - 2.0 * (MonitorBlockEntity.RENDER_BORDER + MonitorBlockEntity.RENDER_MARGIN)) / (textScale * 6.0 * MonitorBlockEntity.RENDER_PIXEL_SCALE)),
            1.0
        );
        var termHeight = (int) Math.max(
            (double) Math.round((origin.getHeight() - 2.0 * (MonitorBlockEntity.RENDER_BORDER + MonitorBlockEntity.RENDER_MARGIN)) / (textScale * 9.0 * MonitorBlockEntity.RENDER_PIXEL_SCALE)),
            1.0
        );

        if (terminal == null) {
            terminal = new NetworkedTerminal(termWidth, termHeight, colour, this::markChanged);
            buffer = new Terminal(termWidth, termHeight, colour, this::markDirty);
            emulator = new TerminalEmulator(buffer);
            emulator.attach(tty);
            markChanged();
        } else {
            terminal.resize(termWidth, termHeight);
            if (buffer != null) buffer.resize(termWidth, termHeight);
            if (framebuffer != null) framebuffer.resize(termWidth, termHeight);
        }
        tty.resize(termWidth, termHeight);

        if (oldWidth != termWidth || oldHeight != termHeight) {
            terminal.clear();
            if (buffer != null) buffer.clear();
            resized.set(true);
            markChanged();
        }
    }

    /** Show what the TTY rendered (or the framebuffer) since the last tick. Called on the server thread. */
    void tick() {
        if (!dirty.getAndSet(false)) return;
        @Nullable Terminal source, target, buffer;
        boolean cursor;
        synchronized (this) {
            target = terminal;
            buffer = this.buffer;
            var framebuffer = this.framebuffer;
            cursor = framebuffer == null || !framebufferShown;
            source = framebuffer == null || !framebufferShown ? buffer : framebuffer.grid();
        }
        if (target == null || source == null || buffer == null) return;
        target.setMouseReporting(buffer.getMouseReporting());
        DisplayCopy.copy(source, target, cursor);
    }

    private void markDirty() {
        if (!dirty.getAndSet(true)) TickScheduler.schedule(origin.tickToken);
    }

    /** Take the monitor's display for a framebuffer, or {@code null} if a program holds it (or there is no display). */
    private synchronized @Nullable Framebuffer openFramebuffer() {
        var buffer = this.buffer;
        if (buffer == null || framebuffer != null) return null;
        synchronized (buffer) {
            framebuffer = new Framebuffer(buffer.getWidth(), buffer.getHeight(), colour, buffer.getPalette(), this);
        }
        framebufferShown = true;
        markDirty();
        return framebuffer;
    }

    @Override
    public void changed(Framebuffer framebuffer) {
        markDirty();
    }

    @Override
    public synchronized void setShown(Framebuffer framebuffer, boolean shown) {
        if (this.framebuffer != framebuffer || framebufferShown == shown) return;
        framebufferShown = shown;
        markDirty();
    }

    @Override
    public synchronized void close(Framebuffer framebuffer) {
        if (this.framebuffer != framebuffer) return;
        framebuffer.markClosed();
        this.framebuffer = null;
        framebufferShown = false;
        markDirty();
    }

    /**
     * The monitor was rebuilt around another origin block (it grew to the left or upwards, or merged with another
     * monitor): keep this terminal and TTY, so programs drawing on the monitor go on, and follow the new size.
     *
     * @param origin The new top left block.
     */
    void moveTo(MonitorBlockEntity origin) {
        this.origin = origin;
    }

    /** Whether {@code monitor} is this monitor's origin block. */
    boolean hasOrigin(MonitorBlockEntity monitor) {
        return origin == monitor;
    }

    synchronized void reset() {
        if (terminal == null) return;
        terminal = null;
        emulator = null;
        buffer = null;
        if (framebuffer != null) framebuffer.markClosed();
        framebuffer = null;
        tty.detach();
        markChanged();
    }

    /** The TTY of this monitor. */
    public Tty getTty() {
        return tty;
    }

    /**
     * The monitor was touched: report a click to the TTY, if a program asked for mouse input (in cells, or in pixels
     * if it asked for SGR-Pixels).
     *
     * @param x The pixel column on the monitor's framebuffer grid, starting at 0.
     * @param y The pixel row, starting at 0.
     */
    void touch(int x, int y) {
        String press, release;
        synchronized (this) {
            var emulator = this.emulator;
            if (emulator == null) return;
            var mode = emulator.mouseMode();
            var encoding = emulator.mouseEncoding();
            press = encoder.mouse(InputEncoder.Mouse.PRESS, 1, x, y, mode, encoding);
            release = encoder.mouse(InputEncoder.Mouse.RELEASE, 1, x, y, mode, encoding);
        }
        if (press != null) tty.input(press);
        if (release != null) tty.input(release);
    }

    private void markChanged() {
        if (!changed.getAndSet(true)) TickScheduler.schedule(origin.tickToken);
    }

    int getTextScale() {
        return textScale;
    }

    synchronized void setTextScale(int textScale) {
        if (this.textScale == textScale) return;
        this.textScale = textScale;
        rebuild();
    }

    boolean pollResized() {
        return resized.getAndSet(false);
    }

    boolean pollTerminalChanged() {
        return changed.getAndSet(false);
    }

    @Nullable
    @VisibleForTesting
    public NetworkedTerminal getTerminal() {
        return terminal;
    }
}
