// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsNumberTest {
    @Test
    void parsesAsNumberDoes() {
        assertEquals(3, JsNumber.parse(" 3 "));
        assertEquals(-1.5, JsNumber.parse("-1.5"));
        assertEquals(0.5, JsNumber.parse(".5"));
        assertEquals(1, JsNumber.parse("1."));
        assertEquals(1e5, JsNumber.parse("1e5"));
        assertEquals(255, JsNumber.parse("0xff"));
        assertEquals(5, JsNumber.parse("0b101"));
        assertEquals(8, JsNumber.parse("0o10"));
        assertEquals(Double.NEGATIVE_INFINITY, JsNumber.parse("-Infinity"));
        assertEquals(0, JsNumber.parse("  "));
        for (var text : new String[]{ "x", "1x", "-0x1", "1d", "NaN", "1_0", "--1", "0x", "infinity" }) {
            assertTrue(Double.isNaN(JsNumber.parse(text)), text);
        }
    }

    @Test
    void printsAsStringDoes() {
        assertEquals("1", JsNumber.toString(1.0));
        assertEquals("-2.5", JsNumber.toString(-2.5));
        assertEquals("0.001", JsNumber.toString(0.001));
        assertEquals("1e-7", JsNumber.toString(1e-7));
        assertEquals("123456789012345680000", JsNumber.toString(123456789012345680000.0));
        assertEquals("1e+21", JsNumber.toString(1e21));
        assertEquals("1.5e+300", JsNumber.toString(1.5e300));
        assertEquals("0.1", JsNumber.toString(0.1));
        assertEquals("0", JsNumber.toString(-0.0));
        assertEquals("Infinity", JsNumber.toString(Double.POSITIVE_INFINITY));
    }
}
