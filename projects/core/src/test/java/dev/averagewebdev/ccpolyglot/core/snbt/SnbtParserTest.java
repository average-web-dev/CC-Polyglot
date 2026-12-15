// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.snbt;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The edges of {@link SnbtParser}; the language-level behaviour is in the stdio tests {@code snbt.ts} / {@code snbt.lua}. */
class SnbtParserTest {
    @Test
    void readsTypedValues() throws SnbtParser.SyntaxException {
        assertEquals(Map.of("a", 1L, "b", List.of(1.5, 2.0), "c", "x"), SnbtParser.parse("{a:1b,b:[1.5d,2d],c:x}"));
        assertEquals((double) 0.1f, SnbtParser.parse("0.1f"));
        assertEquals(Double.POSITIVE_INFINITY, SnbtParser.parse("1e999d"));
        assertEquals("2147483648", SnbtParser.parse("2147483648"));
        assertEquals(List.of(1L, -2L), SnbtParser.parse("[B;1b,-2b]"));
    }

    @Test
    void keepsTheOrderOfKeys() throws SnbtParser.SyntaxException {
        assertEquals(List.of("z", "a", "m"), List.copyOf(((Map<?, ?>) SnbtParser.parse("{z:1,a:2,m:3}")).keySet()));
    }

    @Test
    void failsWithAPosition() {
        var e = assertThrows(SnbtParser.SyntaxException.class, () -> SnbtParser.parse("[1, 2b]"));
        assertEquals("Can't insert byte into a list of int", e.getMessage());
        assertEquals(4, e.position());
    }

    @Test
    void limitsTheNesting() {
        var deep = "[".repeat(SnbtParser.MAX_DEPTH + 1);
        var e = assertThrows(SnbtParser.SyntaxException.class, () -> SnbtParser.parse(deep));
        assertEquals("Too deeply nested", e.getMessage());
        assertEquals(SnbtParser.MAX_DEPTH, e.position());
    }

    @Test
    void convertsPositionsToBytes() {
        assertEquals(5, SnbtParser.utf8Offset("\"ä\" x", 4));
        assertEquals(0, SnbtParser.utf8Offset("", 0));
    }
}
