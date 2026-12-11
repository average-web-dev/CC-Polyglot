// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * What the parser of {@link TerminalEmulator#writeOut} costs (#57 F): a 51×19 frame in several output patterns written
 * through a bare emulator, next to the same {@link Terminal} calls made directly. The difference is what parsing (and
 * the emulator's own bookkeeping) adds on top of the terminal. "split" writes the frame in 64-character pieces, as a
 * pipe hands it over, so sequences are cut between writes.
 * Run with {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*EmulatorParseBenchmark*' -PnoCoverage}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class EmulatorParseBenchmark {
    private static final int WIDTH = 51, HEIGHT = 19, CELLS = WIDTH * HEIGHT;
    private static final int WARMUP = 2000, FRAMES = 5000, CHUNK = 64;

    private static final String FG = "0123456789abcdef".repeat(4).substring(0, WIDTH);
    private static final String BG = "fedcba9876543210".repeat(4).substring(0, WIDTH);
    private static final String GLYPHS = "\u0080\u0081\u0082".repeat(WIDTH).substring(0, WIDTH);
    private static final String LINE = "The quick brown fox jumps over the lazy dog. 0123456".substring(0, WIDTH);

    private static String text() {
        var out = new StringBuilder("\u001b[H");
        for (var y = 0; y < HEIGHT; y++) out.append("\u001b[").append(y + 1).append(";1H").append(LINE);
        return out.toString();
    }

    private static String colourRuns() {
        var out = new StringBuilder("\u001b[H");
        for (var y = 0; y < HEIGHT; y++) {
            out.append("\u001b[").append(y + 1).append(";1H");
            for (var x = 0; x < WIDTH; x++) {
                out.append("\u001b[38;5;").append((x + y) % 16).append(";48;5;").append((x * 3 + y) % 16).append('m');
                out.append(LINE.charAt(x));
            }
        }
        return out.append("\u001b[0m").toString();
    }

    private static String perCell() {
        var out = new StringBuilder();
        for (var y = 0; y < HEIGHT; y++) {
            for (var x = 0; x < WIDTH; x++) {
                out.append("\u001b[").append(y + 1).append(';').append(x + 1).append('H');
                out.append("\u001b[4").append((x + y) % 8).append("m ");
            }
        }
        return out.toString();
    }

    private static String blitRows() {
        var out = new StringBuilder();
        for (var y = 0; y < HEIGHT; y++) {
            out.append("\u001b[").append(y + 1).append(";1H");
            out.append("\u001bPcc-blit;").append(FG).append(';').append(BG).append(';').append(GLYPHS).append("\u001b\\");
        }
        return out.toString();
    }

    private static List<String> split(String frame) {
        var out = new ArrayList<String>();
        for (var i = 0; i < frame.length(); i += CHUNK) out.add(frame.substring(i, Math.min(frame.length(), i + CHUNK)));
        return out;
    }

    /** The same frames as plain {@link Terminal} calls: what is left without a parser. */
    private static void directText(Terminal terminal) {
        for (var y = 0; y < HEIGHT; y++) {
            terminal.setCursorPos(0, y);
            terminal.write(LINE);
            terminal.setCursorPos(WIDTH, y);
        }
    }

    private static void directColourRuns(Terminal terminal) {
        for (var y = 0; y < HEIGHT; y++) {
            terminal.setCursorPos(0, y);
            for (var x = 0; x < WIDTH; x++) {
                terminal.setTextColour((x + y) % 16);
                terminal.setBackgroundColour((x * 3 + y) % 16);
                terminal.write(String.valueOf(LINE.charAt(x)));
                terminal.setCursorPos(x + 1, y);
            }
        }
    }

    private static void directPerCell(Terminal terminal) {
        for (var y = 0; y < HEIGHT; y++) {
            for (var x = 0; x < WIDTH; x++) {
                terminal.setCursorPos(x, y);
                terminal.setBackgroundColour((x + y) % 8);
                terminal.write(" ");
                terminal.setCursorPos(x + 1, y);
            }
        }
    }

    private static final ByteBuffer GLYPH_BYTES = ByteBuffer.wrap(GLYPHS.getBytes(StandardCharsets.ISO_8859_1));
    private static final ByteBuffer FG_BYTES = ByteBuffer.wrap(FG.getBytes(StandardCharsets.ISO_8859_1));
    private static final ByteBuffer BG_BYTES = ByteBuffer.wrap(BG.getBytes(StandardCharsets.ISO_8859_1));

    private static void directBlitRows(Terminal terminal) {
        for (var y = 0; y < HEIGHT; y++) {
            terminal.setCursorPos(0, y);
            terminal.blit(GLYPH_BYTES.duplicate(), FG_BYTES.duplicate(), BG_BYTES.duplicate());
            terminal.setCursorPos(WIDTH, y);
        }
    }

    private static double measure(Runnable frame) {
        for (var i = 0; i < WARMUP; i++) frame.run();
        var start = System.nanoTime();
        for (var i = 0; i < FRAMES; i++) frame.run();
        return (System.nanoTime() - start) / (double) FRAMES;
    }

    private static void compare(String name, String frame, Consumer<Terminal> direct) {
        for (var split : List.of(false, true)) {
            var writes = split ? split(frame) : List.of(frame);
            var emulator = new TerminalEmulator(new Terminal(WIDTH, HEIGHT, true));
            var parsed = measure(() -> writes.forEach(emulator::writeOut));
            var terminal = new Terminal(WIDTH, HEIGHT, true);
            var plain = measure(() -> direct.accept(terminal));
            System.out.printf("%-22s %4d writes  emulator %8.0f ns/frame  terminal %8.0f ns/frame  parser %5.1f ns/cell (%4.1f %%)%n",
                name + (split ? ", split" : ""), writes.size(), parsed, plain, (parsed - plain) / CELLS, 100 * (parsed - plain) / parsed);
        }
    }

    @Test
    void parse() {
        compare("text", text(), EmulatorParseBenchmark::directText);
        compare("colour runs", colourRuns(), EmulatorParseBenchmark::directColourRuns);
        compare("per cell", perCell(), EmulatorParseBenchmark::directPerCell);
        compare("blit rows", blitRows(), EmulatorParseBenchmark::directBlitRows);
    }
}
