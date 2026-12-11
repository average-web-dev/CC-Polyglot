// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

class ScreenTest {
    private final Terminal display = new Terminal(10, 3, true);
    private final Screen screen = new Screen(display, 3);

    /** A row of the display after the next server tick (output reaches the display once per tick). */
    private String line(int y) {
        screen.tick();
        return display.getLine(y).toString();
    }

    private static String readAll(Pipe pipe) {
        var read = pipe.read();
        assertFalse(read.isEof());
        return read.data();
    }

    @Test
    void output_reaches_the_display_once_per_tick() {
        screen.activate();
        var out = screen.consoles().get(0).tty().stdout();
        out.write("a");
        out.write("b");
        assertEquals("          ", display.getLine(0).toString(), "not before the tick");
        assertEquals("ab        ", line(0));
        screen.consoles().get(1).tty().stdout().write("x");
        screen.tick();
        assertEquals("ab        ", display.getLine(0).toString(), "a hidden console is not copied");
    }

    @Test
    void inactive_screen_neither_draws_nor_takes_input() {
        display.write("legacy");
        screen.consoles().get(0).tty().stdout().write("x");
        screen.charTyped('a');
        assertEquals("legacy    ", line(0));
        assertTrue(screen.consoles().get(0).tty().stdin().read().isEmpty());
    }

    @Test
    void active_screen_mirrors_the_visible_console() {
        screen.activate();
        assertEquals("          ", line(0), "the display shows the (empty) console");
        screen.consoles().get(0).tty().stdout().write("one");
        screen.consoles().get(1).tty().stdout().write("two");
        assertEquals("one       ", line(0));
        assertEquals(3, display.getCursorX());

        assertTrue(screen.show(1));
        assertEquals("two       ", line(0));
        screen.consoles().get(0).tty().stdout().write("!");
        assertEquals("two       ", line(0), "hidden consoles render off screen");
        assertEquals("one!      ", screen.consoles().get(0).buffer().getLine(0).toString());
        assertFalse(screen.show(5));
    }

    @Test
    void each_console_has_its_own_palette() {
        screen.activate();
        var red = 15 - TerminalEmulator.RED; // palette entry of CC red
        screen.consoles().get(1).tty().stdout().write("\u001b]4;1;#102030\u0007");
        assertEquals(0x102030, screen.consoles().get(1).tty().paletteColour(1), "the TTY reports its device's palette");
        assertEquals(0xcc4c4c, display.getPalette().getRenderColours(red) & 0xffffff, "console 1 is not shown");

        assertTrue(screen.show(1));
        assertEquals(0x102030, display.getPalette().getRenderColours(red) & 0xffffff, "shown with the console");
        assertTrue(screen.show(0));
        assertEquals(0xcc4c4c, display.getPalette().getRenderColours(red) & 0xffffff);
        assertEquals(-1, new Tty(10, 3).paletteColour(1), "a virtual TTY has no palette");
    }

    @Test
    void input_goes_to_the_visible_console() {
        screen.activate();
        screen.show(2);
        screen.charTyped('h');
        screen.charTyped('i');
        screen.keyDown(KEY_ENTER, false);
        assertEquals("hi\n", readAll(screen.consoles().get(2).tty().stdin()));
        assertEquals("hi        ", line(0), "echo is shown");
        assertTrue(screen.consoles().get(0).tty().stdin().read().isEmpty());

        screen.paste("p\n");
        assertEquals("p\n", readAll(screen.consoles().get(2).tty().stdin()));
    }

    @Test
    void kitty_keyboard_flags_apply_in_raw_mode() {
        screen.activate();
        var tty = screen.consoles().get(0).tty();
        tty.stdout().write("\u001b[>11u"); // disambiguate, event types, all keys

        screen.keyDown(KEY_A + 23, false);
        screen.charTyped('x');
        screen.keyUp(KEY_A + 23);
        screen.keyDown(KEY_ENTER, false);
        assertEquals("x\n", readAll(tty.stdin()), "cooked mode edits lines with the legacy encoding");

        tty.setRaw(true);
        screen.keyDown(KEY_UP, false);
        screen.keyDown(KEY_UP, true);
        screen.keyUp(KEY_UP);
        assertEquals("\u001b[A\u001b[1;1:2A\u001b[1;1:3A", readAll(tty.stdin()), "raw mode: repeat and release");

        tty.stdout().write("\u001b[?u");
        assertEquals("\u001b[?11u", readAll(tty.stdin()), "the query is answered in the input");
    }

