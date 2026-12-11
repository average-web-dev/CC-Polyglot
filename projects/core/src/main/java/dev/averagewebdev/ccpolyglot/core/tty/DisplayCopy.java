// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Palette;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;

/** Copies what a display shows from an off-screen terminal: a TTY's rendering or a {@link Framebuffer}. */
public final class DisplayCopy {
    private DisplayCopy() {
    }

    /**
     * Copy the rows, pixels, cursor, colours and palette of {@code source} onto {@code target} (as far as they
     * overlap).
     *
     * @param source The off-screen terminal; its lock is taken.
     * @param target The display.
     * @param cursor Whether to show the source's cursor (a framebuffer has none).
     */
    public static void copy(Terminal source, Terminal target, boolean cursor) {
        synchronized (source) {
            var height = Math.min(source.getHeight(), target.getHeight());
            for (var y = 0; y < height; y++) {
                target.setLine(y, source.getLine(y).toString(), source.getTextColourLine(y).toString(),
                    source.getBackgroundColourLine(y).toString());
            }
            if (cursor) {
                target.setCursorPos(source.getCursorX(), source.getCursorY());
                target.setTextColour(source.getTextColour());
                target.setBackgroundColour(source.getBackgroundColour());
            }
            target.setCursorBlink(cursor && source.getCursorBlink());
            copyPalette(source, target);
            copyPixels(source, target);
        }
        target.setChanged();
    }

    private static void copyPixels(Terminal source, Terminal target) {
        var pixels = source.getPixels();
        synchronized (target) {
            if (pixels == null || source.pixelWidth() != target.pixelWidth() || source.pixelHeight() != target.pixelHeight()) {
                target.setPixels(null);
                return;
            }
            var copy = target.getPixels();
            if (copy == null) copy = new byte[pixels.length];
            System.arraycopy(pixels, 0, copy, 0, pixels.length);
            target.setPixels(copy);
        }
    }

    /** Copy the palette of {@code source} (whose lock the caller holds) onto {@code target}. */
    static void copyPalette(Terminal source, Terminal target) {
        synchronized (target) {
            var palette = target.getPalette();
            for (var i = 0; i < Palette.PALETTE_SIZE; i++) {
                var rgb = source.getPalette().getColour(i);
                palette.setColour(i, rgb[0], rgb[1], rgb[2]);
            }
        }
    }
}
