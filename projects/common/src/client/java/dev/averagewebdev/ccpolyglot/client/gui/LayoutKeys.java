// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntBinaryOperator;

/**
 * Which key the computer gets for a key the player pressed.
 * <p>
 * GLFW reports the physical key. With Ctrl or Alt held the computer gets the key of the keyboard layout instead, so a
 * shortcut follows the key's label: on QWERTZ the key labelled Z is Ctrl+Z (SIGTSTP), not Ctrl+Y. Other keys stay
 * physical. The key a press was sent as is remembered, so its release is sent as the same key, also when the modifier
 * was let go first.
 */
public final class LayoutKeys {
    private static final int LAYOUT_MODIFIERS = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT;

    private final IntBinaryOperator toLayout;
    private final Int2IntOpenHashMap held = new Int2IntOpenHashMap();

    /**
     * @param toLayout Maps a physical key and its scan code to the layout's key ({@link KeyConverter#physicalToActual}).
     */
    public LayoutKeys(IntBinaryOperator toLayout) {
        this.toLayout = toLayout;
    }

    public LayoutKeys() {
        this(KeyConverter::physicalToActual);
    }

    /**
     * A key was pressed (or repeats).
     *
     * @param key       The physical key.
     * @param scanCode  Its scan code.
     * @param modifiers The GLFW modifier bits held.
     * @return The key to send to the computer.
     */
    public int press(int key, int scanCode, int modifiers) {
        if (key < 0) return key;
        if (held.containsKey(key)) return held.get(key);

        var sent = (modifiers & LAYOUT_MODIFIERS) != 0 ? toLayout.applyAsInt(key, scanCode) : key;
        held.put(key, sent);
        return sent;
    }

    /**
     * A key was released.
     *
     * @param key The physical key.
     * @return The key its press was sent as (the key itself if it was not pressed through this).
     */
    public int release(int key) {
        return held.containsKey(key) ? held.remove(key) : key;
    }

    /** Forget every held key (the screen lost the keyboard; its keys are released elsewhere). */
    public void clear() {
        held.clear();
    }
}