    @Test
    void ctrl_c_interrupts_the_visible_console() {
        var interrupted = new ArrayList<Integer>();
        screen.setOnInterrupt(interrupted::add);
        screen.activate();
        screen.show(1);
        screen.keyDown(KEY_LEFT_CONTROL, false);
        screen.keyDown(KEY_A + 2, false); // Ctrl+C
        screen.keyUp(KEY_A + 2);
        screen.keyUp(KEY_LEFT_CONTROL);
        assertEquals(List.of(screen.consoles().get(1).tty().id()), interrupted);

        // In raw mode it is just a key.
        screen.consoles().get(1).tty().setRaw(true);
        screen.keyDown(KEY_LEFT_CONTROL, false);
        screen.keyDown(KEY_A + 2, false);
        screen.keyUp(KEY_LEFT_CONTROL);
        assertEquals(1, interrupted.size());
        assertEquals("\u0003", readAll(screen.consoles().get(1).tty().stdin()));
    }

    @Test
    void alt_digit_switches_consoles() {
        screen.activate();
        screen.keyDown(KEY_LEFT_ALT, false);
        screen.keyDown(KEY_1 + 1, false); // Alt+2
        screen.charTyped('2');
        screen.keyUp(KEY_LEFT_ALT);
        assertEquals(1, screen.visible().index());
        assertTrue(screen.consoles().get(1).tty().stdin().read().isEmpty(), "the digit is not typed");

        screen.keyDown(KEY_LEFT_ALT, false);
        screen.keyDown(KEY_1 + 8, false); // Alt+9: no such console
        screen.keyUp(KEY_LEFT_ALT);
        assertEquals(1, screen.visible().index());
    }

    @Test
    void alt_digit_switches_without_a_character() {
        screen.activate();
        screen.keyDown(KEY_LEFT_ALT, false);
        screen.keyDown(KEY_1 + 1, false);
        assertEquals(0, screen.visible().index(), "waits for the character");
        screen.keyUp(KEY_1 + 1);
        assertEquals(1, screen.visible().index(), "the release switches");

        screen.keyDown(KEY_1, false);
        screen.tick();
        assertEquals(1, screen.visible().index(), "a character may still come in the next tick");
        screen.tick();
        assertEquals(0, screen.visible().index());
        screen.keyUp(KEY_1);
        screen.keyUp(KEY_LEFT_ALT);
    }

    @Test
    void option_digit_types_text() {
        screen.activate();
        screen.consoles().get(0).tty().setRaw(true);
        screen.keyDown(KEY_LEFT_ALT, false);
        screen.keyDown(KEY_1 + 7, false); // macOS German: Option+8 = {
        screen.charTyped('{', true);
        screen.keyUp(KEY_1 + 7);
        screen.keyUp(KEY_LEFT_ALT);
        assertEquals(0, screen.visible().index(), "no switch");
        assertEquals("{", readAll(screen.consoles().get(0).tty().stdin()));
    }

    @Test
    void single_console_screen_types_alt_digits() {
        var single = new Screen(new Terminal(10, 3, false), 1);
        single.activate();
        single.consoles().get(0).tty().setRaw(true);
        single.keyDown(KEY_LEFT_ALT, false);
        single.keyDown(KEY_1, false);
        single.charTyped('1');
        single.keyUp(KEY_LEFT_ALT);
        assertEquals("\u001b1", readAll(single.consoles().get(0).tty().stdin()), "Alt+1 is typed, not a switch");
    }

    @Test
    void mouse_reports_when_requested() {
        screen.activate();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        screen.mouse(InputEncoder.Mouse.PRESS, 1, 6, 18);
        assertTrue(console.tty().stdin().read().isEmpty(), "not requested");
        console.tty().stdout().write("\u001b[?1000;1006h");
        screen.mouse(InputEncoder.Mouse.PRESS, 1, 6, 18);
        assertEquals("\u001b[<0;2;3M", readAll(console.tty().stdin()));
        assertFalse(console.tty().mousePixels());
    }

