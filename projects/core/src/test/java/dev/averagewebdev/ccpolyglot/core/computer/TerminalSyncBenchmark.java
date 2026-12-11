// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.input.EventComputerInput;
import dev.averagewebdev.ccpolyglot.core.terminal.Palette;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.util.Colour;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.zip.Deflater;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;

/**
 * How many bytes per second the terminal sync (#57 E) sends to a client while real programs run, and what deltas of
 * the changed rows would send instead. Today a tick in which the display changed sends the whole
 * {@code TerminalState}: every cell's character and colours, the palette, and the framebuffer's pixels packed and
 * deflated ({@code PixelCodec}). The encodings are copied here from {@code :common} (which this project cannot see);
 * they must match {@code TerminalState}, {@code NetworkedTerminal.write} and {@code PixelCodec.encode}.
 * <p>
 * "z" is Minecraft's packet compression on a dedicated server: zlib at the default level, packets of 256 bytes and
 * more. Run with {@code CC_POLYGLOT_BENCHMARK=1}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class TerminalSyncBenchmark {
    private static final int TICKS_PER_SECOND = 20;
    private static final int COMPRESSION_THRESHOLD = 256;

    @Test
    void shell_typing() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.measure("shell: typing commands", () -> {
                for (var i = 0; i < 3; i++) {
                    h.typeSlowly("echo hello world " + i);
                    h.key(KEY_ENTER);
                    h.ticks(10);
                }
            });
        }
    }

    @Test
    void shell_ls() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.measure("shell: ls -l /rom/lib, 3 times", () -> {
                for (var i = 0; i < 3; i++) {
                    h.typeSlowly("ls -l /rom/lib");
                    h.key(KEY_ENTER);
                    h.ticks(30);
                }
            });
        }
    }

    @Test
    void vi() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("vi /work.ts");
            h.waitFor("vi", x -> x.text(0).contains("SPDX"));
            h.ticks(10);
            h.measure("vi: hold j (20/s) 4 s", () -> h.repeat(4 * TICKS_PER_SECOND, () -> h.type("j")));
            h.measure("vi: Ctrl+F every 0.5 s, 5 s", () -> h.repeat(10, () -> {
                h.ctrl(KEY_A + 'F' - 'A');
                h.ticks(9);
            }));
            h.measure("vi: insert, typing a line 3 times", () -> {
                h.type("o");
                for (var i = 0; i < 3; i++) {
                    h.typeSlowly("let value = compute(" + i + ", 'text');");
                    h.key(KEY_ENTER);
                }
                h.key(KEY_ESCAPE);
                h.ticks(5);
            });
        }
    }

    @Test
    void less_man() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("man bash");
            h.waitFor("man", x -> x.screen().contains("bash"));
            h.ticks(20);
            h.measure("man bash: j (20/s) 4 s", () -> h.repeat(4 * TICKS_PER_SECOND, () -> h.type("j")));
            h.measure("man bash: Space every 0.5 s, 5 s", () -> h.repeat(10, () -> {
                h.type(" ");
                h.ticks(9);
            }));
        }
    }

    @Test
    void edit() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("edit /work.ts");
            h.waitFor("edit", x -> x.text(0).contains("SPDX"));
            h.ticks(10);
            h.measure("edit: hold Down (20/s) 4 s", () -> h.repeat(4 * TICKS_PER_SECOND, () -> h.key(KEY_DOWN)));
            h.measure("edit: typing a line 3 times", () -> {
                for (var i = 0; i < 3; i++) {
                    h.typeSlowly("let value = compute(" + i + ", 'text');");
                    h.key(KEY_ENTER);
                }
                h.ticks(5);
            });
        }
    }

    @Test
    void worm() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("worm");
            h.waitFor("worm", x -> x.screen().contains("arrow key"));
            h.ticks(5);
            int[] turns = { KEY_RIGHT, KEY_DOWN, KEY_LEFT, KEY_UP };
            h.measure("worm: playing 15 s, a turn every second", () -> {
                for (var i = 0; i < 15; i++) {
                    h.key(turns[i % turns.length]);
                    h.ticks(TICKS_PER_SECOND);
                }
            });
        }
    }

    @Test
    void falling() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("falling");
            h.waitFor("falling", x -> x.screen().contains("score"));
            h.key(KEY_ENTER);
            h.ticks(5);
            h.measure("falling: playing 15 s, a move every 0.25 s", () -> {
                for (var i = 0; i < 60; i++) {
                    h.key(i % 8 < 4 ? KEY_LEFT : KEY_RIGHT);
                    if (i % 12 == 11) h.key(KEY_UP);
                    h.ticks(TICKS_PER_SECOND / 4);
                }
            });
        }
    }

    @Test
    void paint() {
        try (var h = new Sync(files(), 51, 19)) {
            h.waitForPrompt();
            h.enter("paint /picture.nfp");
            h.waitFor("paint", x -> x.text(0).contains("colour"));
            h.ticks(5);
            h.measure("paint: drawing with the mouse 5 s (a cell per tick)", () -> {
                for (var stroke = 0; stroke < 4; stroke++) {
                    var y = 3 + stroke * 3;
                    h.mouseDown(1, 2, y);
                    h.tick();
                    for (var x = 3; x < 27; x++) {
                        h.mouseDrag(1, x, y + (x / 4) % 2);
                        h.tick();
                    }
                    h.mouseUp(1, 27, y);
                    h.tick();
                }
            });
        }
    }

    /** {@code clock} on the biggest monitor (8 × 6 blocks) at text scale 0.5: 164 × 81 cells, 984 × 729 pixels. */
    @Test
    void clock_on_the_biggest_monitor() {
        try (var h = new Sync(files(), 164, 81)) {
            h.waitForPrompt();
            h.enter("clock");
            h.waitFor("the clock's face", x -> x.pixels() != null);
            h.ticks(5);
            h.measure("clock 164x81 (984x729 px): 15 s", () -> h.ticks(15 * TICKS_PER_SECOND));
        }
    }

    private static MemoryMount files() {
        try {
            return new MemoryMount().addFile("work.ts", Files.readString(Path.of("src/ts/rom/lib/term.ts")));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the display showed when it was sent. */
    private record Frame(
        int width, int height, String[] text, String[] fg, String[] bg, int cursorX, int cursorY, boolean blink,
        int mouse, int cursorFg, int cursorBg, byte[] palette, byte @Nullable [] pixels
    ) {
        static Frame of(Terminal t) {
            synchronized (t) {
                int w = t.getWidth(), h = t.getHeight();
                var text = new String[h];
                var fg = new String[h];
                var bg = new String[h];
                for (var y = 0; y < h; y++) {
                    text[y] = t.getLine(y).toString();
                    fg[y] = t.getTextColourLine(y).toString();
                    bg[y] = t.getBackgroundColourLine(y).toString();
                }
                var palette = new byte[Palette.PALETTE_SIZE * 3];
                var i = 0;
                for (var c = 0; c < Palette.PALETTE_SIZE; c++) {
                    for (var channel : t.getPalette().getColour(c)) palette[i++] = (byte) ((int) (channel * 0xFF) & 0xFF);
                }
                var pixels = t.getPixels();
                return new Frame(w, h, text, fg, bg, t.getCursorX(), t.getCursorY(), t.getCursorBlink(),
                    (t.getMouseReporting() ? 1 : 0) | (t.getMouseMotion() ? 2 : 0), t.getTextColour(), t.getBackgroundColour(),
                    palette, pixels == null ? null : pixels.clone());
            }
        }

        boolean rowChanged(Frame previous, int y) {
            return !text[y].equals(previous.text[y]) || !fg[y].equals(previous.fg[y]) || !bg[y].equals(previous.bg[y]);
        }

        boolean sameAs(Frame other) {
            if (width != other.width || height != other.height || cursorX != other.cursorX || cursorY != other.cursorY
                || blink != other.blink || mouse != other.mouse || cursorFg != other.cursorFg || cursorBg != other.cursorBg
                || !Arrays.equals(palette, other.palette) || !Arrays.equals(pixels, other.pixels)) {
                return false;
            }
            for (var y = 0; y < height; y++) if (rowChanged(other, y)) return false;
            return true;
        }
    }

    /** Bytes sent by one way of syncing, raw and with Minecraft's compression. */
    private static final class Cost {
        long raw, compressed, maxRaw;

        void add(byte[] message) {
            raw += message.length;
            maxRaw = Math.max(maxRaw, message.length);
            compressed += minecraftCompressed(message);
        }
    }

    /** The encodings compared for one scenario. */
    private static final class Costs {
        int frames, unchanged, rowsChanged, pixelFrames;
        final Cost full = new Cost(), withHiddenText = new Cost(), rows = new Cost(), spans = new Cost(), scrolled = new Cost(),
            pixelFull = new Cost(), pixelRows = new Cost(), pixelRowsDeflated = new Cost(), pixelRect = new Cost(),
            pixelRectDeflated = new Cost();

        void add(@Nullable Frame previous, Frame frame) {
            frames++;
            if (previous != null && frame.sameAs(previous)) unchanged++;
            full.add(fullState(frame));
            withHiddenText.add(fullState(frame, true, true));
            var delta = previous == null || previous.width != frame.width || previous.height != frame.height ? null : previous;
            rows.add(rowDelta(delta, frame, false));
            spans.add(rowDelta(delta, frame, true));
            scrolled.add(scrollDelta(delta, frame));
            if (delta != null) for (var y = 0; y < frame.height; y++) if (frame.rowChanged(delta, y)) rowsChanged++;

            if (frame.pixels != null) {
                pixelFrames++;
                var pw = frame.width * Terminal.CELL_WIDTH;
                var whole = pixelsFull(frame.pixels);
                pixelFull.add(whole);
                var before = delta == null ? null : delta.pixels;
                if (before == null) {
                    pixelRows.add(whole);
                    pixelRowsDeflated.add(whole);
                    pixelRect.add(whole);
                    pixelRectDeflated.add(whole);
                } else {
                    pixelRows.add(pixelRowDelta(before, frame.pixels, pw, false));
                    pixelRowsDeflated.add(pixelRowDelta(before, frame.pixels, pw, true));
                    pixelRect.add(pixelRectDelta(before, frame.pixels, pw, false));
                    pixelRectDeflated.add(pixelRectDelta(before, frame.pixels, pw, true));
                }
            }
        }

        void print(String name, int ticks) {
            var seconds = ticks / (double) TICKS_PER_SECOND;
            System.out.printf("%n### %s%n", name);
            System.out.printf("%.1f s, %d frames sent (%.1f/s), %d of them unchanged; %.1f changed rows per frame%n",
                seconds, frames, frames / seconds, unchanged, frames == 0 ? 0 : rowsChanged / (double) frames);
            System.out.printf("%-34s %12s %12s %12s%n", "", "raw B/s", "z B/s", "max frame B");
            line("today: whole state", full, seconds);
            if (pixelFrames > 0) line("  before: with the hidden text", withHiddenText, seconds);
            line("delta: changed rows", rows, seconds);
            line("delta: changed spans in rows", spans, seconds);
            line("delta: scroll + changed rows", scrolled, seconds);
            if (pixelFrames > 0) {
                System.out.printf("pixels only (%d frames):%n", pixelFrames);
                line("today: whole frame, deflated", pixelFull, seconds);
                line("delta: changed pixel rows", pixelRows, seconds);
                line("delta: changed pixel rows, deflated", pixelRowsDeflated, seconds);
                line("delta: changed rectangle", pixelRect, seconds);
                line("delta: changed rectangle, deflated", pixelRectDeflated, seconds);
            }
        }

        private static void line(String name, Cost cost, double seconds) {
            System.out.printf("%-34s %12.0f %12.0f %12d%n", name, cost.raw / seconds, cost.compressed / seconds, cost.maxRaw);
        }
    }

    // The header of TerminalState: colour, size, cursor, blink, mouse flags, cursor colours.
    private static void header(Out out, Frame frame) {
        out.write(1);
        out.varInt(frame.width);
        out.varInt(frame.height);
        out.varInt(frame.cursorX);
        out.varInt(frame.cursorY);
        out.write(frame.blink ? 1 : 0);
        out.write(frame.mouse);
        out.write(frame.cursorBg << 4 | frame.cursorFg);
    }

    private static byte[] fullState(Frame frame) {
        return fullState(frame, true, false);
    }

    private static byte[] fullState(Frame frame, boolean withPixels) {
        return fullState(frame, withPixels, false);
    }

    /**
     * The whole state.
     *
     * @param frame      What is sent.
     * @param withPixels Whether to send the pixels.
     * @param hiddenText Whether to send the text while pixels are shown, as before #57 left it out.
     * @return The state's bytes.
     */
    private static byte[] fullState(Frame frame, boolean withPixels, boolean hiddenText) {
        var out = new Out();
        header(out, frame);
        var contents = new Out();
        if (frame.pixels == null || !withPixels || hiddenText) {
            for (var y = 0; y < frame.height; y++) row(contents, frame, y, 0, frame.width);
        }
        contents.write(frame.palette);
        out.byteArray(contents.toByteArray());
        out.write(withPixels && frame.pixels != null ? 1 : 0);
        if (withPixels && frame.pixels != null) out.byteArray(pixelsFull(frame.pixels));
        return out.toByteArray();
    }

    private static void row(Out out, Frame frame, int y, int from, int to) {
        for (var x = from; x < to; x++) out.write(frame.text[y].charAt(x) & 0xFF);
        for (var x = from; x < to; x++) {
            out.write(Terminal.getColour(frame.bg[y].charAt(x), Colour.BLACK) << 4 | Terminal.getColour(frame.fg[y].charAt(x), Colour.WHITE));
        }
    }

    /**
     * A message with the header and only what changed: per changed row its index and cells (or only the cells from
     * the first to the last changed one), the palette if it changed. Pixels are left out, they are compared apart.
     */
    private static byte[] rowDelta(@Nullable Frame previous, Frame frame, boolean spans) {
        if (previous == null) return fullState(frame, false);
        var out = new Out();
        header(out, frame);
        var changed = 0;
        for (var y = 0; y < frame.height; y++) if (frame.rowChanged(previous, y)) changed++;
        out.varInt(changed);
        for (var y = 0; y < frame.height; y++) {
            if (!frame.rowChanged(previous, y)) continue;
            out.varInt(y);
            if (!spans) {
                row(out, frame, y, 0, frame.width);
                continue;
            }
            int first = 0, last = frame.width - 1;
            while (first < last && sameCell(previous, frame, y, first)) first++;
            while (last > first && sameCell(previous, frame, y, last)) last--;
            out.varInt(first);
            out.varInt(last + 1 - first);
            row(out, frame, y, first, last + 1);
        }
        var paletteChanged = !Arrays.equals(previous.palette, frame.palette);
        out.write(paletteChanged ? 1 : 0);
        if (paletteChanged) out.write(frame.palette);
        return out.toByteArray();
    }

    /**
     * The rows shifted by the scroll that leaves the fewest rows changed (a {@code CSI S} / {@code T} the client
     * applies to its copy), then the rows still changed, whole.
     */
    private static byte[] scrollDelta(@Nullable Frame previous, Frame frame) {
        if (previous == null) return fullState(frame, false);
        int best = 0, bestChanged = Integer.MAX_VALUE;
        for (var k = 0; k < frame.height; k = k <= 0 ? 1 - k : -k) {
            var changed = 0;
            for (var y = 0; y < frame.height; y++) if (!sameShifted(previous, frame, y, k)) changed++;
            if (changed < bestChanged) {
                best = k;
                bestChanged = changed;
            }
            if (k <= -(frame.height - 1)) break;
        }
        var out = new Out();
        header(out, frame);
        out.varInt(best >= 0 ? best * 2 : -best * 2 - 1);
        out.varInt(bestChanged);
        for (var y = 0; y < frame.height; y++) {
            if (sameShifted(previous, frame, y, best)) continue;
            out.varInt(y);
            row(out, frame, y, 0, frame.width);
        }
        var paletteChanged = !Arrays.equals(previous.palette, frame.palette);
        out.write(paletteChanged ? 1 : 0);
        if (paletteChanged) out.write(frame.palette);
        return out.toByteArray();
    }

    /** Whether row {@code y} of {@code frame} is row {@code y + k} of {@code previous}. */
    private static boolean sameShifted(Frame previous, Frame frame, int y, int k) {
        var from = y + k;
        if (from < 0 || from >= previous.height) return false;
        return frame.text[y].equals(previous.text[from]) && frame.fg[y].equals(previous.fg[from])
            && frame.bg[y].equals(previous.bg[from]);
    }

    private static boolean sameCell(Frame a, Frame b, int y, int x) {
        return a.text[y].charAt(x) == b.text[y].charAt(x) && a.fg[y].charAt(x) == b.fg[y].charAt(x)
            && a.bg[y].charAt(x) == b.bg[y].charAt(x);
    }

    /** {@code PixelCodec.encode}: two pixels per byte, deflated at {@link Deflater#BEST_SPEED}. */
    private static byte[] pixelsFull(byte[] pixels) {
        return deflate(pack(pixels, 0, pixels.length), Deflater.BEST_SPEED);
    }

    private static byte[] pack(byte[] pixels, int from, int count) {
        var packed = new byte[(count + 1) / 2];
        for (var i = 0; i < count; i++) packed[i >> 1] |= (byte) ((pixels[from + i] & 0xF) << ((i & 1) * 4));
        return packed;
    }

    /** Runs of changed pixel rows: per run its first row and length, then the packed rows of all runs. */
    private static byte[] pixelRowDelta(byte[] before, byte[] after, int width, boolean deflated) {
        var height = after.length / width;
        var out = new Out();
        var rows = new Out();
        for (var y = 0; y < height; ) {
            if (Arrays.equals(before, y * width, (y + 1) * width, after, y * width, (y + 1) * width)) {
                y++;
                continue;
            }
            var start = y;
            while (y < height && !Arrays.equals(before, y * width, (y + 1) * width, after, y * width, (y + 1) * width)) y++;
            out.varInt(start);
            out.varInt(y - start);
            rows.write(pack(after, start * width, (y - start) * width));
        }
        var data = rows.toByteArray();
        out.byteArray(deflated ? deflate(data, Deflater.BEST_SPEED) : data);
        return out.toByteArray();
    }

    /** The bounding rectangle of the changed pixels, packed row after row. */
    private static byte[] pixelRectDelta(byte[] before, byte[] after, int width, boolean deflated) {
        var height = after.length / width;
        int minX = width, minY = height, maxX = -1, maxY = -1;
        for (var i = 0; i < after.length; i++) {
            if (before[i] == after[i]) continue;
            int x = i % width, y = i / width;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        var out = new Out();
        if (maxX < 0) {
            out.varInt(0);
            return out.toByteArray();
        }
        int w = maxX + 1 - minX, h = maxY + 1 - minY;
        out.varInt(minX);
        out.varInt(minY);
        out.varInt(w);
        out.varInt(h);
        var rect = new byte[w * h];
        for (var y = 0; y < h; y++) System.arraycopy(after, (minY + y) * width + minX, rect, y * w, w);
        var data = pack(rect, 0, rect.length);
        out.byteArray(deflated ? deflate(data, Deflater.BEST_SPEED) : data);
        return out.toByteArray();
    }

    private static byte[] deflate(byte[] data, int level) {
        var deflater = new Deflater(level);
        try {
            deflater.setInput(data);
            deflater.finish();
            var out = new byte[Math.max(64, data.length / 2)];
            var length = 0;
            while (!deflater.finished()) {
                if (length == out.length) out = Arrays.copyOf(out, out.length * 2);
                length += deflater.deflate(out, length, out.length - length);
            }
            return Arrays.copyOf(out, length);
        } finally {
            deflater.end();
        }
    }

    /** A packet's size after Minecraft's compression: the uncompressed length, then zlib from the threshold on. */
    private static long minecraftCompressed(byte[] message) {
        if (message.length < COMPRESSION_THRESHOLD) return 1 + message.length;
        return varIntSize(message.length) + deflate(message, Deflater.DEFAULT_COMPRESSION).length;
    }

    private static int varIntSize(int value) {
        var size = 1;
        while ((value & ~0x7F) != 0) {
            value >>>= 7;
            size++;
        }
        return size;
    }

    private static final class Out extends ByteArrayOutputStream {
        void varInt(int value) {
            while ((value & ~0x7F) != 0) {
                write((value & 0x7F) | 0x80);
                value >>>= 7;
            }
            write(value);
        }

        void byteArray(byte[] data) {
            varInt(data.length);
            write(data, 0, data.length);
        }

        @Override
        public void write(byte[] data) {
            write(data, 0, data.length);
        }
    }

    /**
     * A computer with the real boot whose display reports changes as {@code ServerComputer} does: a tick in which
     * the display changed sends it.
     */
    private static final class Sync implements AutoCloseable {
        private final Terminal terminal;
        private final AtomicBoolean changed = new AtomicBoolean();
        private final MainThread mainThread;
        private final ComputerContext context;
        private final Computer computer;
        private final EventComputerInput input;
        private @Nullable Costs costs;
        private @Nullable Frame sent;
        private int measuredTicks;

        Sync(MemoryMount mount, int width, int height) {
            ComputerBootstrap.warmUp();
            terminal = new Terminal(width, height, true, () -> changed.set(true));
            mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
            var environment = new BasicEnvironment(mount);
            context = ComputerContext.builder(environment).mainThreadScheduler(mainThread)
                .machineFactory(ComputerBootstrap.factory()).build();
            computer = new Computer(context, environment, terminal, 0);
            input = new EventComputerInput(computer);
            computer.turnOn();
        }

        void tick() {
            computer.tick();
            mainThread.tick();
            if (changed.getAndSet(false)) {
                var frame = Frame.of(terminal);
                if (costs != null) costs.add(sent, frame);
                sent = frame;
            }
            if (costs != null) measuredTicks++;
            try {
                Thread.sleep(1000 / TICKS_PER_SECOND);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }

        void ticks(int count) {
            for (var i = 0; i < count; i++) tick();
        }

        void repeat(int count, Runnable action) {
            for (var i = 0; i < count; i++) {
                action.run();
                tick();
            }
        }

        void measure(String name, Runnable scenario) {
            costs = new Costs();
            measuredTicks = 0;
            scenario.run();
            costs.print(name, measuredTicks);
            System.out.println("screen at the end:\n" + screen());
            costs = null;
        }

        void waitFor(String description, Predicate<Sync> condition) {
            for (var i = 0; i < 30 * TICKS_PER_SECOND; i++) {
                if (condition.test(this)) return;
                tick();
            }
            throw new AssertionError("Timed out waiting for " + description + "\n" + screen());
        }

        void waitForPrompt() {
            waitFor("the prompt", x -> x.text(x.terminal.getCursorY()).stripTrailing().endsWith("$"));
            ticks(10);
        }

        String text(int y) {
            synchronized (terminal) {
                return terminal.getLine(y).toString();
            }
        }

        byte @Nullable [] pixels() {
            return terminal.getPixels();
        }

        String screen() {
            var out = new StringBuilder();
            synchronized (terminal) {
                for (var y = 0; y < Math.min(terminal.getHeight(), 24); y++) {
                    out.append(terminal.getLine(y).toString().stripTrailing()).append('\n');
                }
            }
            return out.toString();
        }

        void type(String text) {
            for (var i = 0; i < text.length(); i++) input.charTyped((byte) text.charAt(i));
        }

        /** Type at about 7 characters a second, a character every third tick. */
        void typeSlowly(String text) {
            for (var i = 0; i < text.length(); i++) {
                input.charTyped((byte) text.charAt(i));
                ticks(3);
            }
        }

        void enter(String line) {
            type(line);
            key(KEY_ENTER);
        }

        void key(int key) {
            input.keyDown(key, false);
            input.keyUp(key);
        }

        void ctrl(int key) {
            input.keyDown(KEY_LEFT_CONTROL, false);
            input.keyDown(key, false);
            input.keyUp(key);
            input.keyUp(KEY_LEFT_CONTROL);
        }

        void mouseDown(int button, int x, int y) {
            input.mouseClick(button, (x - 1) * Terminal.CELL_WIDTH, (y - 1) * Terminal.CELL_HEIGHT);
        }

        void mouseDrag(int button, int x, int y) {
            input.mouseDrag(button, (x - 1) * Terminal.CELL_WIDTH, (y - 1) * Terminal.CELL_HEIGHT);
        }

        void mouseUp(int button, int x, int y) {
            input.mouseUp(button, (x - 1) * Terminal.CELL_WIDTH, (y - 1) * Terminal.CELL_HEIGHT);
        }

        @Override
        public void close() {
            computer.shutdown();
            for (var i = 0; i < 5 && computer.isOn(); i++) {
                computer.tick();
                mainThread.tick();
            }
            try {
                context.ensureClosed(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
