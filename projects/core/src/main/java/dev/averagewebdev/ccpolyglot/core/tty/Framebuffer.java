// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Palette;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;

import java.nio.ByteBuffer;

/**
 * Direct access to a display (#91): a pixel buffer of the display's size ({@link Terminal#CELL_WIDTH} ×
 * {@link Terminal#CELL_HEIGHT} pixels per character cell) with a palette of its own, which the display shows instead of
 * its TTY while a program holds it, like a virtual console in graphics mode. What the TTY renders meanwhile goes on
 * off screen and shows again when the framebuffer is {@linkplain #close() closed}.
 * <p>
 * A pixel is a palette index (0–15, the ANSI colour indices of the TTY). Thread-safe: programs draw on the computer
 * thread, the display copies on the server thread.
 */
public final class Framebuffer {
    /** The display a framebuffer belongs to. */
    public interface Host {
        /** The framebuffer changed: show it (once per tick is enough). */
        void changed(Framebuffer framebuffer);

        /** Show the TTY instead of the framebuffer, or the framebuffer again. */
        void setShown(Framebuffer framebuffer, boolean shown);

        /** Give the display back to the TTY. */
        void close(Framebuffer framebuffer);
    }

    private final Terminal grid;
    private final Host host;
    private volatile boolean closed;