    @Test
    void mouse_reports_in_pixels_when_requested() {
        screen.activate();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        console.tty().stdout().write("\u001b[?1002;1016h");
        assertTrue(console.tty().mousePixels());
        screen.mouse(InputEncoder.Mouse.PRESS, 1, 7, 20);
        screen.mouse(InputEncoder.Mouse.DRAG, 1, 8, 20);
        screen.mouse(InputEncoder.Mouse.RELEASE, 1, 8, 20);
        assertEquals("\u001b[<0;8;21M\u001b[<32;9;21M\u001b[<0;9;21m", readAll(console.tty().stdin()));
        // With a framebuffer shown too.
        var framebuffer = console.tty().openFramebuffer();
        assertNotNull(framebuffer);
        screen.mouse(InputEncoder.Mouse.PRESS, 3, 0, 0);
        assertEquals("\u001b[<1;1;1M", readAll(console.tty().stdin()));
    }

    @Test
    void mouse_moves_only_with_any_event_tracking() {
        screen.activate();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        console.tty().stdout().write("\u001b[?1002;1006h");
        screen.mouse(InputEncoder.Mouse.MOVE, 0, 6, 9); // 1002 reports no moves
        console.tty().stdout().write("\u001b[?1003;1016h");
        screen.mouse(InputEncoder.Mouse.MOVE, 0, 6, 9);
        screen.mouse(InputEncoder.Mouse.MOVE, 0, 6, 9);
        screen.mouse(InputEncoder.Mouse.MOVE, 0, 7, 9);
        assertEquals("\u001b[<35;7;10M\u001b[<35;8;10M", readAll(console.tty().stdin()), "one report per pixel");
    }

    @Test
    void mouse_motion_is_shown_with_the_console() {
        screen.activate();
        screen.consoles().get(1).tty().stdout().write("\u001b[?1003h");
        assertFalse(display.getMouseMotion(), "console 1 is not shown");
        assertTrue(screen.show(1));
        assertTrue(display.getMouseMotion());
        assertTrue(display.getMouseReporting());
        assertTrue(screen.show(0));
        assertFalse(display.getMouseMotion());
    }

    @Test
    void reset_recreates_and_deactivates() {
        screen.activate();
        var before = screen.consoles().get(0);
        screen.reset();
        assertFalse(screen.isActive());
        assertNotSame(before, screen.consoles().get(0));
        assertEquals(0, screen.visible().index());
    }

    @Test
    void paste_is_bracketed_only_when_asked() {
        screen.activate();
        var tty = screen.consoles().get(0).tty();
        tty.setRaw(true);
        screen.paste("a\nb");
        assertEquals("a\rb", readAll(tty.stdin()), "as typed");
        tty.stdout().write("\u001b[?2004h");
        screen.paste("c");
        assertEquals("\u001b[200~c\u001b[201~", readAll(tty.stdin()));
    }

    @Test
    void mouse_reporting_is_shown_with_the_console() {
        screen.activate();
        screen.consoles().get(1).tty().stdout().write("\u001b[?1000h");
        assertFalse(display.getMouseReporting(), "console 1 is not shown");
        assertTrue(screen.show(1));
        assertTrue(display.getMouseReporting());
        assertTrue(screen.show(0));
        assertFalse(display.getMouseReporting());
    }

    // ── Framebuffer (#91) ────────────────────────────────────────────────────────

    /** A pixel of the display after the next server tick, or -1 while it shows text. */
    private int pixel(int x, int y) {
        screen.tick();
        var pixels = display.getPixels();
        return pixels == null ? -1 : pixels[y * display.pixelWidth() + x];
    }

