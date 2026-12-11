// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;

/**
 * The screen and keyboard of a computer, as a set of virtual consoles.
 * <p>
 * Each console is a {@link Tty} whose output a {@link TerminalEmulator} renders into its own off-screen buffer; the
 * buffer of the <em>visible</em> console is copied onto the computer's {@link Terminal}, which is what players see.
 * Keyboard, paste and mouse input go to the visible console (through an {@link InputEncoder}). With Alt held, the digit
 * keys 1–9 switch consoles, unless the layout composes a character from them (macOS Option+8 = <code>{</code>).
 * <p>
 * The screen is inactive until a script {@linkplain #activate() takes it over}: until then it neither draws nor takes
 * input, so code that draws on the terminal directly is not disturbed. Thread-safe: input arrives on the server thread,
 * output on the computer thread.
 * <p>
 * <strong>Scrollback.</strong> Each console keeps the rows that scrolled off the top of its normal screen (see
 * {@link TerminalEmulator#setScrollbackLimit(int)}), and the display can show them: Shift+PageUp / Shift+PageDown
 * scroll by half a screen, Shift+Up / Shift+Down by a row, Shift+Home / Shift+End to the oldest row and back to the
 * bottom, and so does the mouse wheel while no program asked for the mouse. The terminal takes these keys; programs do
 * not see them. While scrolled back, the view stays on the rows it shows as output arrives, the cursor is hidden and
 * {@code [+n]} in the top right corner says how far back it is; any other key (not a modifier alone) or a paste returns
 * to the bottom. On the alternate screen there is no scrollback: the keys go to the program, and the wheel sends
 * cursor up / down keys (xterm's alternate scroll, mode 1007, which a program can switch off).
 * <p>
 * Output reaches the display once per server tick ({@link #tick()}), however many writes it took (#57); switching
 * consoles and scrolling show at once.
 */
public final class Screen {
    /** Rows one notch of the mouse wheel scrolls (or cursor keys it sends on the alternate screen). */
    static final int WHEEL_ROWS = 3;
    /** The colours of the scrollback indicator: black on yellow (blit digits). */
    private static final char INDICATOR_FG = 'f', INDICATOR_BG = '4';

    private final Terminal display;
    private final int consoleCount;
    private final IntSupplier scrollbackLines;
    private final InputEncoder encoder = new InputEncoder();
    /** Keys the scrollback took: their releases are not sent either. */
    private final Set<Integer> scrollKeys = new HashSet<>();
    /**
     * An Alt+digit console switch waiting for the key's character: a text character (macOS Option+8 = <code>{</code>)
     * types it instead, the digit itself, the key's release, the next key or the second tick switch.
     */
    private int heldSwitch = -1;
    private int heldSwitchKey = -1;
    private boolean heldSwitchRepeat;
    private int heldSwitchTicks;
    private List<Console> consoles = List.of();
    private int visible;
    private boolean active;
    private @Nullable IntConsumer onShow;
    private @Nullable IntConsumer onInterrupt;
    private @Nullable IntConsumer onSuspend;
    private @Nullable LineListener lineListener;

    /** Receives the lines the consoles show (see {@link TerminalEmulator#setLineListener}). */
    @FunctionalInterface
    public interface LineListener {
        void line(int console, String text);
    }

    /** One virtual console: a TTY and the emulator rendering it into an off-screen buffer. */
    public final class Console implements Framebuffer.Host {
        private final int index;
        private final Tty tty;
        private final Terminal buffer;
        private final TerminalEmulator emulator;
        /** How many rows the view is scrolled back (0: at the bottom, following the output). Guarded by the screen. */
        private int scrollOffset;
        /** {@link TerminalEmulator#scrolledOff()} when the view was last placed. Guarded by the screen. */
        private long scrolledOffSeen;
        /** Whether the console rendered something since it was last copied onto the display. */
        private volatile boolean dirty;
        /** The framebuffer a program holds on this console, or {@code null}. Guarded by the screen. */
        private @Nullable Framebuffer framebuffer;
        /** Whether the framebuffer is shown (not while its holder is stopped). Guarded by the screen. */
        private boolean framebufferShown;

