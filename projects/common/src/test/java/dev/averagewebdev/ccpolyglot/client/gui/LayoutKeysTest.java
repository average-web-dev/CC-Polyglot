// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LayoutKeysTest {
    /** QWERTZ: the physical Y key is labelled Z and the other way round. */
    private static int qwertz(int key, int scanCode) {
        return switch (key) {
            case GLFW.GLFW_KEY_Y -> GLFW.GLFW_KEY_Z;
            case GLFW.GLFW_KEY_Z -> GLFW.GLFW_KEY_Y;
            default -> key;
        };
    }

    private final LayoutKeys keys = new LayoutKeys(LayoutKeysTest::qwertz);

    @Test
    void ctrlFollowsTheLayout() {
        assertEquals(GLFW.GLFW_KEY_Z, keys.press(GLFW.GLFW_KEY_Y, 0, GLFW.GLFW_MOD_CONTROL));
        assertEquals(GLFW.GLFW_KEY_Z, keys.release(GLFW.GLFW_KEY_Y));
    }

    @Test
    void altFollowsTheLayout() {
        assertEquals(GLFW.GLFW_KEY_Y, keys.press(GLFW.GLFW_KEY_Z, 0, GLFW.GLFW_MOD_ALT));
    }

    @Test
    void plainKeysStayPhysical() {
        assertEquals(GLFW.GLFW_KEY_Y, keys.press(GLFW.GLFW_KEY_Y, 0, 0));
        assertEquals(GLFW.GLFW_KEY_Z, keys.press(GLFW.GLFW_KEY_Z, 0, GLFW.GLFW_MOD_SHIFT));
    }

    @Test
    void releaseMatchesThePressAfterTheModifierWasLetGo() {
        keys.press(GLFW.GLFW_KEY_Y, 0, GLFW.GLFW_MOD_CONTROL);
        // A repeat without Ctrl, then the release: still the key the press was sent as.
        assertEquals(GLFW.GLFW_KEY_Z, keys.press(GLFW.GLFW_KEY_Y, 0, 0));
        assertEquals(GLFW.GLFW_KEY_Z, keys.release(GLFW.GLFW_KEY_Y));
        assertEquals(GLFW.GLFW_KEY_Y, keys.press(GLFW.GLFW_KEY_Y, 0, 0));
    }

    @Test
    void unknownReleasesStayAsTheyAre() {
        assertEquals(GLFW.GLFW_KEY_Y, keys.release(GLFW.GLFW_KEY_Y));
        keys.press(GLFW.GLFW_KEY_Y, 0, GLFW.GLFW_MOD_CONTROL);
        keys.clear();
        assertEquals(GLFW.GLFW_KEY_Y, keys.release(GLFW.GLFW_KEY_Y));
    }
}
