// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.terminal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.Random;
import java.util.function.IntBinaryOperator;

/**
 * How many bytes a framebuffer's pixels (#91) take on the wire, and how long packing them takes, for a computer screen
 * and the biggest monitor. Run with {@code CC_POLYGLOT_BENCHMARK=1}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class PixelSyncBenchmark {
    private static final int RUNS = 50;

    private record Display(String name, int columns, int rows) {
    }

    @Test
    void wire_size() {
        var random = new Random(1);
        for (var display : new Display[]{ new Display("computer 51x19", 51, 19), new Display("monitor 8x6 @0.5 164x81", 164, 81) }) {
            var width = display.columns() * 6;
            var height = display.rows() * 9;
            System.out.printf("%s: %d x %d pixels, %d bytes at 1 byte/pixel, %d packed%n",
                display.name(), width, height, width * height, (width * height + 1) / 2);
            measure("blank", width, height, (x, y) -> 0);
            measure("clock (shapes)", width, height, (x, y) -> clock(x, y, width, height));
            measure("dithered gradient", width, height, (x, y) -> dithered(x, y, width, height));
            measure("noise", width, height, (x, y) -> random.nextInt(16));
        }
    }

    private static void measure(String name, int width, int height, IntBinaryOperator pattern) {
        var pixels = new byte[width * height];
        for (var y = 0; y < height; y++) for (var x = 0; x < width; x++) pixels[y * width + x] = (byte) pattern.applyAsInt(x, y);
        var size = PixelCodec.encode(pixels).length;
        var start = System.nanoTime();
        for (var i = 0; i < RUNS; i++) PixelCodec.encode(pixels);
        var encode = (System.nanoTime() - start) / RUNS / 1000;
        System.out.printf("  %-18s %8d bytes per frame, %7.1f KB/s at 20 frames/s, encode %d us%n",
            name, size, size * 20 / 1000.0, encode);
    }

    private static int clock(int x, int y, int width, int height) {
        double cx = width / 2.0, cy = height / 2.0, radius = Math.min(width, height) * 0.4;
        var distance = Math.hypot(x - cx, y - cy);
        if (distance > radius + 2) return 0;
        if (distance > radius - 2) return 15;
        var angle = Math.atan2(y - cy, x - cx);
        if (distance < radius * 0.8 && Math.abs(Math.sin(angle - 1.0)) * distance < 2 && Math.cos(angle - 1.0) > 0) return 14;
        if (distance < radius * 0.6 && Math.abs(Math.sin(angle + 2.0)) * distance < 3 && Math.cos(angle + 2.0) > 0) return 1;
        return 8;
    }

    private static final int[][] BAYER = { { 0, 8, 2, 10 }, { 12, 4, 14, 6 }, { 3, 11, 1, 9 }, { 15, 7, 13, 5 } };

    private static int dithered(int x, int y, int width, int height) {
        var value = (x / (double) width + y / (double) height) / 2 * 15;
        var base = (int) value;
        return Math.min(15, base + ((value - base) * 16 > BAYER[y & 3][x & 3] ? 1 : 0));
    }
}