        private Console(int index) {
            this.index = index;
            tty = new Tty(display.getWidth(), display.getHeight(), display.isColour());
            buffer = new Terminal(display.getWidth(), display.getHeight(), display.isColour());
            emulator = new TerminalEmulator(buffer);
            emulator.setScrollbackLimit(scrollbackLines.getAsInt());
            listenToLines();
            emulator.setReplyTo(tty::input);
            tty.setColumnSource(buffer::getCursorX);
            tty.setPaletteSource(emulator::paletteColour);
            tty.setModeSource(() -> emulator);
            tty.setFramebufferSource(this::openFramebuffer);
            tty.setOnInterrupt(() -> interrupted(tty.id()));
            tty.setOnSuspend(() -> suspended(tty.id()));
            tty.attach(text -> {
                emulator.writeOut(text);
                rendered(this);
            }, text -> {
                emulator.writeErr(text);
                rendered(this);
            });
        }

        private void listenToLines() {
            var listener = lineListener;
            emulator.setLineListener(listener == null ? null : text -> listener.line(index, text));
        }

        /** The position of this console, starting at 0. */
        public int index() {
            return index;
        }

        public Tty tty() {
            return tty;
        }

        public TerminalEmulator emulator() {
            return emulator;
        }

        /** The off-screen buffer this console renders into. */
        public Terminal buffer() {
            return buffer;
        }

        /**
         * Take this console's display for a framebuffer, which is shown instead of the TTY from now on (#91).
         *
         * @return The framebuffer, or {@code null} if a program holds one already.
         */
        public @Nullable Framebuffer openFramebuffer() {
            synchronized (Screen.this) {
                if (framebuffer != null) return null;
                Framebuffer created;
                synchronized (buffer) {
                    created = new Framebuffer(
                        buffer.getWidth(), buffer.getHeight(), buffer.isColour(), buffer.getPalette(), this
                    );
                }
                framebuffer = created;
                framebufferShown = true;
                if (active && consoles.get(visible) == this) copyToDisplay(this);
                return created;
            }
        }

        /** The framebuffer a program holds on this console, or {@code null}. */
        public @Nullable Framebuffer framebuffer() {
            synchronized (Screen.this) {
                return framebuffer;
            }
        }

        @Override
        public void close(Framebuffer framebuffer) {
            synchronized (Screen.this) {
                if (this.framebuffer != framebuffer) return;
                framebuffer.markClosed();
                this.framebuffer = null;
                framebufferShown = false;
                if (active && consoles.get(visible) == this) copyToDisplay(this);
            }
        }

        @Override
        public void setShown(Framebuffer framebuffer, boolean shown) {
            synchronized (Screen.this) {
                if (this.framebuffer != framebuffer || framebufferShown == shown) return;
                framebufferShown = shown;
                if (active && consoles.get(visible) == this) copyToDisplay(this);
            }
        }

        @Override
        public void changed(Framebuffer framebuffer) {
            dirty = true;
        }

        /** How many rows the view of this console is scrolled back into its scrollback (0: at the bottom). */
        public int scrollOffset() {
            synchronized (Screen.this) {
                synchronized (emulator) {
                    return settleView(this);
                }
            }
        }
    }

    /**
     * A screen whose consoles keep {@link CoreConfig#scrollbackLines} rows of scrollback (read when they are created,
     * at every {@link #reset()}).
     *
     * @param display      The computer's terminal.
     * @param consoleCount The number of virtual consoles (1 for a normal computer).
     */
    public Screen(Terminal display, int consoleCount) {
        this(display, consoleCount, () -> CoreConfig.scrollbackLines);
    }

    /**
     * @param display         The computer's terminal.
     * @param consoleCount    The number of virtual consoles (1 for a normal computer).
     * @param scrollbackLines How many rows that scrolled off the top each console keeps (0: none).
     */
    public Screen(Terminal display, int consoleCount, int scrollbackLines) {
        this(display, consoleCount, () -> scrollbackLines);
    }