    @Test
    void a_framebuffer_hides_the_tty_until_it_is_closed() {
        screen.activate();
        var console = screen.consoles().get(0);
        console.tty().stdout().write("shell");
        assertEquals("shell     ", line(0));
        assertEquals(-1, pixel(0, 0), "text, no pixels");

        var framebuffer = console.tty().openFramebuffer();
        assertNotNull(framebuffer);
        assertNull(console.tty().openFramebuffer(), "one holder at a time");
        assertEquals(60, framebuffer.width(), "6 pixels per column");
        assertEquals(27, framebuffer.height(), "9 pixels per row");
        assertEquals(0, pixel(0, 0), "the framebuffer starts black");
        assertFalse(display.getCursorBlink(), "no cursor");

        framebuffer.setPixels(-1, 0, 3, 1, ByteBuffer.wrap(new byte[]{ 9, 1, 2 }), 3);
        framebuffer.fill(58, 25, 5, 9, 14);
        console.tty().stdout().write("\r\nmeanwhile");
        assertEquals(1, pixel(0, 0), "clipped on the left");
        assertEquals(2, pixel(1, 0));
        assertEquals(14, pixel(59, 26));
        assertEquals(0, pixel(57, 26));
        assertThrows(IllegalArgumentException.class, () -> framebuffer.fill(0, 0, 1, 1, 16));
        assertThrows(IllegalArgumentException.class,
            () -> framebuffer.setPixels(0, 0, 2, 2, ByteBuffer.wrap(new byte[3]), 2), "too short");

        framebuffer.close();
        assertTrue(framebuffer.isClosed());
        assertEquals(-1, pixel(0, 0), "text again");
        assertEquals("shell     ", line(0), "the TTY shows what it rendered meanwhile");
        assertEquals("meanwhile ", line(1));
        framebuffer.fill(0, 0, 1, 1, 3);
        assertEquals(-1, pixel(0, 0), "a closed framebuffer draws nothing");
        assertNotNull(console.tty().openFramebuffer(), "free again");
    }

    @Test
    void a_framebuffer_follows_the_display_size() {
        screen.activate();
        var framebuffer = screen.consoles().get(0).tty().openFramebuffer();
        assertNotNull(framebuffer);
        framebuffer.fill(0, 0, 60, 27, 5);
        framebuffer.resize(4, 2);
        assertEquals(24, framebuffer.width());
        assertEquals(18, framebuffer.height());
        assertArrayEquals(new byte[]{ 0, 0 }, framebuffer.getPixels(0, 0, 2, 1), "blank after a resize");
    }

    @Test
    void a_framebuffer_has_its_own_palette() {
        screen.activate();
        var console = screen.consoles().get(0);
        var red = 15 - TerminalEmulator.RED;
        var framebuffer = console.tty().openFramebuffer();
        assertNotNull(framebuffer);
        assertEquals(0xcc4c4c, framebuffer.paletteColour(red), "starts with the TTY's");
        framebuffer.setPaletteColour(red, 0x102030);
        screen.tick();
        assertEquals(0x102030, display.getPalette().getRenderColours(red) & 0xffffff);
        assertEquals(0xcc4c4c, console.tty().paletteColour(red), "the TTY's palette is unchanged");
        framebuffer.close();
        assertEquals(0xcc4c4c, display.getPalette().getRenderColours(red) & 0xffffff);
    }

    @Test
    void a_framebuffer_belongs_to_its_console() {
        screen.activate();
        var first = screen.consoles().get(0).tty().openFramebuffer();
        var second = screen.consoles().get(1).tty().openFramebuffer();
        assertNotNull(first);
        assertNotNull(second, "every console has a framebuffer of its own");
        first.fill(0, 0, 1, 1, 3);
        second.fill(0, 0, 1, 1, 4);
        screen.consoles().get(2).tty().stdout().write("two");
        assertEquals(3, pixel(0, 0));

        assertTrue(screen.show(1));
        assertEquals(4, pixel(0, 0));
        first.fill(1, 0, 1, 1, 5);
        assertEquals(0, pixel(1, 0), "a hidden console's framebuffer is not shown");
        assertTrue(screen.show(2));
        assertEquals(-1, pixel(0, 0), "a console without one shows its TTY");
        assertEquals("two       ", line(0));
        assertTrue(screen.show(0));
        assertEquals(3, pixel(0, 0), "shown again with its console");
        assertEquals(5, pixel(1, 0), "with what was drawn while hidden");

        first.setShown(false);
        assertEquals(-1, pixel(0, 0), "the TTY while the holder is stopped");
        first.setShown(true);
        assertEquals(3, pixel(0, 0));

        screen.reset();
        assertTrue(first.isClosed(), "a reboot closes it");
        assertTrue(second.isClosed());
    }

