// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.terminal;

import org.jspecify.annotations.Nullable;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The terminal font as bitmaps, read from the texture the client draws text with, so programs can draw the same
 * characters into a framebuffer (#91).
 */
public final class TerminalFont {
    private static final String TEXTURE = "/assets/cc_polyglot/textures/gui/term_font.png";
    private static final int CHARACTERS = 256;
    /** Characters per row of the texture, and the gap around each glyph. */
    private static final int TEXTURE_COLUMNS = 16;
    private static final int GAP = 2;

    private static volatile byte @Nullable [] glyphs;

    private TerminalFont() {
    }

    /**
     * The glyphs of the 256 characters: {@link Terminal#CELL_HEIGHT} bytes per character, one per row from the top,
     * bit {@code 1 << x} set where column {@code x} is drawn.
     *
     * @return A fresh copy of the glyphs.
     */
    public static byte[] glyphs() {
        var result = glyphs;
        if (result == null) glyphs = result = load();
        return result.clone();
    }

    private static byte[] load() {
        try (var stream = TerminalFont.class.getResourceAsStream(TEXTURE)) {
            if (stream == null) throw new IllegalStateException("Missing " + TEXTURE);
            var image = ImageIO.read(stream);
            var result = new byte[CHARACTERS * Terminal.CELL_HEIGHT];
            for (var c = 0; c < CHARACTERS; c++) {
                var x0 = 1 + (c % TEXTURE_COLUMNS) * (Terminal.CELL_WIDTH + GAP);
                var y0 = 1 + (c / TEXTURE_COLUMNS) * (Terminal.CELL_HEIGHT + GAP);
                for (var y = 0; y < Terminal.CELL_HEIGHT; y++) {
                    var bits = 0;
                    for (var x = 0; x < Terminal.CELL_WIDTH; x++) {
                        if ((image.getRGB(x0 + x, y0 + y) >>> 24) >= 0x80) bits |= 1 << x;
                    }
                    result[c * Terminal.CELL_HEIGHT + y] = (byte) bits;
                }
            }
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