    private Screen(Terminal display, int consoleCount, IntSupplier scrollbackLines) {
        if (consoleCount < 1) throw new IllegalArgumentException("a screen needs at least one console");
        this.display = display;
        this.consoleCount = consoleCount;
        this.scrollbackLines = scrollbackLines;
        reset();
    }

    /** Recreate the consoles (the computer turned on, rebooted or shut down) and deactivate the screen. */
    public synchronized void reset() {
        for (var console : consoles) {
            if (console.framebuffer != null) console.framebuffer.markClosed();
        }
        var list = new ArrayList<Console>(consoleCount);
        for (var i = 0; i < consoleCount; i++) list.add(new Console(i));
        consoles = List.copyOf(list);
        visible = 0;
        active = false;
        scrollKeys.clear();
    }

    /** Take over the computer's terminal: from now on it shows the visible console, and input goes to it. */
    public synchronized void activate() {
        if (active) return;
        active = true;
        copyToDisplay(consoles.get(visible));
    }

    public synchronized boolean isActive() {
        return active;
    }

    public synchronized List<Console> consoles() {
        return consoles;
    }

    public synchronized Console visible() {
        return consoles.get(visible);
    }

    /** The TTY a terminate request goes to: the visible console's, or 0 (every program) while the screen is inactive. */
    public synchronized int terminateTarget() {
        return active ? consoles.get(visible).tty().id() : 0;
    }

    /** Called with the console's TTY id when Ctrl+C is typed on a console in cooked mode. */
    public synchronized void setOnInterrupt(@Nullable IntConsumer onInterrupt) {
        this.onInterrupt = onInterrupt;
    }

    /** Called with the console's TTY id when Ctrl+Z is typed on a console in cooked mode. */
    public synchronized void setOnSuspend(@Nullable IntConsumer onSuspend) {
        this.onSuspend = onSuspend;
    }

    private void suspended(int tty) {
        IntConsumer callback;
        synchronized (this) {
            callback = onSuspend;
        }
        if (callback != null) callback.accept(tty);
    }

    private void interrupted(int tty) {
        IntConsumer callback;
        synchronized (this) {
            callback = onInterrupt;
        }
        if (callback != null) callback.accept(tty);
    }

    /** Report the lines every console shows, now and after a {@link #reset}, to {@code listener} (or to no one). */
    public synchronized void setLineListener(@Nullable LineListener listener) {
        lineListener = listener;
        for (var console : consoles) console.listenToLines();
    }

    /** Called (on the thread that switched) when another console becomes visible. */
    public synchronized void setOnShow(@Nullable IntConsumer onShow) {
        this.onShow = onShow;
    }

    /**
     * Whether the keyboard is a client's that marks the characters its layout composed as text (see
     * {@link InputEncoder#setLayoutFromClient(boolean)}).
     *
     * @param layoutFromClient Whether a client marks composed characters.
     */
    public synchronized void setLayoutFromClient(boolean layoutFromClient) {
        encoder.setLayoutFromClient(layoutFromClient);
    }

    /**
     * Show another console.
     *
     * @param index The console, starting at 0.
     * @return Whether the index names a console.
     */
    public boolean show(int index) {
        IntConsumer callback;
        synchronized (this) {
            if (index < 0 || index >= consoles.size()) return false;
            if (visible == index) return true;
            visible = index;
            if (active) copyToDisplay(consoles.get(index));
            callback = onShow;
        }
        if (callback != null) callback.accept(index);
        return true;
    }

    // ── Input ────────────────────────────────────────────────────────────────────

