// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.input;

import dev.averagewebdev.ccpolyglot.core.computer.Computer;
import dev.averagewebdev.ccpolyglot.core.tty.InputEncoder;
import dev.averagewebdev.ccpolyglot.core.tty.Screen;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * A {@link ComputerInput} for a computer: keys, typed characters, pasted text and the mouse go to the visible console
 * of its {@link Screen} only (programs read them from its TTY, as on Linux: pasted text as typed, or bracketed if the
 * program asked for it; mouse reports only if it asked for the mouse).
 */
public final class EventComputerInput implements ComputerInput {
    private final Screen screen;

    public EventComputerInput(Computer computer) {
        this(computer, false);
    }

    /**
     * @param computer         The computer.
     * @param layoutFromClient Whether the input comes from a client that marks the characters its keyboard layout
     *                         composed as text: then the right Alt key is a plain Alt, not AltGr (see
     *                         {@link Screen#setLayoutFromClient(boolean)}).
     */
    public EventComputerInput(Computer computer, boolean layoutFromClient) {
        screen = computer.getScreen();
        if (layoutFromClient) screen.setLayoutFromClient(true);
    }

    @Override
    public void keyDown(int key, boolean repeat) {
        screen.keyDown(key, repeat);
    }

    @Override
    public void keyUp(int key) {
        screen.keyUp(key);
    }

    @Override
    public void charTyped(byte chr, boolean text) {
        screen.charTyped((char) (chr & 0xFF), text);
    }

    @Override
    public void paste(ByteBuffer contents) {
        screen.paste(StandardCharsets.ISO_8859_1.decode(contents.duplicate()).toString());
    }

    @Override
    public void mouseClick(int button, int x, int y) {
        screen.mouse(InputEncoder.Mouse.PRESS, button, x, y);
    }

    @Override
    public void mouseUp(int button, int x, int y) {
        screen.mouse(InputEncoder.Mouse.RELEASE, button, x, y);
    }

    @Override
    public void mouseDrag(int button, int x, int y) {
        screen.mouse(InputEncoder.Mouse.DRAG, button, x, y);
    }

    @Override
    public void mouseMove(int x, int y) {
        screen.mouse(InputEncoder.Mouse.MOVE, 0, x, y);
    }

    @Override
    public void mouseScroll(int direction, int x, int y) {
        screen.mouse(InputEncoder.Mouse.SCROLL, direction, x, y);
    }
}
