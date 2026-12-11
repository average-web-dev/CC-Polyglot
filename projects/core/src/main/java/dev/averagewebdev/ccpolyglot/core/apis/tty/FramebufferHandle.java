// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.tty;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.terminal.TerminalFont;
import dev.averagewebdev.ccpolyglot.core.tty.Framebuffer;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Optional;

/**
 * Direct access to the display of a TTY (#91): while it is open, the display shows these pixels instead of the TTY,
 * like a Linux virtual console in graphics mode. A character cell is {@link Terminal#CELL_WIDTH} ×
 * {@link Terminal#CELL_HEIGHT} pixels, so a 51 × 19 computer screen is 306 × 171 pixels. Input still arrives through the TTY. What is written to the TTY meanwhile
 * is rendered off screen and shows again once the framebuffer is closed, which happens by itself when the process that
 * opened it ends. While that process is stopped (Ctrl+Z) the display shows the TTY.
 * <p>
 * A pixel is a colour index (0–15, as in {@code ESC [ 38;5;n m}) into the framebuffer's own palette, which starts as
 * the TTY's. Coordinates start at 0 at the top left.
 *
 * @cc.module internal/pty.Framebuffer
 */
public final class FramebufferHandle {
    private final Framebuffer framebuffer;
    private final @Nullable Kernel kernel;
    private final Kernel.@Nullable ProcessWatcher watcher;

    FramebufferHandle(Framebuffer framebuffer, @Nullable Kernel kernel, int holder) {
        this.framebuffer = framebuffer;
        this.kernel = kernel;
        if (kernel == null) {
            watcher = null;
            return;
        }
        watcher = new Kernel.ProcessWatcher() {
            @Override
            public void stopped(int pid, boolean stopped) {
                if (pid == holder) framebuffer.setShown(!stopped);
            }

            @Override
            public void ended(int pid) {
                if (pid == holder) release();
            }

            @Override
            public void closed() {
                release();
            }
        };
        kernel.addWatcher(watcher);
    }

    private void release() {
        framebuffer.close();
        if (kernel != null && watcher != null) kernel.removeWatcher(watcher);
    }

    /**
     * The size of the framebuffer.
     *
     * @return The width and height in pixels, and the display's size in character cells.
     */
    @ScriptFunction
    public FramebufferSize getSize() {
        return new FramebufferSize(framebuffer.width(), framebuffer.height(), framebuffer.columns(), framebuffer.rows());
    }

    /**
     * The size of a framebuffer: {@code width} × {@code height} pixels, {@code columns} × {@code rows} character cells
     * of 6 × 9 pixels.
     *
     * @param width   The width in pixels.
     * @param height  The height in pixels.
     * @param columns The width in characters.
     * @param rows    The height in characters.
     */
    public record FramebufferSize(int width, int height, int columns, int rows) {
    }

    /**
     * Whether the display shows colours (otherwise every colour shows as grey).
     *
     * @return Whether colours are shown.
     */
    @ScriptFunction
    public boolean isColor() {
        return framebuffer.isColour();
    }

    /**
     * Whether the framebuffer is still open.
     *
     * @return {@code false} once it was closed, its process ended or the display went away.
     */
    @ScriptFunction
    public boolean isOpen() {
        return !framebuffer.isClosed();
    }

    /**
     * Copy a rectangle of pixels onto the display, clipped to it.
     *
     * @param x      The left edge.
     * @param y      The top edge.
     * @param width  The width of the rectangle.
     * @param height The height of the rectangle.
     * @param pixels The colour indices (0–15), row by row: pixel {@code (i, j)} of the rectangle is
     *               {@code pixels[j * stride + i]}.
     * @param stride The distance between two rows in {@code pixels} (default {@code width}), so a rectangle can be
     *               copied out of a bigger image.
     * @throws ScriptException If {@code pixels} is too short or holds a value above 15.
     */
    @ScriptFunction
    public void setPixels(@Index int x, @Index int y, int width, int height, ByteBuffer pixels, Optional<Integer> stride) throws ScriptException {
        try {
            framebuffer.setPixels(x, y, width, height, pixels, stride.orElse(width));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    /**
     * Read a rectangle of pixels; pixels outside the display read as 0.
     *
     * @param x      The left edge.
     * @param y      The top edge.
     * @param width  The width of the rectangle.
     * @param height The height of the rectangle.
     * @return The colour indices, row by row.
     * @throws ScriptException If the width or height is negative.
     */
    @ScriptFunction
    public byte[] getPixels(@Index int x, @Index int y, int width, int height) throws ScriptException {
        try {
            return framebuffer.getPixels(x, y, width, height);
        } catch (IllegalArgumentException | ArithmeticException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    /**
     * Fill a rectangle of pixels with one colour, clipped to the display.
     *
     * @param x      The left edge.
     * @param y      The top edge.
     * @param width  The width of the rectangle.
     * @param height The height of the rectangle.
     * @param color  The colour index, 0–15.
     * @throws ScriptException If the colour index is out of range.
     */
    @ScriptFunction
    public void fill(@Index int x, @Index int y, int width, int height, int color) throws ScriptException {
        framebuffer.fill(x, y, width, height, checkIndex(color));
    }

    /**
     * Fill the whole framebuffer with one colour.
     *
     * @param color The colour index, 0–15 (default 0, black).
     * @throws ScriptException If the colour index is out of range.
     */
    @ScriptFunction
    public void clear(Optional<Integer> color) throws ScriptException {
        framebuffer.fill(0, 0, framebuffer.width(), framebuffer.height(), checkIndex(color.orElse(0)));
    }

    /**
     * The display's font, to draw text into pixels: 9 bytes per character (0–255), one per row from the top, bit
     * {@code 1 << x} set where column {@code x} (0–5, from the left) is drawn.
     *
     * @return The glyphs of the 256 characters, character {@code c} at {@code c * 9}.
     */
    @ScriptFunction
    public byte[] getFont() {
        return TerminalFont.glyphs();
    }

    /**
     * The colour a colour index shows on the display while the framebuffer is open (the TTY's palette when it was
     * opened, until changed).
     *
     * @param index The colour index, 0–15.
     * @return The colour as {@code 0xRRGGBB}.
     * @throws ScriptException If the index is out of range.
     */
    @ScriptFunction
    public int getPaletteColor(int index) throws ScriptException {
        return framebuffer.paletteColour(checkIndex(index));
    }

    /**
     * Change the colour a colour index shows while the framebuffer is open; the TTY's palette is not changed.
     *
     * @param index The colour index, 0–15.
     * @param color The colour as {@code 0xRRGGBB}.
     * @throws ScriptException If the index is out of range.
     */
    @ScriptFunction
    public void setPaletteColor(int index, int color) throws ScriptException {
        framebuffer.setPaletteColour(checkIndex(index), color & 0xFFFFFF);
    }

    /** Give every colour index its default colour. */
    @ScriptFunction
    public void resetPalette() {
        framebuffer.resetPalette();
    }

    /** Give the display back to the TTY, which shows what was written to it meanwhile. Closing twice does nothing. */
    @ScriptFunction
    public void close() {
        release();
    }

    private static int checkIndex(int index) throws ScriptException {
        if (index < 0 || index > 15) throw new ScriptException("Color index must be 0-15, got " + index);
        return index;
    }
}