    /**
     * @param columns The width of the display in characters.
     * @param rows    The height of the display in characters.
     * @param colour  Whether the display shows colours.
     * @param palette The palette to start with (the TTY's, so colours look the same until the program changes them).
     * @param host    The display.
     */
    public Framebuffer(int columns, int rows, boolean colour, Palette palette, Host host) {
        grid = new Terminal(columns, rows, colour);
        grid.setPixels(new byte[grid.pixelWidth() * grid.pixelHeight()]);
        this.host = host;
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
            var rgb = palette.getColour(i);
            grid.getPalette().setColour(i, rgb[0], rgb[1], rgb[2]);
        }
    }

    /** The pixels and palette shown; read it while holding its lock. */
    public Terminal grid() {
        return grid;
    }

    public int columns() {
        return grid.getWidth();
    }

    public int rows() {
        return grid.getHeight();
    }

    /** The width in pixels. */
    public int width() {
        return grid.pixelWidth();
    }

    /** The height in pixels. */
    public int height() {
        return grid.pixelHeight();
    }

    public boolean isColour() {
        return grid.isColour();
    }

    public boolean isClosed() {
        return closed;
    }

    /**
     * Copy a rectangle of pixels onto the display, clipped to it.
     *
     * @param x      The left edge.
     * @param y      The top edge.
     * @param width  The width of the rectangle.
     * @param height The height of the rectangle.
     * @param data   The palette indices; pixel {@code (i, j)} of the rectangle is at {@code j * stride + i} from the
     *               buffer's position.
     * @param stride The distance between two rows in {@code data}, at least {@code width}.
     * @throws IllegalArgumentException If {@code data} is too short or holds a value above 15.
     */
    public void setPixels(int x, int y, int width, int height, ByteBuffer data, int stride) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("width and height must not be negative");
        if (stride < width) throw new IllegalArgumentException("stride must be at least the width");
        if (width == 0 || height == 0) return;
        var base = data.position();
        if ((long) (height - 1) * stride + width > data.remaining()) {
            throw new IllegalArgumentException("expected " + ((long) (height - 1) * stride + width) + " bytes, got " + data.remaining());
        }
        for (var row = 0; row < height; row++) {
            var start = base + row * stride;
            for (var i = 0; i < width; i++) checkColour(data.get(start + i));
        }
        if (closed) return;
        synchronized (grid) {
            var pixels = pixels();
            int w = grid.pixelWidth(), h = grid.pixelHeight();
            var x0 = Math.max(0, x);
            var x1 = (int) Math.min(w, (long) x + width);
            var y0 = Math.max(0, y);
            var y1 = (int) Math.min(h, (long) y + height);
            if (x0 >= x1 || y0 >= y1) return;
            for (var row = y0; row < y1; row++) {
                data.get(base + (row - y) * stride + (x0 - x), pixels, row * w + x0, x1 - x0);
            }
        }
        host.changed(this);
    }

    /**
     * Read a rectangle of pixels; pixels outside the display read as 0.
     *
     * @return The palette indices, row by row.
     */
    public byte[] getPixels(int x, int y, int width, int height) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("width and height must not be negative");
        var result = new byte[Math.multiplyExact(width, height)];
        synchronized (grid) {
            var pixels = pixels();
            int w = grid.pixelWidth(), h = grid.pixelHeight();
            var x0 = Math.max(0, x);
            var x1 = (int) Math.min(w, (long) x + width);
            for (var row = Math.max(0, y); row < Math.min(h, (long) y + height); row++) {
                if (x0 < x1) System.arraycopy(pixels, row * w + x0, result, (row - y) * width + (x0 - x), x1 - x0);
            }
        }
        return result;
    }

    /** Fill a rectangle of pixels with one palette index, clipped to the display. */
    public void fill(int x, int y, int width, int height, int colour) {
        checkColour(colour);
        if (closed) return;
        synchronized (grid) {
            var pixels = pixels();
            int w = grid.pixelWidth(), h = grid.pixelHeight();
            var x0 = Math.max(0, x);
            var x1 = (int) Math.min(w, (long) x + width);
            var y0 = Math.max(0, y);
            var y1 = (int) Math.min(h, (long) y + height);
            if (x0 >= x1 || y0 >= y1) return;
            for (var row = y0; row < y1; row++) java.util.Arrays.fill(pixels, row * w + x0, row * w + x1, (byte) colour);
        }
        host.changed(this);
    }

    /**
     * The colour a palette index shows.
     *
     * @param index 0–15.
     * @return The colour as {@code 0xRRGGBB}.
     */
    public int paletteColour(int index) {
        synchronized (grid) {
            var rgb = grid.getPalette().getColour(index);
            return channel(rgb[0]) << 16 | channel(rgb[1]) << 8 | channel(rgb[2]);
        }
    }

    /**
     * Change the colour a palette index shows.
     *
     * @param index 0–15.
     * @param rgb   The colour as {@code 0xRRGGBB}.
     */
    public void setPaletteColour(int index, int rgb) {
        if (closed) return;
        synchronized (grid) {
            grid.getPalette().setColour(index,
                ((rgb >> 16) & 0xFF) / 255.0, ((rgb >> 8) & 0xFF) / 255.0, (rgb & 0xFF) / 255.0);
        }
        host.changed(this);
    }

    /** Give every palette index its default colour again. */
    public void resetPalette() {
        if (closed) return;
        synchronized (grid) {
            grid.getPalette().resetColours();
        }
        host.changed(this);
    }

    /** The display changed size: the framebuffer takes the new size and is blank (palette index 0). */
    public void resize(int columns, int rows) {
        synchronized (grid) {
            grid.resize(columns, rows);
        }
    }

    /** Give the display back to its TTY, which shows what it rendered meanwhile. Closing twice does nothing. */
    public void close() {
        if (closed) return;
        host.close(this);
    }

    /**
     * Show the TTY instead of this framebuffer (while its holder is stopped), or this framebuffer again.
     *
     * @param shown Whether the framebuffer is shown.
     */
    public void setShown(boolean shown) {
        if (closed) return;
        host.setShown(this, shown);
    }

    /** Called by the host when it gave the display back (also when the device went away). */
    public void markClosed() {
        closed = true;
    }

    private byte[] pixels() {
        var pixels = grid.getPixels();
        if (pixels == null) throw new IllegalStateException("framebuffer has no pixels");
        return pixels;
    }

    private static int channel(double value) {
        return Math.clamp(Math.round(value * 255), 0, 255);
    }

    private static void checkColour(int colour) {
        if (colour < 0 || colour >= Palette.PALETTE_SIZE) {
            throw new IllegalArgumentException("invalid colour " + colour + " (expected 0-15)");
        }
    }
}
