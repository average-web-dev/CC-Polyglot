// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.apis.tty;

import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.tty.Framebuffer;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Direct access to the display of a TTY (#91): while it is open, the display shows these cells instead of the TTY, like
 * a Linux virtual console in graphics mode. Input still arrives through the TTY. What is written to the TTY meanwhile
 * is rendered off screen and shows again once the framebuffer is closed, which happens by itself when the process that
 * opened it ends. While that process is stopped (Ctrl+Z) the display shows the TTY.
 * <p>
 * Colours are blit digits ({@code 0} white … {@code f} black) in cells and colour indices (0–15, as in
 * {@code ESC [ 38;5;n m}) in the palette; the index of blit digit {@code d} is {@code 15 - d}. Coordinates start at 0.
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
     * The size of the display.
     *
     * @return The width and height in characters.
     */
    @ScriptFunction
    public TtyHandle.TtySize getSize() {
        return new TtyHandle.TtySize(framebuffer.columns(), framebuffer.rows());
    }

    /**
     * Whether the display shows colours.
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
     * Write a run of cells, clipped to the display: one character and two colours per cell, as {@code term.blit}.
     *
     * @param x               The column of the first cell.
     * @param y               The row.
     * @param text            The characters (CC's font: 0–255; 128–159 are the 2×3 block characters).
     * @param textColor       The text colour of each cell, as blit digits.
     * @param backgroundColor The background colour of each cell, as blit digits.
     * @throws ScriptException If the lengths differ or a colour is no blit digit.
     */
    @ScriptFunction
    public void blit(int x, int y, String text, String textColor, String backgroundColor) throws ScriptException {
        try {
            framebuffer.blit(x, y, text, textColor, backgroundColor);
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    /**
     * Fill a rectangle of cells, clipped to the display.
     *
     * @param x               The column of the top left cell.
     * @param y               The row of the top left cell.
     * @param width           The width in cells.
     * @param height          The height in cells.
     * @param backgroundColor The background colour, a blit digit.
     * @param character       The character of every cell (default a space).
     * @param textColor       The text colour, a blit digit (default {@code 0}, white).
     * @throws ScriptException If a colour is no blit digit or the character is not one character.
     */
    @ScriptFunction
    public void fill(
        int x, int y, int width, int height, String backgroundColor, Optional<String> character, Optional<String> textColor
    ) throws ScriptException {
        var ch = character.orElse(" ");
        var fg = textColor.orElse("0");
        if (ch.length() != 1) throw new ScriptException("Character must be one character, got '" + ch + "'");
        if (fg.length() != 1 || backgroundColor.length() != 1) throw new ScriptException("Colours must be one blit digit");
        try {
            framebuffer.fill(x, y, width, height, ch.charAt(0), fg.charAt(0), backgroundColor.charAt(0));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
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
