// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.input;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.util.StringUtil;

import java.nio.ByteBuffer;

/**
 * Input events that can be performed on a computer. Mouse positions are pixels of the terminal ({@link
 * Terminal#CELL_WIDTH} × {@link Terminal#CELL_HEIGHT} per cell), starting at 0; programs get cells or pixels, as
 * they asked.
 *
 * @see EventComputerInput
 * @see UserComputerInput
 */
public interface ComputerInput {
    /**
     * Queue a {@code key} event.
     *
     * @param key    The key that was pressed.
     * @param repeat Whether this is a repeat input.
     */
    void keyDown(int key, boolean repeat);

    /**
     * Queue a {@code key_up} event.
     *
     * @param key The key that was released.
     */
    void keyUp(int key);

    /**
     * Type a character on the computer, as a key typed it (Ctrl and Alt apply to it).
     *
     * @param chr The character to type.
     * @see StringUtil#isTypableChar(byte)
     */
    default void charTyped(byte chr) {
        charTyped(chr, false);
    }

    /**
     * Type a character on the computer.
     *
     * @param chr  The character to type.
     * @param text Whether the keyboard layout composed it (AltGr+Q, macOS Option+L = {@code @}): it differs from what
     *             its key types without modifiers, so Ctrl and Alt held for it are no shortcut. Only a client knows the
     *             layout; without one, the right Alt key counts as AltGr.
     * @see StringUtil#isTypableChar(byte)
     */
    void charTyped(byte chr, boolean text);

    /**
     * Paste a string.
     *
     * @param contents The string to paste.
     * @see StringUtil#getClipboardString(String)
     */
    void paste(ByteBuffer contents);

    /**
     * A mouse button was pressed (sent to the TTY if a program asked for the mouse).
     *
     * @param button The mouse button that was pressed, between 1 and 3 (inclusive).
     * @param x      The x coordinate of the mouse in pixels of the terminal, starting at 0 (see
     *               {@link Terminal#CELL_WIDTH}).
     * @param y      The y coordinate of the mouse in pixels, starting at 0 (see {@link Terminal#CELL_HEIGHT}).
     */
    void mouseClick(int button, int x, int y);

    /**
     * A mouse button was released.
     *
     * @param button The mouse button that was released, between 1 and 3 (inclusive).
     * @param x      The x coordinate of the mouse in pixels of the terminal, starting at 0 (see
     *               {@link Terminal#CELL_WIDTH}).
     * @param y      The y coordinate of the mouse in pixels, starting at 0 (see {@link Terminal#CELL_HEIGHT}).
     */
    void mouseUp(int button, int x, int y);

    /**
     * The mouse moved while a button was held.
     *
     * @param button The mouse button that is being pressed, between 1 and 3 (inclusive).
     * @param x      The x coordinate of the mouse in pixels of the terminal, starting at 0 (see
     *               {@link Terminal#CELL_WIDTH}).
     * @param y      The y coordinate of the mouse in pixels, starting at 0 (see {@link Terminal#CELL_HEIGHT}).
     */
    void mouseDrag(int button, int x, int y);

    /**
     * The mouse moved without a button held (sent to the TTY only if a program asked for every motion, mode 1003).
     *
     * @param x The x coordinate of the mouse in pixels of the terminal, starting at 0 (see {@link Terminal#CELL_WIDTH}).
     * @param y The y coordinate of the mouse in pixels, starting at 0 (see {@link Terminal#CELL_HEIGHT}).
     */
    void mouseMove(int x, int y);

    /**
     * The mouse wheel turned.
     *
     * @param direction The direction of the scroll, where negative values are up and positive ones are down.
     * @param x         The x coordinate of the mouse in pixels, starting at 0.
     * @param y         The y coordinate of the mouse in pixels, starting at 0.
     */
    void mouseScroll(int direction, int x, int y);
}