    /**
     * A key was pressed (or repeats).
     *
     * @param key    The GLFW key code.
     * @param repeat Whether the key is held and repeats.
     */
    public void keyDown(int key, boolean repeat) {
        var switchTo = takeHeldSwitch();
        if (switchTo >= 0) show(switchTo);

        String data = null;
        Tty tty = null;
        synchronized (this) {
            if (!active) {
                encoder.keyDown(key, repeat, 0);
                return;
            }
            // Alt+1 … Alt+9 switch consoles, even while the program on the visible one hangs.
            if (encoder.isAlt() && !encoder.isCtrl() && key >= KEY_1 && key < KEY_1 + 9 && consoles.size() > 1) {
                heldSwitch = key - KEY_1;
                heldSwitchKey = key;
                heldSwitchRepeat = repeat;
                heldSwitchTicks = 0;
            } else {
                var console = consoles.get(visible);
                var rows = scrollRows(console, key);
                if (rows != 0) {
                    scrollKeys.add(key);
                    scrollView(console, rows);
                    return;
                }
                if (!InputEncoder.isModifierKey(key)) scrollToBottom(console);
                tty = console.tty;
                data = encoder.keyDown(key, repeat, keyboardFlags(console));
            }
        }
        if (data != null && tty != null) tty.input(data);
    }

    /** The console of an Alt+digit switch still waiting for its character, or -1; no longer waiting after this. */
    private synchronized int takeHeldSwitch() {
        var index = heldSwitch;
        heldSwitch = -1;
        heldSwitchKey = -1;
        return index;
    }

    public void keyUp(int key) {
        if (key == heldSwitchKey) {
            var switchTo = takeHeldSwitch();
            if (switchTo >= 0) show(switchTo);
            return;
        }

        String data;
        Tty tty = null;
        synchronized (this) {
            if (!active) {
                encoder.keyUp(key, 0);
                return;
            }
            if (scrollKeys.remove(key)) return;
            var console = consoles.get(visible);
            tty = console.tty;
            data = encoder.keyUp(key, keyboardFlags(console));
        }
        if (data != null) tty.input(data);
    }

    public void charTyped(char ch) {
        charTyped(ch, false);
    }

    /**
     * A character was typed.
     *
     * @param ch   The character.
     * @param text Whether it was composed by the keyboard layout (see {@link InputEncoder#charTyped(char, int, boolean)}).
     */
    public void charTyped(char ch, boolean text) {
        var switchTo = -1;
        String data = null;
        Tty tty = null;
        synchronized (this) {
            if (!active) return;
            if (heldSwitch >= 0) {
                if (text) {
                    // Not a switch after all: the key composed a character.
                    var key = heldSwitchKey;
                    var repeat = heldSwitchRepeat;
                    takeHeldSwitch();
                    var console = consoles.get(visible);
                    scrollToBottom(console);
                    tty = console.tty;
                    var flags = keyboardFlags(console);
                    var keyReport = encoder.keyDown(key, repeat, flags);
                    var charReport = encoder.charTyped(ch, flags, true);
                    data = keyReport == null ? charReport : charReport == null ? keyReport : keyReport + charReport;
                } else {
                    // The digit of an Alt+digit switch.
                    switchTo = takeHeldSwitch();
                }
            } else if (!text && encoder.isAlt() && !encoder.isCtrl() && ch >= '1' && ch <= '9' && consoles.size() > 1) {
                // The digit of a switch that did not wait for it.
                return;
            } else {
                var console = consoles.get(visible);
                scrollToBottom(console);
                tty = console.tty;
                data = encoder.charTyped(ch, keyboardFlags(console), text);
            }
        }
        if (switchTo >= 0) show(switchTo);
        if (data != null && tty != null) tty.input(data);
    }

    /** The kitty keyboard flags of a console's program; they only apply in raw mode (cooked mode edits lines). */
    private static int keyboardFlags(Console console) {
        return console.tty.isRaw() ? console.emulator.keyboardFlags() : 0;
    }

    public void paste(String text) {
        String data;
        Tty tty;
        synchronized (this) {
            if (!active) return;
            var console = consoles.get(visible);
            scrollToBottom(console);
            tty = console.tty;
            data = encoder.paste(text, console.emulator.bracketedPaste());
        }
        if (data != null) tty.input(data);
    }

