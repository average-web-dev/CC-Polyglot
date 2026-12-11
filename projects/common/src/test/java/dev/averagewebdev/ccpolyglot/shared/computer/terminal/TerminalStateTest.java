// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.terminal;

import dev.averagewebdev.ccpolyglot.core.terminal.Palette;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests {@link TerminalState} round tripping works as expected.
 */
public class TerminalStateTest {
    @RepeatedTest(5)
    public void testRoundTrip() {
        var terminal = randomTerminal();

        var buffer = new FriendlyByteBuf(Unpooled.directBuffer());
        TerminalState.STREAM_CODEC.encode(buffer, TerminalState.create(terminal));

        checkEqual(terminal, read(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @RepeatedTest(3)
    public void testPixelsRoundTrip() {
        var random = new Random();
        var terminal = new NetworkedTerminal(7, 3, true);
        var pixels = new byte[terminal.pixelWidth() * terminal.pixelHeight()];
        for (var i = 0; i < pixels.length; i++) pixels[i] = (byte) random.nextInt(16);
        terminal.setPixels(pixels);

        var buffer = new FriendlyByteBuf(Unpooled.directBuffer());
        TerminalState.STREAM_CODEC.encode(buffer, TerminalState.create(terminal));
        var copy = read(buffer);
        assertArrayEquals(pixels, copy.getPixels());
        assertEquals(0, buffer.readableBytes());

        terminal.setPixels(null);
        buffer = new FriendlyByteBuf(Unpooled.directBuffer());
        TerminalState.STREAM_CODEC.encode(buffer, TerminalState.create(terminal));
        TerminalState.STREAM_CODEC.decode(buffer).apply(copy);
        assertNull(copy.getPixels(), "back to text");
    }

    /**
     * While pixels are shown the text is not drawn and not sent (#57): a state carries the palette and the pixels. The
     * first state after the pixels are gone carries the text as it is then.
     */
    @Test
    public void textLeftOutWhilePixelsShown() {
        var terminal = randomTerminal();
        var viewer = roundTrip(terminal).create();
        checkEqual(terminal, viewer);

        var pixels = new byte[terminal.pixelWidth() * terminal.pixelHeight()];
        Arrays.fill(pixels, (byte) 14);
        terminal.setPixels(pixels);
        terminal.getLine(0).write("changed...");
        terminal.getPalette().setColour(14, 0.5, 0.25, 1);

        var state = TerminalState.create(terminal);
        assertEquals(Palette.PALETTE_SIZE * 3 + PixelCodec.encode(pixels).length, state.size(), "no text in the state");
        roundTrip(terminal).apply(viewer);
        assertArrayEquals(pixels, viewer.getPixels());
        assertArrayEquals(rgb8(terminal), rgb8(viewer), "the palette is sent with the pixels");
        assertNotEquals(terminal.getLine(0).toString(), viewer.getLine(0).toString(), "the hidden text is not sent");

        // A viewer who arrives while pixels are shown gets them, and a blank text it does not draw.
        var late = roundTrip(terminal).create();
        assertArrayEquals(pixels, late.getPixels());

        terminal.setPixels(null);
        roundTrip(terminal).apply(viewer);
        roundTrip(terminal).apply(late);
        assertNull(viewer.getPixels(), "text again");
        checkEqual(terminal, viewer);
        checkEqual(terminal, late);
    }

    private static TerminalState roundTrip(NetworkedTerminal terminal) {
        var buffer = new FriendlyByteBuf(Unpooled.directBuffer());
        TerminalState.STREAM_CODEC.encode(buffer, TerminalState.create(terminal));
        var state = TerminalState.STREAM_CODEC.decode(buffer);
        assertEquals(0, buffer.readableBytes());
        return state;
    }

    private static int[] rgb8(Terminal terminal) {
        var rgb8 = new int[Palette.PALETTE_SIZE];
        for (var i = 0; i < Palette.PALETTE_SIZE; i++) rgb8[i] = Palette.encodeRGB8(terminal.getPalette().getColour(i));
        return rgb8;
    }

    private static NetworkedTerminal randomTerminal() {
        var random = new Random();
        var terminal = new NetworkedTerminal(10, 5, true);
        for (var y = 0; y < terminal.getHeight(); y++) {
            var buffer = terminal.getLine(y);
            for (var x = 0; x < buffer.length(); x++) buffer.setChar(x, (char) (random.nextInt(26) + 65));
        }

        terminal.setTextColour(random.nextInt(16));
        terminal.setBackgroundColour(random.nextInt(16));
        terminal.setCursorPos(random.nextInt(terminal.getWidth()), random.nextInt(terminal.getHeight()));
        terminal.setMouseReporting(random.nextBoolean());
        terminal.setMouseMotion(terminal.getMouseReporting() && random.nextBoolean());

        return terminal;
    }

    private static void checkEqual(Terminal expected, Terminal actual) {
        assertNotNull(expected, "Expected cannot be null");
        assertNotNull(actual, "Actual cannot be null");
        assertEquals(expected.isColour(), actual.isColour(), "isColour must match");
        assertEquals(expected.getHeight(), actual.getHeight(), "Heights must match");
        assertEquals(expected.getWidth(), actual.getWidth(), "Widths must match");
        assertEquals(expected.getTextColour(), actual.getTextColour(), "Text colours must match");
        assertEquals(expected.getBackgroundColour(), actual.getBackgroundColour(), "Background colours must match");
        assertEquals(expected.getCursorX(), actual.getCursorX(), "Cursor x must match");
        assertEquals(expected.getCursorY(), actual.getCursorY(), "Cursor y must match");
        assertEquals(expected.getMouseReporting(), actual.getMouseReporting(), "Mouse reporting must match");
        assertEquals(expected.getMouseMotion(), actual.getMouseMotion(), "Mouse motion must match");

        for (var y = 0; y < expected.getHeight(); y++) {
            assertEquals(expected.getLine(y).toString(), actual.getLine(y).toString());
        }
    }

    private static NetworkedTerminal read(FriendlyByteBuf buffer) {
        return TerminalState.STREAM_CODEC.decode(buffer).create();
    }
}