    @Test
    void a_framebuffer_takes_the_scrollback_keys_away() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        assertNotNull(console.tty().openFramebuffer());
        shift(screen, KEY_UP);
        assertEquals(0, console.scrollOffset());
        assertFalse(readAll(console.tty().stdin()).isEmpty(), "the program gets the key");
    }

    @Test
    void a_virtual_tty_has_no_framebuffer() {
        var tty = new Tty(10, 3);
        assertFalse(tty.hasFramebuffer());
        assertNull(tty.openFramebuffer());
    }

    // ── Scrollback ───────────────────────────────────────────────────────────────

    /** A screen of 10×4 whose consoles keep 20 rows, showing rows 0–9 written to console 0 (6–9 on screen). */
    private Screen scrolled() {
        var screen = shownScreen = new Screen(display4, 2, 20);
        screen.activate();
        var out = screen.consoles().get(0).tty().stdout();
        for (var i = 0; i < 10; i++) out.write((i == 0 ? "" : "\n") + "row " + i);
        return screen;
    }

    private final Terminal display4 = new Terminal(10, 4, true);
    private Screen shownScreen = screen;

    /** The rows of {@link #display4} after the next server tick. */
    private List<String> shown() {
        shownScreen.tick();
        var rows = new ArrayList<String>();
        for (var y = 0; y < display4.getHeight(); y++) rows.add(display4.getLine(y).toString());
        return rows;
    }

    private static void shift(Screen screen, int key) {
        screen.keyDown(KEY_LEFT_SHIFT, false);
        screen.keyDown(key, false);
        screen.keyUp(key);
        screen.keyUp(KEY_LEFT_SHIFT);
    }

    @Test
    void shift_keys_scroll_through_the_scrollback() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        assertEquals(List.of("row 6     ", "row 7     ", "row 8     ", "row 9     "), shown());

        shift(screen, KEY_UP);
        assertEquals(1, console.scrollOffset());
        assertEquals(List.of("row 5 [+1]", "row 6     ", "row 7     ", "row 8     "), shown(), "with an indicator");
        assertEquals("ffff", display4.getTextColourLine(0).toString().substring(6), "black on yellow");
        assertEquals("4444", display4.getBackgroundColourLine(0).toString().substring(6));
        assertFalse(display4.getCursorBlink(), "no cursor while scrolled back");

        shift(screen, KEY_PAGE_UP);
        assertEquals(3, console.scrollOffset(), "half a screen");
        assertEquals("row 3 [+3]", shown().get(0));
        shift(screen, KEY_HOME);
        assertEquals(6, console.scrollOffset(), "the oldest row");
        assertEquals(List.of("row 0 [+6]", "row 1     ", "row 2     ", "row 3     "), shown());
        shift(screen, KEY_UP);
        assertEquals(6, console.scrollOffset(), "not past it");
        shift(screen, KEY_PAGE_DOWN);
        assertEquals(4, console.scrollOffset());
        shift(screen, KEY_DOWN);
        assertEquals(3, console.scrollOffset());
        shift(screen, KEY_END);
        assertEquals(0, console.scrollOffset());
        assertEquals(List.of("row 6     ", "row 7     ", "row 8     ", "row 9     "), shown());

        assertTrue(console.tty().stdin().read().isEmpty(), "the program sees none of these keys");
    }

    @Test
    void other_input_returns_to_the_bottom() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        shift(screen, KEY_PAGE_UP);
        screen.keyDown(KEY_LEFT_SHIFT, false);
        screen.keyUp(KEY_LEFT_SHIFT);
        assertEquals(2, console.scrollOffset(), "a modifier alone stays");

        screen.keyDown(KEY_A, false);
        screen.charTyped('a');
        screen.keyUp(KEY_A);
        assertEquals(0, console.scrollOffset());
        assertEquals("row 6     ", shown().get(0));
        assertEquals("a", readAll(console.tty().stdin()), "the key still goes to the program");

        shift(screen, KEY_UP);
        screen.paste("p");
        assertEquals(0, console.scrollOffset(), "a paste too");
    }

    @Test
    void the_view_stays_while_output_arrives() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        shift(screen, KEY_UP);
        assertEquals("row 5 [+1]", shown().get(0));
        console.tty().stdout().write("\nrow 10\nrow 11");
        assertEquals(3, console.scrollOffset());
        assertEquals(List.of("row 5 [+3]", "row 6     ", "row 7     ", "row 8     "), shown());

        for (var i = 12; i < 40; i++) console.tty().stdout().write("\nrow " + i);
        assertEquals(20, console.scrollOffset(), "up to the oldest row kept");
        assertEquals("row 1[+20]", shown().get(0), "row 16, under the indicator");
    }

    @Test
    void the_wheel_scrolls_unless_a_program_has_the_mouse() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        screen.mouse(InputEncoder.Mouse.SCROLL, -1, 1, 1);
        assertEquals(Screen.WHEEL_ROWS, console.scrollOffset());
        screen.mouse(InputEncoder.Mouse.SCROLL, 1, 1, 1);
        assertEquals(0, console.scrollOffset());
        assertTrue(console.tty().stdin().read().isEmpty());

        console.tty().stdout().write("\u001b[?1000;1006h");
        screen.mouse(InputEncoder.Mouse.SCROLL, -1, 6, 18);
        assertEquals(0, console.scrollOffset());
        assertEquals("\u001b[<64;2;3M", readAll(console.tty().stdin()), "reported to the program");
    }

    @Test
    void erase_saved_lines_clears_the_view() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        shift(screen, KEY_PAGE_UP);
        console.tty().stdout().write("\u001b[3J");
        assertEquals(0, console.scrollOffset());
        assertEquals("row 6     ", shown().get(0));
        shift(screen, KEY_UP);
        assertEquals(0, console.scrollOffset(), "nothing to scroll back to");
    }

    @Test
    void the_alternate_screen_has_no_scrollback() {
        var screen = scrolled();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        shift(screen, KEY_UP);
        console.tty().stdout().write("\u001b[?1049h");
        assertEquals(0, console.scrollOffset(), "entering it returns to the bottom");

        shift(screen, KEY_UP);
        assertEquals(0, console.scrollOffset());
        assertEquals("\u001b[1;2A", readAll(console.tty().stdin()), "Shift+Up goes to the program");

        screen.mouse(InputEncoder.Mouse.SCROLL, -1, 1, 1);
        assertEquals("\u001b[A".repeat(Screen.WHEEL_ROWS), readAll(console.tty().stdin()), "alternate scroll");
        screen.mouse(InputEncoder.Mouse.SCROLL, 1, 1, 1);
        assertEquals("\u001b[B".repeat(Screen.WHEEL_ROWS), readAll(console.tty().stdin()));
        console.tty().stdout().write("\u001b[?1007l");
        screen.mouse(InputEncoder.Mouse.SCROLL, 1, 1, 1);
        assertTrue(console.tty().stdin().read().isEmpty(), "switched off");

        console.tty().stdout().write("\u001b[?1049l");
        shift(screen, KEY_UP);
        assertEquals(1, console.scrollOffset(), "the normal screen's scrollback is still there");
    }

    @Test
    void each_console_keeps_its_own_view() {
        var screen = scrolled();
        shift(screen, KEY_UP);
        assertTrue(screen.show(1));
        assertEquals("          ", shown().get(0), "console 1 is at its bottom");
        assertTrue(screen.show(0));
        assertEquals("row 5 [+1]", shown().get(0));
    }

    @Test
    void without_scrollback_the_keys_go_to_the_program() {
        var screen = shownScreen = new Screen(display4, 1, 0);
        screen.activate();
        var console = screen.consoles().get(0);
        console.tty().setRaw(true);
        for (var i = 0; i < 10; i++) console.tty().stdout().write("\n");
        shift(screen, KEY_PAGE_UP);
        assertEquals("\u001b[5;2~", readAll(console.tty().stdin()));
        screen.mouse(InputEncoder.Mouse.SCROLL, -1, 1, 1);
        assertEquals(0, console.scrollOffset());
    }
}
