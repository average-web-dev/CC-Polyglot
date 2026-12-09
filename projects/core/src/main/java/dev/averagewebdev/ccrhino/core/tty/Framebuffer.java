// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.tty;

import dev.averagewebdev.ccrhino.core.terminal.Palette;
import dev.averagewebdev.ccrhino.core.terminal.Terminal;

/**
 * Direct access to a display (#91): a grid of character cells with colours and a palette of its own, which the display
 * shows instead of its TTY while a program holds it, like a virtual console in graphics mode. What the TTY renders
 * meanwhile goes on off screen and shows again when the framebuffer is {@linkplain #close() closed}.
 * <p>
 * Colours are blit digits ({@code 0} white … {@code f} black) in the cells and ANSI colour indices (0–15) in the
 * palette, the index of blit digit {@code d} being {@code 15 - d}, as on the TTY. Thread-safe: programs draw on the
 * computer thread, the display copies on the server thread.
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
        this.host = host;
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
            var rgb = palette.getColour(i);
            grid.getPalette().setColour(i, rgb[0], rgb[1], rgb[2]);
        }
    }

    /** The cells and palette shown; read it while holding its lock. */
    public Terminal grid() {
        return grid;
    }

    public int columns() {
        return grid.getWidth();
    }

    public int rows() {
        return grid.getHeight();
    }

    public boolean isColour() {
        return grid.isColour();
    }

    public boolean isClosed() {
        return closed;
    }

    /**
     * Write a run of cells from {@code (x, y)} on, clipped to the grid; the three strings must have the same length.
     *
     * @param text             The characters (one per cell, 0–255).
     * @param textColour       The text colours as blit digits.
     * @param backgroundColour The background colours as blit digits.
     * @throws IllegalArgumentException If the lengths differ or a colour is no blit digit.
     */
    public void blit(int x, int y, String text, String textColour, String backgroundColour) {
        var length = text.length();
        if (textColour.length() != length || backgroundColour.length() != length) {
            throw new IllegalArgumentException("text and colours must have the same length");
        }
        checkDigits(textColour);
        checkDigits(backgroundColour);
        if (closed) return;
        synchronized (grid) {
            if (y < 0 || y >= grid.getHeight()) return;
            var from = Math.max(0, -x);
            var to = Math.min(length, grid.getWidth() - x);
            if (from >= to) return;
            grid.getLine(y).write(text.substring(from, to), x + from);
            grid.getTextColourLine(y).write(textColour.substring(from, to), x + from);
            grid.getBackgroundColourLine(y).write(backgroundColour.substring(from, to), x + from);
        }
        host.changed(this);
    }

    /**
     * Fill a rectangle of cells, clipped to the grid.
     *
     * @param character        The character of every cell.
     * @param textColour       The text colour as a blit digit.
     * @param backgroundColour The background colour as a blit digit.
     */
    public void fill(int x, int y, int width, int height, char character, char textColour, char backgroundColour) {
        checkDigits(String.valueOf(textColour) + backgroundColour);
        if (closed) return;
        synchronized (grid) {
            var x0 = Math.max(0, x);
            var x1 = (int) Math.min(grid.getWidth(), (long) x + width);
            var y0 = Math.max(0, y);
            var y1 = (int) Math.min(grid.getHeight(), (long) y + height);
            if (x0 >= x1 || y0 >= y1) return;
            var count = x1 - x0;
            var text = String.valueOf(character).repeat(count);
            var fg = String.valueOf(textColour).repeat(count);
            var bg = String.valueOf(backgroundColour).repeat(count);
            for (var row = y0; row < y1; row++) {
                grid.getLine(row).write(text, x0);
                grid.getTextColourLine(row).write(fg, x0);
                grid.getBackgroundColourLine(row).write(bg, x0);
            }
        }
        host.changed(this);
    }

    /**
     * The colour an ANSI colour index shows.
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
     * Change the colour an ANSI colour index shows.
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

    /** Give every colour index its default colour again. */
    public void resetPalette() {
        if (closed) return;
        synchronized (grid) {
            grid.getPalette().resetColours();
        }
        host.changed(this);
    }

    /** The display changed size: the grid takes the new size and is blank. */
    public void resize(int columns, int rows) {
        synchronized (grid) {
            grid.resize(columns, rows);
            grid.clear();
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

    private static int channel(double value) {
        return Math.clamp(Math.round(value * 255), 0, 255);
    }

    private static void checkDigits(String colours) {
        for (var i = 0; i < colours.length(); i++) {
            var c = colours.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F')) {
                throw new IllegalArgumentException("invalid colour '" + c + "'");
            }
        }
    }
}