    /**
     * A mouse event on the visible console, reported to its program if it asked for the mouse.
     *
     * @param kind   What happened.
     * @param button The button (1 = left, 2 = right, 3 = middle), or for a scroll the direction (-1 = up, 1 = down).
     * @param x      The pixel column on the display, starting at 0 ({@link Terminal#CELL_WIDTH} pixels per cell).
     * @param y      The pixel row, starting at 0.
     */
    public void mouse(InputEncoder.Mouse kind, int button, int x, int y) {
        String data;
        Tty tty;
        synchronized (this) {
            if (!active) return;
            var console = consoles.get(visible);
            var emulator = console.emulator;
            tty = console.tty;
            if (kind == InputEncoder.Mouse.SCROLL && emulator.mouseMode() == TerminalEmulator.MouseMode.NONE
                && !showsFramebuffer(console)) {
                // The wheel belongs to the terminal: it scrolls back, or on the alternate screen sends cursor keys.
                if (!emulator.alternateScreen()) {
                    scrollView(console, -button * WHEEL_ROWS);
                    return;
                }
                if (!emulator.alternateScroll()) return;
                data = (button < 0 ? "\u001b[A" : "\u001b[B").repeat(WHEEL_ROWS);
            } else {
                data = encoder.mouse(kind, button, x, y, emulator.mouseMode(), emulator.mouseEncoding());
            }
        }
        if (data != null) tty.input(data);
    }

    // ── Scrollback ───────────────────────────────────────────────────────────────

    /**
     * The rows a key scrolls the view back by (negative: forward), or 0 if it is no scrollback key: Shift with
     * PageUp / PageDown, Up / Down, Home / End, on the normal screen of a console with a scrollback.
     */
    private int scrollRows(Console console, int key) {
        if (!encoder.isShift() || encoder.isCtrl() || encoder.isAlt() || showsFramebuffer(console)) return 0;
        var emulator = console.emulator;
        if (emulator.scrollbackLimit() == 0 || emulator.alternateScreen()) return 0;
        var page = Math.max(1, console.buffer.getHeight() / 2);
        return switch (key) {
            case KEY_PAGE_UP -> page;
            case KEY_PAGE_DOWN -> -page;
            case KEY_UP -> 1;
            case KEY_DOWN -> -1;
            case KEY_HOME -> Integer.MAX_VALUE;
            case KEY_END -> -Integer.MAX_VALUE;
            default -> 0;
        };
    }

    /** Whether a console shows a framebuffer, which has no scrollback. Called with the screen's lock held. */
    private static boolean showsFramebuffer(Console console) {
        return console.framebuffer != null && console.framebufferShown;
    }

    /** Scroll a console's view back by {@code rows} (forward if negative), within its scrollback. */
    private void scrollView(Console console, int rows) {
        synchronized (console.emulator) {
            var offset = settleView(console);
            var target = (int) Math.max(0, Math.min((long) offset + rows, console.emulator.scrollbackSize()));
            if (target == offset) return;
            console.scrollOffset = target;
        }
        if (active && consoles.get(visible) == console) copyToDisplay(console);
    }

    private void scrollToBottom(Console console) {
        if (console.scrollOffset == 0) return;
        console.scrollOffset = 0;
        if (active && consoles.get(visible) == console) copyToDisplay(console);
    }

    /**
     * Where the view of a console is now: a view scrolled back moves along with the rows that scrolled off since it was
     * placed, so it keeps showing the same rows (up to the oldest one kept); there is none on the alternate screen.
     * Called with the screen's and the emulator's lock held.
     */
    private static int settleView(Console console) {
        var emulator = console.emulator;
        var scrolledOff = emulator.scrolledOff();
        var offset = console.scrollOffset;
        if (offset > 0) {
            offset = (int) Math.min(offset + (scrolledOff - console.scrolledOffSeen), emulator.scrollbackSize());
        }
        if (emulator.alternateScreen()) offset = 0;
        console.scrollOffset = offset;
        console.scrolledOffSeen = scrolledOff;
        return offset;
    }

    // ── Output ───────────────────────────────────────────────────────────────────

