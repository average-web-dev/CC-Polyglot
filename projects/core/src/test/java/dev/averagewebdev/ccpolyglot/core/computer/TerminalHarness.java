// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.input.EventComputerInput;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Runs a computer with the real ROM (and, unless a custom bios is given, the real bios → OS → bash boot), lets a test
 * type into it and inspect its terminal. Scripts can report values through the {@code probe} module
 * ({@code require('probe').record(value)}).
 */
public final class TerminalHarness implements AutoCloseable {
    private static final int TICK_MILLIS = 50;

    private final Terminal terminal;
    private final MainThread mainThread;
    private final ComputerContext context;
    private final Computer computer;
    /** Input as a player gives it: events, and the visible console of the screen. */
    private final EventComputerInput input;
    private final Probe probe = new Probe();

    private TerminalHarness(MemoryMount mount, @Nullable String bios, int width, int height, boolean colour,
                            Consumer<Computer> setup) {
        this(mount, bios, width, height, colour, setup, ComputerBootstrap.factory());
    }

    private TerminalHarness(MemoryMount mount, @Nullable String bios, int width, int height, boolean colour,
                            Consumer<Computer> setup, IMachine.@Nullable Factory factory) {
        this(mount, bios, width, height, colour, setup, factory, null);
    }

    private TerminalHarness(MemoryMount mount, @Nullable String bios, int width, int height, boolean colour,
                            Consumer<Computer> setup, IMachine.@Nullable Factory factory,
                            @Nullable AtomicReference<@Nullable String> engine) {
        ComputerBootstrap.warmUp();
        var machines = factory == null ? MachineEngines.selected() : factory;
        var biosPath = machines.biosDirectory() + "/bios.js";
        terminal = new Terminal(width, height, colour);
        mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var environment = new BasicEnvironment(mount) {
            @Override
            public InputStream createResourceFile(String domain, String subPath) {
                if (bios != null && subPath.equals(biosPath)) {
                    return new ByteArrayInputStream(bios.getBytes(StandardCharsets.UTF_8));
                }
                return super.createResourceFile(domain, subPath);
            }

            @Override
            public @Nullable String engine() {
                return engine == null ? null : engine.get();
            }

            @Override
            public boolean setEngine(@Nullable String chosen) {
                if (engine == null) return false;
                engine.set(chosen);
                return true;
            }
        };
        context = ComputerContext.builder(environment).mainThreadScheduler(mainThread).machineFactory(machines).build();
        computer = new Computer(context, environment, terminal, 0);
        input = new EventComputerInput(computer);
        computer.addApi(probe);
        setup.accept(computer);
        computer.turnOn();
    }

    /**
     * Boot the real bios (→ /rom/os → bash) with {@code mount} as the computer's drive, on GraalJS and its build of the
     * bios and ROM.
     */
    public static TerminalHarness boot(MemoryMount mount) {
        return boot(mount, x -> {
        });
    }

    /** Boot the real bios with {@code mount} as the computer's drive, after {@code setup} (e.g. attach peripherals). */
    public static TerminalHarness boot(MemoryMount mount, Consumer<Computer> setup) {
        return new TerminalHarness(mount, null, 51, 19, true, setup);
    }

    /** Boot the real bios on a terminal of the given size. */
    public static TerminalHarness boot(MemoryMount mount, int width, int height) {
        return new TerminalHarness(mount, null, width, height, true, x -> {
        });
    }

    /** Boot GraalJS's build of the real bios (→ /rom/os → bash) on GraalJS, a context per process (Phase 18.5). */
    public static TerminalHarness bootGraal(MemoryMount mount) {
        return new TerminalHarness(mount, null, 51, 19, true, x -> {
        }, MachineEngines.byName(MachineEngines.GRAALJS));
    }

    /**
     * Boot the real bios on the default engine (GraalJS) as a computer that keeps its engine choice in {@code engine}
     * ({@code null}: the default), which it reads at every boot.
     */
    public static TerminalHarness bootChoosingEngine(MemoryMount mount, AtomicReference<@Nullable String> engine) {
        return new TerminalHarness(mount, null, 51, 19, true, x -> {
        }, null, engine);
    }

    /** Boot a custom bios, with the ROM mounted. */
    public static TerminalHarness boot(MemoryMount mount, String bios, int width, int height, boolean colour) {
        return new TerminalHarness(mount, bios, width, height, colour, x -> {
        });
    }

    /** The computer under test. */
    public Computer computer() {
        return computer;
    }

