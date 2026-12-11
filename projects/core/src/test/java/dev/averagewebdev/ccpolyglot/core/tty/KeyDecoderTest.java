// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link KeyDecoder} on its own; the ROM's tty tests (src/test/ts/stdio/tty.ts) check it through internal/keys.
 */
class KeyDecoderTest {
    /** An input as `type code "key" modifiers`, as tty.ts checks them. */
    private static String keyOf(KeyDecoder.Input input) {
        return switch (input) {
            case KeyDecoder.MouseInput mouse -> "mouse " + mouse.action() + " " + mouse.button() + " " + mouse.x() + ","
                + mouse.y() + (mouse.pixels() ? " px" : "");
            case KeyDecoder.PasteInput paste -> "paste " + paste.text();
            case KeyDecoder.KeyInput key -> {
                var mods = (key.ctrlKey() ? "C" : "") + (key.altKey() ? "A" : "") + (key.shiftKey() ? "S" : "")
                    + (key.metaKey() ? "M" : "") + (key.repeat() ? "R" : "");
                yield key.type() + " " + key.code() + " \"" + key.key() + "\"" + (mods.isEmpty() ? "" : " " + mods);
            }
        };
    }

    private static List<String> decode(String data, boolean pixels) {
        return KeyDecoder.decode(data, pixels).stream().map(KeyDecoderTest::keyOf).toList();
    }

    @Test
    void legacyKeys() {
        assertEquals(List.of(
            "keydown KeyA \"A\" S", "keydown Digit1 \"!\" S", "keydown KeyX \"x\" A", "keydown KeyC \"c\" C",
            "keydown Enter \"Enter\"", "keydown Backspace \"Backspace\"", "keydown ArrowRight \"ArrowRight\" C",
            "keydown Delete \"Delete\"", "keydown F1 \"F1\"", "keydown Tab \"Tab\" S", "keydown Unidentified \"é\""
        ), decode("A!\u001bx\u0003\r\u007f\u001b[1;5C\u001b[3~\u001bOP\u001b[Zé", false));
    }

    @Test
    void kittyKeys() {
        assertEquals(List.of(
            "keydown KeyA \"a\"", "keydown KeyA \"A\" SR", "keyup KeyA \"a\" C", "keydown Digit1 \"!\" S",
            "keydown Numpad0 \"0\"", "keyup NumpadEnter \"Enter\"", "keydown ShiftRight \"Shift\" S",
            "keydown MetaLeft \"Meta\" M", "keydown Escape \"Escape\"", "keyup ArrowUp \"ArrowUp\"",
            "keydown F3 \"F3\"", "keydown F13 \"F13\"", "keydown Semicolon \"ä\""
        ), decode("\u001b[97;1;97u\u001b[97;2:2;65u\u001b[97;5:3u\u001b[49:33;2;33u\u001b[57399u\u001b[57414;1:3u"
            + "\u001b[57447;2u\u001b[57444;9u\u001b[27u\u001b[1;1:3A\u001b[13~\u001b[57376u\u001b[59;1;228u", false));
    }

    /** With SGR-Pixels every SGR report is in pixels; X10 reports never are. */
    @Test
    void mouseAndPaste() {
        assertEquals(List.of(
            "mouse press left 2,1 px", "mouse release left 2,1 px", "mouse drag left 3,1 px",
            "mouse scroll null 0,0 px", "mouse release null 0,0", "paste hi\r", "mouse press left 13,22 px",
            "mouse move null 2,3"
        ), decode("\u001b[<4;3;2M\u001b[<0;3;2m\u001b[<32;4;2M\u001b[<65;1;1M\u001b[M#!!\u001b[200~hi\r\u001b[201~"
            + "\u001b[<0;14;23M\u001b[MC#$", true));
    }

    @Test
    void inputInPieces() {
        assertEquals("sequence", KeyDecoder.incomplete("\u001b"));
        assertEquals("sequence", KeyDecoder.incomplete("\u001b[13"));
        assertEquals("sequence", KeyDecoder.incomplete("\u001b[<0;3"));
        assertEquals("paste", KeyDecoder.incomplete("\u001b[200~hi"));
        assertNull(KeyDecoder.incomplete("\u001b[A"));
        assertNull(KeyDecoder.incomplete("a\u001b"));

        var batch = KeyDecoder.decodeComplete("a\u001b[A\u001b[13", false);
        assertEquals(List.of("keydown KeyA \"a\"", "keydown ArrowUp \"ArrowUp\""),
            batch.inputs().stream().map(KeyDecoderTest::keyOf).toList());
        assertEquals("\u001b[13", batch.rest());

        var first = KeyDecoder.decodeFirst("\u001b[Ab", false);
        assertEquals("keydown ArrowUp \"ArrowUp\"", keyOf(first.input()));
        assertEquals("b", first.rest());
        assertNull(KeyDecoder.decodeFirst("", false));
        assertEquals(List.of("keydown Escape \"Escape\""), decode("\u001b", false));
    }

    @Test
    void backToText() {
        assertEquals("a\u001b[A\u001b[1;5C\u0003",
            KeyDecoder.toLegacy("\u001b[97u\u001b[97;1:3u\u001b[1;1:1A\u001b[1;5:1C\u001b[99;5u"));
        assertEquals("x\u001b[<0;1;1M", KeyDecoder.toLegacy("x\u001b[<0;1;1M"));
        assertEquals("abhi", KeyDecoder.stripMouse("a\u001b[<0;1;1Mb\u001b[200~hi\u001b[201~"));
    }
}
