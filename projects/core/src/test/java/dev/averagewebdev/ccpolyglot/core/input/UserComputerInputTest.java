// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.input;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class UserComputerInputTest {
    private final List<String> events = new ArrayList<>();
    private final UserComputerInput input = new UserComputerInput(new Recorder(), true, 2, 2);

    @Test
    void move_without_a_button_only_to_another_pixel() {
        input.mouseMove(3, 4);
        input.mouseMove(3, 4);
        input.mouseMove(4, 4);
        input.mouseMove(100, -5);
        input.mouseMove(100, -5);
        assertEquals(List.of("move 3 4", "move 4 4", "move 11 0"), events, "clamped to the 12 × 18 pixels");
    }

    @Test
    void move_with_a_button_held_drags() {
        input.mouseClick(1, 0, 0);
        input.mouseMove(1, 0);
        input.mouseUp(1, 1, 0);
        input.mouseMove(2, 0);
        assertEquals(List.of("click 1 0 0", "drag 1 1 0", "up 1 1 0", "move 2 0"), events);
    }

    @Test
    void text_is_passed_on() {
        input.codepointTyped('@', true);
        input.codepointTyped('b', false);
        input.codepointTyped('b');
        input.codepointTyped(0x1F600, true);
        assertEquals(List.of("text @", "char b", "char b"), events, "a character the terminal lacks is dropped");
    }

    @Test
    void no_mouse_without_mouse_support() {
        var plain = new UserComputerInput(new Recorder(), false, 2, 2);
        plain.mouseMove(3, 4);
        assertEquals(List.of(), events);
    }

    private final class Recorder implements ComputerInput {
        @Override
        public void keyDown(int key, boolean repeat) {
        }

        @Override
        public void keyUp(int key) {
        }

        @Override
        public void charTyped(byte chr, boolean text) {
            events.add((text ? "text " : "char ") + (char) (chr & 0xFF));
        }

        @Override
        public void paste(ByteBuffer contents) {
        }

        @Override
        public void mouseClick(int button, int x, int y) {
            events.add("click " + button + " " + x + " " + y);
        }

        @Override
        public void mouseUp(int button, int x, int y) {
            events.add("up " + button + " " + x + " " + y);
        }

        @Override
        public void mouseDrag(int button, int x, int y) {
            events.add("drag " + button + " " + x + " " + y);
        }

        @Override
        public void mouseMove(int x, int y) {
            events.add("move " + x + " " + y);
        }

        @Override
        public void mouseScroll(int direction, int x, int y) {
        }
    }
}
