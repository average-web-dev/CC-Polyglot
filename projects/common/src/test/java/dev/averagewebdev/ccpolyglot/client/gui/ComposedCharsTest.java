// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.shared.config.MacOptionAsAlt;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComposedCharsTest {
    /** What a key types without modifiers: letters in lower case, digits, nothing for other keys. */
    private static @Nullable String keyName(int key, int scanCode) {
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) return String.valueOf((char) (key - GLFW.GLFW_KEY_A + 'a'));
        if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) return String.valueOf((char) key);
        return null;
    }

    private final ComposedChars chars = new ComposedChars(ComposedCharsTest::keyName, false, () -> MacOptionAsAlt.BOTH);
    private MacOptionAsAlt optionAsAlt = MacOptionAsAlt.NONE;
    private final ComposedChars mac = new ComposedChars(ComposedCharsTest::keyName, true, () -> optionAsAlt);

    private ComposedChars.Typed typeOnMac(int optionKey, int key, int codepoint, int modifiers) {
        mac.pressed(optionKey, 0);
        mac.pressed(key, 0);
        var typed = mac.typed(codepoint, GLFW.GLFW_MOD_ALT | modifiers);
        mac.released(key);
        mac.released(optionKey);
        return typed;
    }

    @Test
    void macOptionTypesCharactersByDefault() {
        assertEquals(new ComposedChars.Typed('@', true), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_L, '@', 0));
        assertEquals(new ComposedChars.Typed('∫', true), typeOnMac(GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_KEY_B, '∫', 0));
    }

    @Test
    void macOptionAsAltTypesTheKeysCharacter() {
        optionAsAlt = MacOptionAsAlt.LEFT;
        assertEquals(new ComposedChars.Typed('b', false), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_B, '∫', 0), "Alt+B");
        assertEquals(new ComposedChars.Typed('B', false), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_B, 'ı', GLFW.GLFW_MOD_SHIFT), "Alt+Shift+B");
        assertEquals(new ComposedChars.Typed('5', false), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_5, '[', 0), "Alt+5 switches consoles");
        assertEquals(new ComposedChars.Typed('@', true), typeOnMac(GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_KEY_L, '@', 0), "the right Option still types");

        optionAsAlt = MacOptionAsAlt.RIGHT;
        assertEquals(new ComposedChars.Typed('@', true), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_L, '@', 0));
        assertEquals(new ComposedChars.Typed('l', false), typeOnMac(GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_KEY_L, '@', 0));

        optionAsAlt = MacOptionAsAlt.BOTH;
        assertEquals(new ComposedChars.Typed('l', false), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_L, '@', 0));
        assertEquals(new ComposedChars.Typed('l', false), typeOnMac(GLFW.GLFW_KEY_RIGHT_ALT, GLFW.GLFW_KEY_L, '@', 0));
        // A key without a character of its own keeps the one macOS typed.
        assertEquals(new ComposedChars.Typed('x', false), typeOnMac(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_KP_1, 'x', 0));
    }

    @Test
    void optionAsAltOnlyOnMac() {
        chars.pressed(GLFW.GLFW_KEY_LEFT_ALT, 0);
        chars.pressed(GLFW.GLFW_KEY_Q, 0);
        assertEquals(new ComposedChars.Typed('@', true), chars.typed('@', GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_CONTROL), "Windows AltGr");
    }

    @Test
    void altGrOnWindowsIsText() {
        chars.pressed(GLFW.GLFW_KEY_Q, 0);
        assertTrue(chars.isText('@', GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT), "German AltGr+Q");
    }

    @Test
    void altGrOnLinuxIsText() {
        // X11 reports AltGr as the right Alt key, but not as a modifier.
        chars.pressed(GLFW.GLFW_KEY_RIGHT_ALT, 0);
        chars.pressed(GLFW.GLFW_KEY_Q, 0);
        assertTrue(chars.isText('@', 0), "German AltGr+Q");
        chars.released(GLFW.GLFW_KEY_Q);
        chars.released(GLFW.GLFW_KEY_RIGHT_ALT);
        chars.pressed(GLFW.GLFW_KEY_Q, 0);
        assertFalse(chars.isText('q', 0));
    }

    @Test
    void optionOnMacIsText() {
        chars.pressed(GLFW.GLFW_KEY_L, 0);
        assertTrue(chars.isText('@', GLFW.GLFW_MOD_ALT), "German Option+L");
        chars.pressed(GLFW.GLFW_KEY_7, 0);
        assertTrue(chars.isText('\\', GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SHIFT), "German Option+Shift+7");
    }

    @Test
    void theKeysOwnCharacterIsAShortcut() {
        chars.pressed(GLFW.GLFW_KEY_B, 0);
        assertFalse(chars.isText('b', GLFW.GLFW_MOD_ALT), "US Alt+B");
        assertFalse(chars.isText('B', GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SHIFT), "Alt+Shift+B");
        chars.pressed(GLFW.GLFW_KEY_5, 0);
        assertFalse(chars.isText('5', GLFW.GLFW_MOD_ALT), "Alt+5 switches consoles");
    }

    @Test
    void withoutCtrlOrAltNothingIsText() {
        chars.pressed(GLFW.GLFW_KEY_7, 0);
        assertFalse(chars.isText('/', GLFW.GLFW_MOD_SHIFT), "German Shift+7");
        assertFalse(chars.isText('{', 0), "no Ctrl or Alt reported");
    }

    @Test
    void keysWithoutANameAreShortcuts() {
        chars.pressed(GLFW.GLFW_KEY_KP_1, 0);
        assertFalse(chars.isText('x', GLFW.GLFW_MOD_ALT));
        chars.pressed(GLFW.GLFW_KEY_Q, 0);
        chars.clear();
        assertFalse(chars.isText('@', GLFW.GLFW_MOD_ALT), "nothing pressed since the screen lost the keyboard");
    }
}
