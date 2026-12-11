// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The cost of drawing through a TTY (#57): nanoseconds per cell for a full 51×19 frame written in the patterns of
 * {@code image.drawImage} (one blit per row) and a naive program (cursor + colour + one character per cell), each as
 * many writes and as the one write of a corked stream, through a visible {@link Screen} console and through a bare
 * {@link TerminalEmulator}. A frame ends with a server tick.
 * Run with {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*ScreenDrawBenchmark*' -PnoCoverage}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class ScreenDrawBenchmark {
    private static final int WIDTH = 51, HEIGHT = 19, CELLS = WIDTH * HEIGHT;
    private static final int WARMUP = 300, FRAMES = 1000;

    private static List<String> blitRows() {
        var writes = new ArrayList<String>();
        var text = "\u0080\u0081\u0082".repeat(WIDTH).substring(0, WIDTH);
        var fg = "0123456789abcdef".repeat(4).substring(0, WIDTH);
        var bg = "fedcba9876543210".repeat(4).substring(0, WIDTH);
        for (var y = 0; y < HEIGHT; y++) {
            writes.add("\u001b[" + (y + 1) + ";1H");
            writes.add("\u001bPcc-blit;" + fg + ";" + bg + ";" + text + "\u001b\\");
        }
        return writes;
    }

    private static List<String> perCell() {
        var writes = new ArrayList<String>();
        for (var y = 0; y < HEIGHT; y++) {
            for (var x = 0; x < WIDTH; x++) {
                writes.add("\u001b[" + (y + 1) + ";" + (x + 1) + "H");
                writes.add("\u001b[4" + ((x + y) % 8) + "m ");
            }
        }
        return writes;
    }

    private static void measure(String name, List<String> frame, Consumer<String> write, Runnable tick) {
        for (var i = 0; i < WARMUP; i++) {
            frame.forEach(write);
            tick.run();
        }
        var start = System.nanoTime();
        for (var i = 0; i < FRAMES; i++) {
            frame.forEach(write);
            tick.run();
        }
        var nanos = (System.nanoTime() - start) / (double) FRAMES;
        System.out.printf("%-36s %6d writes  %10.0f ns/frame  %8.1f ns/cell%n", name, frame.size(), nanos, nanos / CELLS);
    }

    @Test
    void draw() {
        for (var pattern : List.of("blit rows", "blit rows corked", "per cell", "per cell corked")) {
            var frame = pattern.startsWith("blit rows") ? blitRows() : perCell();
            // What a corked stream sends: the frame as one write.
            if (pattern.endsWith("corked")) frame = List.of(String.join("", frame));

            var screen = new Screen(new Terminal(WIDTH, HEIGHT, true), 1, 0);
            screen.activate();
            var console = screen.consoles().get(0).tty().stdout();
            measure("screen console, " + pattern, frame, console::write, screen::tick);

            var emulator = new TerminalEmulator(new Terminal(WIDTH, HEIGHT, true));
            measure("bare emulator, " + pattern, frame, emulator::writeOut, () -> { });
        }
    }
}
