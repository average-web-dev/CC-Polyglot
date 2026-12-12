// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.config.MacOptionAsAlt;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

/**
 * Tells a character the keyboard layout composed from one a shortcut typed.
 * <p>
 * Only the client knows the layout. With Ctrl or Alt held, a character that differs from what its key types without
 * modifiers was composed by the layout (AltGr+Q = {@code @} on German keyboards, macOS Option+L = {@code @}, Windows
 * Ctrl+Alt as AltGr): it is text, the modifiers are no shortcut. The same character (Alt+B = {@code b}) is a shortcut.
 * Letters are compared without case, so Alt+Shift+B stays a shortcut. Ctrl and Alt count when GLFW reports them as
 * modifiers or their keys are held: on Linux AltGr arrives as the right Alt key, but not as a modifier.
 * <p>
 * macOS composes a character from every Option+key, so there the rule alone would leave no Alt shortcuts. The Option
 * keys set as Alt ({@link MacOptionAsAlt}, as terminals do) type the key's own character instead, as a shortcut.
 */
public final class ComposedChars {
    private static final int SHORTCUT_MODIFIERS = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT;

    /** What a key types without modifiers in the current layout ({@link GLFW#glfwGetKeyName}), or {@code null}. */
    @FunctionalInterface
    public interface KeyNames {
        @Nullable String name(int key, int scanCode);
    }

    /** A character to type, and whether it is text (see {@link #isText(int, int)}). */
    public record Typed(int codepoint, boolean text) {
    }

    private final KeyNames keyNames;
    private final boolean macOS;
    private final Supplier<MacOptionAsAlt> optionAsAlt;
    private @Nullable String lastKeyName;
    private final IntSet shortcutKeysDown = new IntOpenHashSet(4);

    /**
     * @param keyNames    What a key types without modifiers.
     * @param macOS       Whether the client runs on macOS, where the Option keys may be Alt.
     * @param optionAsAlt Which Option keys are Alt (read for every character, so a config change applies at once).
     */
    public ComposedChars(KeyNames keyNames, boolean macOS, Supplier<MacOptionAsAlt> optionAsAlt) {
        this.keyNames = keyNames;
        this.macOS = macOS;
        this.optionAsAlt = optionAsAlt;
    }

    public ComposedChars() {
        this(GLFW::glfwGetKeyName, Util.getPlatform() == Util.OS.OSX, () -> Config.macosOptionAsAlt);
    }

    /**
     * A key was pressed (or repeats); the next character comes from it.
     *
     * @param key      The physical key.
     * @param scanCode Its scan code.
     */
    public void pressed(int key, int scanCode) {
        if (isShortcutKey(key)) shortcutKeysDown.add(key);
        lastKeyName = key < 0 ? null : keyNames.name(key, scanCode);
    }

    /**
     * A key was released.
     *
     * @param key The physical key.
     */
    public void released(int key) {
        shortcutKeysDown.remove(key);
    }

    private static boolean isShortcutKey(int key) {
        return key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL
            || key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT;
    }

    /**
     * What to type for a character the player typed.
     *
     * @param codepoint The character.
     * @param modifiers The GLFW modifier bits held while it was typed.
     * @return The character to type, and whether it is text.
     */
    public Typed typed(int codepoint, int modifiers) {
        if (optionIsAlt()) {
            // The key's own character instead of the one macOS composed; a key without one keeps the composed one.
            var name = singleCodepoint(lastKeyName);
            if (name < 0) return new Typed(codepoint, false);
            return new Typed((modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? Character.toUpperCase(name) : name, false);
        }
        return new Typed(codepoint, isText(codepoint, modifiers));
    }

    /** Whether an Option key that is set as Alt is held on macOS. */
    private boolean optionIsAlt() {
        if (!macOS) return false;
        var left = shortcutKeysDown.contains(GLFW.GLFW_KEY_LEFT_ALT);
        var right = shortcutKeysDown.contains(GLFW.GLFW_KEY_RIGHT_ALT);
        return switch (optionAsAlt.get()) {
            case NONE -> false;
            case LEFT -> left;
            case RIGHT -> right;
            case BOTH -> left || right;
        };
    }

    private static int singleCodepoint(@Nullable String name) {
        if (name == null || name.isEmpty() || name.codePointCount(0, name.length()) != 1) return -1;
        return name.codePointAt(0);
    }

    /**
     * Whether a typed character is text the layout composed.
     *
     * @param codepoint The character.
     * @param modifiers The GLFW modifier bits held while it was typed.
     * @return Whether the character is text, not a shortcut. Without Ctrl or Alt there is nothing to tell apart: false.
     */
    public boolean isText(int codepoint, int modifiers) {
        if ((modifiers & SHORTCUT_MODIFIERS) == 0 && shortcutKeysDown.isEmpty()) return false;
        // A key without a name (one GLFW does not know in this layout) cannot be compared: a shortcut, as before.
        var name = singleCodepoint(lastKeyName);
        if (name < 0) return false;
        return Character.toLowerCase(codepoint) != Character.toLowerCase(name);
    }

    /** Forget the held keys (the screen lost the keyboard). */
    public void clear() {
        lastKeyName = null;
        shortcutKeysDown.clear();
    }
}