    public void tick() {
        computer.tick();
        mainThread.tick();
        try {
            Thread.sleep(TICK_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted", e);
        }
    }

    public void ticks(int count) {
        for (var i = 0; i < count; i++) tick();
    }

    /** Tick until {@code condition} holds, failing with a screen dump after {@code maxTicks}. */
    public void waitFor(String description, Predicate<TerminalHarness> condition, int maxTicks) {
        for (var i = 0; i < maxTicks; i++) {
            if (condition.test(this)) return;
            tick();
        }
        if (condition.test(this)) return;
        Assertions.fail("Timed out waiting for " + description + "\n" + dump() + "\nprobe: " + probe.values + "\n" + machineState());
    }

    /** The computer's queue, the kernel's TTYs and processes, the machine's processes and the visible TTY's input pipe. */
    private String machineState() {
        var out = new StringBuilder();
        try {
            var field = Computer.class.getDeclaredField("executor");
            field.setAccessible(true);
            ((ComputerExecutor) field.get(computer)).writeState(out);
        } catch (ReflectiveOperationException e) {
            out.append("(no executor state: ").append(e).append(")\n");
        }
        out.append("visible TTY ").append(computer.getScreen().visible().tty().id()).append(" stdin ")
            .append(computer.getScreen().visible().tty().stdin().describeState()).append('\n');
        appendHeap(out);
        return out.toString();
    }

    /**
     * The heap, the old generation after its last collection (what the heap guard acts on, above 85 %) and the
     * collections so far: a program that ended for no visible reason may have been the guard's victim.
     */
    private static void appendHeap(StringBuilder out) {
        var runtime = Runtime.getRuntime();
        out.append(String.format("heap: %d of %d MiB used%n",
            (runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.maxMemory() >> 20));
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            var usage = pool.getCollectionUsage();
            if (pool.getType() != MemoryType.HEAP || usage == null || usage.getMax() <= 0) continue;
            out.append(String.format("  %s after its last collection: %d of %d MiB (%d %%)%n", pool.getName(),
                usage.getUsed() >> 20, usage.getMax() >> 20, usage.getUsed() * 100 / usage.getMax()));
        }
        for (var gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            out.append(String.format("  %s: %d collections, %d ms%n", gc.getName(), gc.getCollectionCount(), gc.getCollectionTime()));
        }
    }

    public void waitFor(String description, Predicate<TerminalHarness> condition) {
        waitFor(description, condition, 200);
    }

    /** Wait until any row of the screen contains {@code text}. */
    public void waitForText(String text) {
        waitFor("'" + text + "' on screen", h -> h.screen().contains(text));
    }

    /** Wait until {@code count} values have been recorded. */
    public void waitForProbe(int count) {
        waitFor(count + " probe values", h -> h.probe.values.size() >= count);
    }

    /** Type text, one {@code char} event per character. */
    public void type(String text) {
        for (var i = 0; i < text.length(); i++) input.charTyped((byte) text.charAt(i));
    }

    public void paste(String text) {
        input.paste(ByteBuffer.wrap(text.getBytes(StandardCharsets.ISO_8859_1)));
    }

    /** Press and release a key. */
    public void key(int key) {
        input.keyDown(key, false);
        input.keyUp(key);
    }

    /** Press a key while Ctrl is held. */
    public void ctrl(int key) {
        input.keyDown(GlfwKeys.KEY_LEFT_CONTROL, false);
        input.keyDown(key, false);
        input.keyUp(key);
        input.keyUp(GlfwKeys.KEY_LEFT_CONTROL);
    }

    /** Press a key while Alt is held (Alt+1 … Alt+9 switch consoles). */
    public void alt(int key) {
        input.keyDown(GlfwKeys.KEY_LEFT_ALT, false);
        input.keyDown(key, false);
        input.keyUp(key);
        input.keyUp(GlfwKeys.KEY_LEFT_ALT);
    }

    /** Press a key while Shift is held (Shift+PageUp … scroll back). */
    public void shift(int key) {
        input.keyDown(GlfwKeys.KEY_LEFT_SHIFT, false);
        input.keyDown(key, false);
        input.keyUp(key);
        input.keyUp(GlfwKeys.KEY_LEFT_SHIFT);
    }

    // The mouse methods take cells starting at 1 (the cell's top left pixel is used), the pixel ones pixels from 0.

    /** Turn the mouse wheel by one notch over a cell: -1 up, 1 down. */
    public void mouseScroll(int direction, int x, int y) {
        input.mouseScroll(direction, cellX(x), cellY(y));
    }

    /** Press a mouse button (1 = left, 2 = right, 3 = middle) at a cell. */
    public void mouseDown(int button, int x, int y) {
        input.mouseClick(button, cellX(x), cellY(y));
    }

    public void mouseDrag(int button, int x, int y) {
        input.mouseDrag(button, cellX(x), cellY(y));
    }

    public void mouseUp(int button, int x, int y) {
        input.mouseUp(button, cellX(x), cellY(y));
    }

    /** Press a mouse button at a pixel of the display (6 × 9 per cell), starting at 0. */
    public void pixelDown(int button, int x, int y) {
        input.mouseClick(button, x, y);
    }

    public void pixelDrag(int button, int x, int y) {
        input.mouseDrag(button, x, y);
    }

    public void pixelUp(int button, int x, int y) {
        input.mouseUp(button, x, y);
    }

    /** Move the mouse without a button to a pixel (reported only after {@code CSI ? 1003 h}). */
    public void pixelMove(int x, int y) {
        input.mouseMove(x, y);
    }

    public void pixelScroll(int direction, int x, int y) {
        input.mouseScroll(direction, x, y);
    }

    private static int cellX(int x) {
        return (x - 1) * Terminal.CELL_WIDTH;
    }

    private static int cellY(int y) {
        return (y - 1) * Terminal.CELL_HEIGHT;
    }

    /** Type a line and press Enter. */
    public void enter(String line) {
        type(line);
        key(GlfwKeys.KEY_ENTER);
    }

    /** Queue a native event on the computer (an {@code @Event} record). */
    public void queueEvent(Record event) {
        computer.queueEvent(event);
    }

    /** The terminate button of the computer GUI. */
    public void terminate() {
        computer.terminate();
    }

    /** The terminal as players see it: what the visible console rendered is copied once per tick. */
    private Terminal shown() {
        computer.getScreen().tick();
        return terminal;
    }

    /**
     * A pixel of the display while it shows a framebuffer (#91).
     *
     * @return Its palette index, or -1 while the display shows text.
     */
    public int pixel(int x, int y) {
        var shown = shown();
        synchronized (shown) {
            var pixels = shown.getPixels();
            return pixels == null ? -1 : pixels[y * shown.pixelWidth() + x];
        }
    }

    /** A row of the screen, without trailing spaces. */
    public String line(int y) {
        return shown().getLine(y).toString().stripTrailing();
    }

    /** The text colours of a row, one blit character per cell ({@code 0} = white, {@code e} = red, …). */
    public String colours(int y) {
        return shown().getTextColourLine(y).toString();
    }

    /** The background colours of a row, one blit character per cell. */
    public String backgrounds(int y) {
        return shown().getBackgroundColourLine(y).toString();
    }

    public String screen() {
        var out = new StringBuilder();
        for (var y = 0; y < shown().getHeight(); y++) out.append(line(y)).append('\n');
        return out.toString();
    }

    /** The row containing {@code text}, or -1. */
    public int rowOf(String text) {
        for (var y = 0; y < shown().getHeight(); y++) if (line(y).contains(text)) return y;
        return -1;
    }

    public int cursorX() {
        return shown().getCursorX();
    }

    public int cursorY() {
        return shown().getCursorY();
    }

    /** Whether a program on the shown console asked for mouse reports. */
    public boolean mouseReporting() {
        return shown().getMouseReporting();
    }

    /** Whether that program also asked for every motion (mode 1003), so the client would send moves. */
    public boolean mouseMotion() {
        return shown().getMouseMotion();
    }

    public boolean cursorBlink() {
        return shown().getCursorBlink();
    }

    public List<Object> probe() {
        return probe.values;
    }

    public boolean isOn() {
        return computer.isOn();
    }

    public String dump() {
        var out = new StringBuilder();
        for (var y = 0; y < shown().getHeight(); y++) {
            out.append(String.format("%2d | %-" + shown().getWidth() + "s |\n", y, shown().getLine(y).toString()));
        }
        return out.toString();
    }

    @Override
    public void close() {
        computer.shutdown();
        for (var i = 0; i < 5 && computer.isOn(); i++) tick();
        try {
            context.ensureClosed(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The {@code probe} module: {@code record(value)} stores a value for the test to check. */
    public static final class Probe implements IComputerAPI {
        final List<Object> values = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String[] getNames() {
            return new String[]{ "probe" };
        }

        @ScriptFunction
        public final void record(Object value) {
            values.add(value);
        }
    }
}