    /** A console rendered something: it is shown at the next {@link #tick()} if it is visible then. */
    private static void rendered(Console console) {
        console.dirty = true;
    }

    /**
     * Show what the visible console rendered since the last tick, and stop waiting for the character of a key that
     * might have composed one. Called once per server tick.
     */
    public void tick() {
        var switchTo = -1;
        String data;
        Tty tty;
        synchronized (this) {
            if (!active) return;
            if (heldSwitch >= 0 && ++heldSwitchTicks >= 2) switchTo = takeHeldSwitch();
            var console = consoles.get(visible);
            tty = console.tty;
            // A key that waited for a character that never came (Ctrl+Alt+letter).
            data = encoder.tick();
            if (console.dirty) copyToDisplay(console);
        }
        if (data != null) tty.input(data);
        if (switchTo >= 0) show(switchTo);
    }

    /** Show a console on the display, scrolled back as its view is. Called with the screen's lock held. */
    private void copyToDisplay(Console console) {
        console.dirty = false;
        var framebuffer = console.framebuffer;
        if (framebuffer != null && console.framebufferShown) {
            copyFramebuffer(console, framebuffer);
            return;
        }
        var buffer = console.buffer;
        var emulator = console.emulator;
        // The emulator's lock first, as when it renders: so the scrollback and the rows below it fit together.
        synchronized (emulator) {
            synchronized (buffer) {
                copyToDisplay(console, settleView(console));
            }
        }
    }

    private void copyToDisplay(Console console, int offset) {
        var buffer = console.buffer;
        var scrollback = offset > 0 ? console.emulator.scrollback() : List.<TerminalEmulator.Line>of();
        var width = display.getWidth();
        var height = Math.min(buffer.getHeight(), display.getHeight());
        for (var y = 0; y < height; y++) {
            var row = y - offset;
            String text, textColour, backgroundColour;
            if (row >= 0) {
                text = buffer.getLine(row).toString();
                textColour = buffer.getTextColourLine(row).toString();
                backgroundColour = buffer.getBackgroundColourLine(row).toString();
            } else {
                var line = scrollback.get(scrollback.size() + row);
                text = fit(line.text(), width, ' ');
                textColour = fit(line.textColour(), width, '0');
                backgroundColour = fit(line.backgroundColour(), width, 'f');
            }
            if (y == 0 && offset > 0) {
                var indicator = "[+" + offset + "]";
                if (indicator.length() > width) indicator = indicator.substring(indicator.length() - width);
                var x = width - indicator.length();
                text = fit(text, x, ' ') + indicator;
                var length = indicator.length();
                textColour = fit(textColour, x, '0') + String.valueOf(INDICATOR_FG).repeat(length);
                backgroundColour = fit(backgroundColour, x, 'f') + String.valueOf(INDICATOR_BG).repeat(length);
            }
            display.setLine(y, text, textColour, backgroundColour);
        }
        display.setCursorPos(buffer.getCursorX(), buffer.getCursorY());
        // The cursor is not in the rows shown while scrolled back.
        display.setCursorBlink(offset == 0 && buffer.getCursorBlink());
        display.setMouseReporting(buffer.getMouseReporting());
        display.setMouseMotion(buffer.getMouseMotion());
        display.setTextColour(buffer.getTextColour());
        display.setBackgroundColour(buffer.getBackgroundColour());
        DisplayCopy.copyPalette(buffer, display);
        display.setPixels(null);
        display.setChanged();
    }

    /** Show a framebuffer: its pixels and palette, no cursor; mouse reports as the TTY's program asked for them. */
    private void copyFramebuffer(Console console, Framebuffer framebuffer) {
        display.setMouseReporting(console.buffer.getMouseReporting());
        display.setMouseMotion(console.buffer.getMouseMotion());
        DisplayCopy.copy(framebuffer.grid(), display, false);
    }

    /** A row of a scrollback at the display's width (a row is as wide as the console was then). */
    private static String fit(String row, int width, char pad) {
        return row.length() >= width ? row.substring(0, width) : row + String.valueOf(pad).repeat(width - row.length());
    }
}
