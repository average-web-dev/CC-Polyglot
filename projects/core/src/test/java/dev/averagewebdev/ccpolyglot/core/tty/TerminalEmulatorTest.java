// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TerminalEmulatorTest {
    private final Terminal terminal = new Terminal(10, 3, true);
    private final TerminalEmulator emulator = new TerminalEmulator(terminal);

    private String line(int y) {
        return terminal.getLine(y).toString();
    }

    private String fg(int y) {
        return terminal.getTextColourLine(y).toString();
    }

    private String bg(int y) {
        return terminal.getBackgroundColourLine(y).toString();
    }

    private void assertCursor(int x, int y) {
        assertCursor(x, y, "cursor");
    }

    private void assertCursor(int x, int y, String message) {
        assertEquals(x, terminal.getCursorX(), message + ": x");
        assertEquals(y, terminal.getCursorY(), message + ": y");
    }

    @Test
    void text_wraps_with_pending_wrap_and_scrolls() {
        emulator.writeOut("0123456789");
        assertCursor(10, 0); // pending wrap: still on the first row
        emulator.writeOut("ab");
        assertEquals("0123456789", line(0));
        assertEquals("ab        ", line(1));
        emulator.writeOut("\ncd\nef");
        assertEquals("ab        ", line(0), "scrolled");
        assertEquals("cd        ", line(1));
        assertEquals("ef        ", line(2));
        assertCursor(2, 2);
    }

    @Test
    void carriage_return_tab_and_backspace() {
        emulator.writeOut("abc\rX\tY");
        assertEquals("X       Y ", line(0), "a tab writes spaces up to the next stop");
        emulator.writeOut("\b\bZ");
        assertEquals("X      ZY ", line(0));

        emulator.writeOut("\r\n\b");
        assertCursor(9, 0); // backspace at column 0 goes to the end of the previous row
    }

    @Test
    void sgr_colours() {
        emulator.writeOut("\u001b[31ma\u001b[42mb\u001b[0mc\u001b[38;5;12md\u001b[94;105me");
        assertEquals("abcde", line(0).substring(0, 5));
        // a: red on black; b: red on green; c: reset; d: 256-colour 12 (light blue); e: bright blue on bright magenta.
        assertEquals("ee033", fg(0).substring(0, 5));
        assertEquals("fdff2", bg(0).substring(0, 5));
    }

    @Test
    void ansi_colours_name_every_cc_colour() {
        var seen = new HashSet<Integer>();
        for (var colour : TerminalEmulator.ANSI_COLOURS) seen.add(colour);
        assertEquals(16, seen.size(), "one CC colour per ANSI index");

        emulator.writeOut("\u001b[33ma\u001b[96mb\u001b[38;5;3mc\u001b[38;5;14md");
        assertEquals("c1c1", fg(0).substring(0, 4), "yellow is brown (VGA), bright cyan is orange");
    }

    @Test
    void kitty_keyboard_flags() {
        var replies = new StringBuilder();
        emulator.setReplyTo(replies::append);
        assertEquals(0, emulator.keyboardFlags());
        emulator.writeOut("\u001b[>1u\u001b[>11u");
        assertEquals(11, emulator.keyboardFlags(), "the last push applies");
        emulator.writeOut("\u001b[?u");
        assertEquals("\u001b[?11u", replies.toString(), "the query is answered in the input");
        emulator.writeOut("\u001b[=4;2u");
        assertEquals(15, emulator.keyboardFlags(), "mode 2 sets bits");
        emulator.writeOut("\u001b[=1;3u");
        assertEquals(14, emulator.keyboardFlags(), "mode 3 clears bits");
        emulator.writeOut("\u001b[=2u");
        assertEquals(2, emulator.keyboardFlags(), "mode 1 replaces");
        emulator.writeOut("\u001b[<u");
        assertEquals(1, emulator.keyboardFlags(), "pop");
        emulator.writeOut("\u001b[<5u");
        assertEquals(0, emulator.keyboardFlags(), "popping too many empties the stack");
        emulator.writeOut("\u001b[>31u\u001bc");
        assertEquals(0, emulator.keyboardFlags(), "a reset clears the flags");
        assertEquals("", line(0).trim(), "nothing is printed");
    }

    @Test
    void truecolor_and_256_colours_take_the_nearest_palette_colour() {
        emulator.writeOut("\u001b[38;2;204;76;76ma\u001b[48;2;255;255;255mb\u001b[0;38:2::51:102:204mc\u001b[38:2:240:240:240md");
        assertEquals("eeb0", fg(0).substring(0, 4), "red, red, blue, white");
        assertEquals("f0ff", bg(0).substring(0, 4), "white background for b only");

        emulator.writeOut("\r\u001b[0;38;5;196ma\u001b[38;5;232mb\u001b[38;5;231mc\u001b[38;5;256md");
        assertEquals("ef00", fg(0).substring(0, 4), "cube red, grey ramp black, cube white; 256 is out of range");
    }

    @Test
    void truecolor_follows_the_palette() {
        emulator.writeOut("\u001b[38;2;255;240;0ma");
        assertEquals("1", fg(0).substring(0, 1), "the default palette has no such yellow: orange is nearest");
        emulator.writeOut("\u001b]4;11;#fff000\u001b\\\u001b[38;2;255;240;0mb");
        assertEquals("4", fg(0).substring(1, 2), "ANSI 11 (CC yellow) now shows it");
    }

    @Test
    void underline_colour_and_other_colon_groups_are_ignored() {
        emulator.writeOut("\u001b[58;2;31;32;33ma\u001b[4:3;58:2::1:2:3mb");
        assertEquals("00", fg(0).substring(0, 2), "the default colour stays");
    }

    @Test
    void every_sextant_maps_onto_its_own_pattern() {
        var seen = new HashSet<Integer>();
        for (var cp = 0x1FB00; cp <= 0x1FB3B; cp++) seen.add(TerminalEmulator.mosaicPattern(cp));
        assertEquals(60, seen.size());
        for (var pattern = 1; pattern <= 62; pattern++) {
            if (pattern != 21 && pattern != 42) assertTrue(seen.contains(pattern), "pattern " + pattern);
        }
        assertEquals(21, TerminalEmulator.mosaicPattern('▌'));
        assertEquals(42, TerminalEmulator.mosaicPattern('▐'));
        assertEquals(63, TerminalEmulator.mosaicPattern('█'));
        assertEquals(-1, TerminalEmulator.mosaicPattern('a'));
    }

    @Test
    void mosaic_characters_become_cc_block_characters() {
        // 🬀 (top left), 🬻 (all but the top left), █, ▌, ▀, ▄, then plain text.
        emulator.writeOut("\u001b[38;6;14;48;6;11m🬀🬻█▌▀▄\u001b[0mx");
        assertEquals("\u0081\u0081\u0080\u0095\u008f\u008fx", line(0).substring(0, 7));
        assertEquals("ebbeeb0", fg(0).substring(0, 7),
            "patterns with the bottom right pixel are drawn inverted with the colours swapped");
        assertEquals("beebbef", bg(0).substring(0, 7));
        assertCursor(7, 0);
    }

    @Test
    void a_sextant_split_across_writes() {
        emulator.writeOut("a\uD83E");
        emulator.writeOut("\uDF00b");
        assertEquals("a\u0081b", line(0).substring(0, 3));
        assertCursor(3, 0);
    }

    @Test
    void cc_colour_extension() {
        emulator.writeOut("\u001b[38;6;12;48;6;4ma\u001b[38;6;16mb");
        assertEquals("cc", fg(0).substring(0, 2), "brown; 16 is ignored");
        assertEquals("44", bg(0).substring(0, 2), "yellow background");
    }

    @Test
    void stderr_is_red_and_restores_the_colour() {
        emulator.writeOut("\u001b[32m");
        emulator.writeErr("e\u001b[0mf");
        emulator.writeOut("g");
        assertEquals("efg", line(0).substring(0, 3));
        assertEquals("eed", fg(0).substring(0, 3), "stderr defaults to red, stdout keeps green");
    }

    @Test
    void cursor_movement() {
        emulator.writeOut("\u001b[2;5HX\u001b[AY\u001b[3DZ\u001b[1GW\u001b[sQ\u001b[3;9Hq\u001b[uR");
        assertEquals("WR Z Y    ", line(0), "Q was overwritten by R at the restored position");
        assertEquals("    X     ", line(1));
        assertEquals("        q ", line(2));
        assertCursor(2, 0);
    }

    @Test
    void erase_line_and_screen() {
        emulator.writeOut("0123456789abcdefghijABCDEFGHIJ");
        emulator.writeOut("\u001b[2;5H\u001b[K");
        assertEquals("abcd      ", line(1));
        emulator.writeOut("\u001b[1K");
        assertEquals("          ", line(1));
        emulator.writeOut("\u001b[1;3H\u001b[1J");
        assertEquals("   3456789", line(0));
        emulator.writeOut("\u001b[2J");
        assertEquals("          ", line(2));
    }

    @Test
    void sequences_split_across_writes() {
        emulator.writeOut("a\u001b");
        emulator.writeOut("[3");
        emulator.writeOut("1mb");
        assertEquals("ab", line(0).substring(0, 2));
        assertEquals("0e", fg(0).substring(0, 2));
    }

    @Test
    void blit_sequence() {
        emulator.writeOut("\u001b[2;2H\u001bPcc-blit;0e1;f0f;a;b\u001b\\c");
        assertEquals(" a;bc     ", line(1));
        assertEquals("0e10", fg(1).substring(1, 5));
        assertEquals("f0ff", bg(1).substring(1, 5));
        assertCursor(5, 1);
    }

    @Test
    void malformed_blit_is_ignored() {
        emulator.writeOut("\u001bPcc-blit;00;f;ab\u001b\\x");
        assertEquals("x         ", line(0));
    }

    @Test
    void private_modes() {
        emulator.writeOut("\u001b[?25h");
        assertTrue(terminal.getCursorBlink());
        emulator.writeOut("\u001b[?25l\u001b[?1002;1006h");
        assertFalse(terminal.getCursorBlink());
        assertEquals(TerminalEmulator.MouseMode.DRAG, emulator.mouseMode());
        assertEquals(TerminalEmulator.MouseEncoding.SGR, emulator.mouseEncoding());
        emulator.writeOut("\u001b[?1002l");
        assertEquals(TerminalEmulator.MouseMode.NONE, emulator.mouseMode());
    }

    @Test
    void sgr_pixels_mouse_mode() {
        emulator.writeOut("\u001b[?1002;1006;1016h");
        assertEquals(TerminalEmulator.MouseEncoding.SGR_PIXELS, emulator.mouseEncoding(), "the last encoding wins");
        assertEquals("\u001b[?1002h\u001b[?1016h", emulator.modes());
        emulator.writeOut("\u001b[?1006l");
        assertEquals(TerminalEmulator.MouseEncoding.SGR_PIXELS, emulator.mouseEncoding(), "resetting another one");
        emulator.writeOut("\u001b[?1016l");
        assertEquals(TerminalEmulator.MouseEncoding.X10, emulator.mouseEncoding());
        emulator.writeOut("\u001b[?1016h\u001bc");
        assertEquals(TerminalEmulator.MouseEncoding.X10, emulator.mouseEncoding(), "a reset");
    }

    @Test
    void reset_clears_and_homes() {
        emulator.writeOut("\u001b[?1000habc\u001b[31m\u001bc");
        assertEquals("          ", line(0));
        assertCursor(0, 0);
        assertEquals(TerminalEmulator.MouseMode.NONE, emulator.mouseMode());
        emulator.writeOut("x");
        assertEquals('0', fg(0).charAt(0));
    }

    @Test
    void monochrome_terminal_ignores_colours() {
        var mono = new Terminal(5, 1, false);
        var emu = new TerminalEmulator(mono);
        emu.writeOut("\u001b[31ma");
        emu.writeErr("b");
        assertEquals("00", mono.getTextColourLine(0).toString().substring(0, 2));
    }

    @Test
    void attached_tty_renders_output_and_echo() {
        var tty = new Tty(10, 3);
        emulator.attach(tty);
        tty.stdout().write("$ ");
        tty.input("ls\r");
        assertEquals("$ ls      ", line(0));
        assertCursor(0, 1);
    }

    @Test
    void osc_4_sets_palette_entries() {
        assertEquals(0xcc4c4c, emulator.paletteColour(1), "the default: CC red");
        emulator.writeOut("\u001b]4;1;rgb:ff/00/80\u001b\\");
        assertEquals(0xff0080, emulator.paletteColour(1));
        assertEquals(0xff0080, terminal.getPalette().getRenderColours(15 - TerminalEmulator.RED) & 0xffffff,
            "the CC colour the index shows changed");

        // Several pairs, 1 and 4 digits per channel, #rgb forms, BEL as terminator.
        emulator.writeOut("\u001b]4;0;rgb:f/0/0;2;rgb:ffff/8080/0000\u0007\u001b]4;3;#123456;4;#fff\u0007");
        assertEquals(0xff0000, emulator.paletteColour(0));
        assertEquals(0xff8000, emulator.paletteColour(2));
        assertEquals(0x123456, emulator.paletteColour(3));
        assertEquals(0xffffff, emulator.paletteColour(4));

        // Split across writes, completed by the next one.
        emulator.writeOut("\u001b]4;5;rgb:01/");
        emulator.writeOut("02/03\u001b\\x");
        assertEquals(0x010203, emulator.paletteColour(5));
        assertEquals("x", line(0).trim(), "nothing of the sequence is printed");

        // Invalid entries are skipped.
        emulator.writeOut("\u001b]4;16;#000000;6;nope;7;rgb:1/2\u0007");
        assertEquals(0x4c99b2, emulator.paletteColour(6), "not a colour: unchanged");
        assertEquals(0x999999, emulator.paletteColour(7), "two channels: unchanged");
    }

    @Test
    void osc_104_and_reset_restore_the_palette() {
        emulator.writeOut("\u001b]4;1;#000000;4;#000000;15;#000000\u0007");
        emulator.writeOut("\u001b]104;1\u0007");
        assertEquals(0xcc4c4c, emulator.paletteColour(1));
        assertEquals(0x000000, emulator.paletteColour(4));
        emulator.writeOut("\u001b]104\u0007");
        assertEquals(0x3366cc, emulator.paletteColour(4));
        assertEquals(0xf0f0f0, emulator.paletteColour(15));

        emulator.writeOut("\u001b]4;1;#000000\u0007\u001bc");
        assertEquals(0xcc4c4c, emulator.paletteColour(1), "ESC c resets the palette");
    }

    @Test
    void bracketed_paste_and_mouse_reporting_modes() {
        assertFalse(emulator.bracketedPaste());
        emulator.writeOut("\u001b[?2004h");
        assertTrue(emulator.bracketedPaste());
        emulator.writeOut("\u001b[?2004l");
        assertFalse(emulator.bracketedPaste());

        assertFalse(terminal.getMouseReporting());
        emulator.writeOut("\u001b[?1002h");
        assertTrue(terminal.getMouseReporting(), "the terminal tells the client that the program wants the mouse");
        emulator.writeOut("\u001b[?1002l");
        assertFalse(terminal.getMouseReporting());

        assertFalse(terminal.getMouseMotion());
        emulator.writeOut("\u001b[?1003h");
        assertTrue(terminal.getMouseMotion(), "the client sends moves only for any-event tracking");
        assertEquals(TerminalEmulator.MouseMode.ANY, emulator.mouseMode());
        emulator.writeOut("\u001b[?1002h");
        assertTrue(terminal.getMouseReporting());
        assertFalse(terminal.getMouseMotion(), "1002 replaces 1003");
        emulator.writeOut("\u001b[?1003h\u001b[?1002;1003;1006;1016l");
        assertFalse(terminal.getMouseReporting());
        assertFalse(terminal.getMouseMotion());

        emulator.writeOut("\u001b[?2004h\u001b[?1003h\u001bc");
        assertFalse(emulator.bracketedPaste(), "ESC c resets both");
        assertFalse(terminal.getMouseReporting());
        assertFalse(terminal.getMouseMotion());
    }
    @Test
    void alternate_screen_hides_and_restores_the_normal_screen() {
        emulator.writeOut("shell $\u001b[34m");
        terminal.setCursorBlink(true);
        emulator.writeOut("\u001b[?1049h");
        assertTrue(emulator.alternateScreen());
        assertEquals("          ", line(0), "the alternate screen starts cleared");
        emulator.writeOut("\u001b[H\u001b[?25l\u001b[31;47meditor\u001b[3;1Hbottom");
        assertEquals("editor    ", line(0));

        emulator.writeOut("\u001b[?1049l");
        assertFalse(emulator.alternateScreen());
        assertEquals("shell $   ", line(0), "the shell's output is back");
        assertEquals("          ", line(2));
        assertCursor(7, 0);
        assertTrue(terminal.getCursorBlink(), "the cursor blinks again");
        assertEquals(TerminalEmulator.BLUE, terminal.getTextColour(), "the colours are the shell's again");
        assertEquals(TerminalEmulator.BLACK, terminal.getBackgroundColour());

        emulator.writeOut("\u001b[?1049l");
        assertEquals("shell $   ", line(0), "leaving twice changes nothing");
        emulator.writeOut("\u001b[?1049h\u001bc");
        assertFalse(emulator.alternateScreen(), "ESC c leaves it too");
    }

    @Test
    void unknown_osc_sequences_are_swallowed() {
        emulator.writeOut("a\u001b]0;window title\u0007b\u001b]52;c;Zm9v\u001b\\c");
        assertEquals("abc       ", line(0));
    }

    // ── Scrollback ───────────────────────────────────────────────────────────────

    private static String text(TerminalEmulator.Line line) {
        return line.text();
    }

    @Test
    void no_scrollback_by_default() {
        emulator.writeOut("a\nb\nc\nd\n");
        assertEquals(0, emulator.scrollbackSize());
        assertEquals(0, emulator.scrolledOff());
    }

    @Test
    void rows_that_scroll_off_the_top_are_kept_with_their_colours() {
        emulator.setScrollbackLimit(3);
        emulator.writeOut("\u001b[31ma\u001b[0m\nb\nc");
        assertEquals(0, emulator.scrollbackSize(), "nothing scrolled yet");
        emulator.writeOut("\nd");
        var kept = emulator.scrollback();
        assertEquals(1, kept.size());
        assertEquals("a         ", kept.get(0).text());
        assertEquals("e000000000", kept.get(0).textColour(), "the colours are kept");
        assertEquals("ffffffffff", kept.get(0).backgroundColour());

        emulator.writeOut("\n0123456789xy\ne\nf"); // wrapping scrolls too
        assertEquals(List.of("c         ", "d         ", "0123456789"),
            emulator.scrollback().stream().map(TerminalEmulatorTest::text).toList(), "at most the limit, oldest first");
        assertEquals(5, emulator.scrolledOff(), "counts the dropped rows too");

        emulator.setScrollbackLimit(1);
        assertEquals(List.of("0123456789"), emulator.scrollback().stream().map(TerminalEmulatorTest::text).toList());
    }

    @Test
    void erase_saved_lines_empties_the_scrollback_only() {
        emulator.setScrollbackLimit(10);
        emulator.writeOut("a\nb\nc\nd");
        assertEquals(1, emulator.scrollbackSize());
        emulator.writeOut("\u001b[3J");
        assertEquals(0, emulator.scrollbackSize());
        assertEquals("d         ", line(2), "the screen stays");

        emulator.writeOut("\ne\u001bc");
        assertEquals(0, emulator.scrollbackSize(), "ESC c empties it too");
    }

    @Test
    void the_alternate_screen_keeps_no_scrollback() {
        emulator.setScrollbackLimit(10);
        emulator.writeOut("\u001b[?1049h1\n2\n3\n4\n5");
        assertEquals(0, emulator.scrollbackSize());
        emulator.writeOut("\u001b[?1049l\n\n\n");
        assertEquals(1, emulator.scrollbackSize(), "the normal screen keeps its own again");
    }

    @Test
    void alternate_scroll_mode() {
        assertTrue(emulator.alternateScroll(), "on by default");
        assertEquals("", emulator.modes());
        emulator.writeOut("\u001b[?1007l");
        assertFalse(emulator.alternateScroll());
        assertEquals("\u001b[?1007l", emulator.modes(), "given back to a continued program");
        emulator.writeOut("\u001b[?1007h");
        assertTrue(emulator.alternateScroll());
        emulator.writeOut("\u001b[?1007l\u001bc");
        assertTrue(emulator.alternateScroll(), "ESC c switches it on again");
    }

    // ── Scroll regions and editing (#57) ─────────────────────────────────────────

    /** A 10×5 terminal with the rows "0" to "4". */
    private static TerminalEmulator rows(Terminal terminal) {
        var emulator = new TerminalEmulator(terminal);
        emulator.writeOut("0\n1\n2\n3\n4");
        return emulator;
    }

    private static String column(Terminal terminal) {
        var out = new StringBuilder();
        for (var y = 0; y < terminal.getHeight(); y++) out.append(terminal.getLine(y).toString().charAt(0));
        return out.toString();
    }

    @Test
    void scroll_region_scrolls_only_its_rows() {
        var terminal = new Terminal(10, 5, true);
        var emulator = rows(terminal);
        emulator.setScrollbackLimit(10);
        emulator.writeOut("\u001b[2;4r");
        assertEquals(0, terminal.getCursorX());
        assertEquals(0, terminal.getCursorY(), "DECSTBM moves the cursor home");
        emulator.writeOut("\u001b[4;1H\nx");
        assertEquals("023x4", column(terminal), "a newline on the region's last row scrolls the region, not row 5");
        assertEquals(0, emulator.scrollbackSize(), "a partial region keeps no scrollback");

        emulator.writeOut("\u001b[2;1H\u001bM");
        assertEquals("0 234", column(terminal), "RI on the region's first row scrolls it down");

        emulator.writeOut("\u001b[S");
        assertEquals("023 4", column(terminal), "SU scrolls the region");
        emulator.writeOut("\u001b[r\u001b[5;1H\n");
        assertEquals(1, emulator.scrollbackSize(), "without a region the whole screen scrolls into the scrollback");
    }

    @Test
    void alternate_screen_switch_drops_the_region() {
        var terminal = new Terminal(10, 5, true);
        var emulator = rows(terminal);
        emulator.writeOut("\u001b[2;3r\u001b[?1049h\u001b[?1049l\u001b[5;1H\n");
        assertEquals("1234 ", column(terminal), "the whole screen scrolled");
    }

    @Test
    void insert_and_delete_lines() {
        var terminal = new Terminal(10, 5, true);
        var emulator = rows(terminal);
        emulator.writeOut("\u001b[2;3H\u001b[2L");
        assertEquals("0  12", column(terminal), "IL inserts blank rows, pushing the rest down");
        assertEquals(0, terminal.getCursorX(), "IL goes to the first column");
        emulator.writeOut("\u001b[M");
        assertEquals("0 12 ", column(terminal), "DL deletes a row, pulling the rest up");
        emulator.writeOut("\u001b[1;4r\u001b[1;1H\u001b[L");
        assertEquals(" 0 1 ", column(terminal), "within the region only");
    }

    @Test
    void insert_delete_and_erase_characters() {
        emulator.writeOut("abcdefghij\u001b[1;3H\u001b[2@");
        assertEquals("ab  cdefgh", line(0), "ICH pushes the rest right");
        assertCursor(2, 0);
        emulator.writeOut("\u001b[3P");
        assertEquals("abdefgh   ", line(0), "DCH pulls the rest left");
        emulator.writeOut("\u001b[41m\u001b[2X");
        assertEquals("ab  fgh   ", line(0), "ECH blanks cells");
        assertEquals("ffeeffffff", bg(0), "in the current background");
        assertCursor(2, 0);
    }

    @Test
    void repeat_the_last_character() {
        emulator.writeOut("a\u001b[3bz\u001b[b");
        assertEquals("aaaazz    ", line(0));
    }

    @Test
    void fill_and_erase_rectangles() {
        emulator.writeOut("\u001b[42m\u001b[35;1;2;2;4$x");
        assertEquals(" ###      ", line(0));
        assertEquals(" ###      ", line(1));
        assertEquals("          ", line(2));
        assertEquals("fdddffffff", bg(0), "in the current colours");
        assertCursor(0, 0);
        emulator.writeOut("\u001b[2;3;2$z");
        assertEquals(" #        ", line(1), "DECERA blanks a rectangle, here to the right edge");
        emulator.writeOut("\u001b[$z");
        assertEquals("          ", line(0), "without parameters: the whole screen");
    }

    @Test
    void unknown_intermediate_sequences_are_swallowed() {
        emulator.writeOut("a\u001b[2 qb");
        assertEquals("ab        ", line(0), "DECSCUSR (CSI 2 SP q) prints nothing");
    }

    /** The screen, colours, cursor and palette of an emulator, to compare two of them. */
    private static String state(Terminal terminal, TerminalEmulator emulator) {
        var out = new StringBuilder();
        for (var y = 0; y < terminal.getHeight(); y++) {
            out.append(terminal.getLine(y)).append('|').append(terminal.getTextColourLine(y)).append('|')
                .append(terminal.getBackgroundColourLine(y)).append('\n');
        }
        out.append(terminal.getCursorX()).append(',').append(terminal.getCursorY()).append(' ')
            .append(terminal.getTextColour()).append(' ').append(terminal.getBackgroundColour()).append(' ')
            .append(emulator.modes()).append(emulator.keyboardFlags());
        for (var i = 0; i < 16; i++) out.append(' ').append(emulator.paletteColour(i));
        return out.toString();
    }

    @Test
    void a_split_at_any_point_draws_the_same() {
        var text = "ab\u001b[2;3Hc\u001b[38;5;196;48:2::0:0:255md\u001b[?25l\u001b[>1u\u001b7"
            + "\u001bPcc-blit;0F1;fA0;x\u00e9y\u001b\\\u001b]4;1;#123456\u0007\u001b]104;2\u001b\\"
            + "\ud83d\ude00\ud83e\udf00\u001b8\u001b[1;9;2;9$x\u001b[2 qe\u001b[3b";
        var whole = new Terminal(10, 3, true);
        var wholeEmulator = new TerminalEmulator(whole);
        wholeEmulator.writeOut(text);
        var expected = state(whole, wholeEmulator);

        for (var at = 1; at < text.length(); at++) {
            var split = new Terminal(10, 3, true);
            var emulator = new TerminalEmulator(split);
            emulator.writeOut(text.substring(0, at));
            emulator.writeOut(text.substring(at));
            assertEquals(expected, state(split, emulator), "split at " + at);
        }

        var single = new Terminal(10, 3, true);
        var singleEmulator = new TerminalEmulator(single);
        for (var i = 0; i < text.length(); i++) singleEmulator.writeOut(text.substring(i, i + 1));
        assertEquals(expected, state(single, singleEmulator), "one character per write");
    }

    @Test
    void cut_off_sequences() {
        emulator.writeOut("a\u001b[31\nb");
        assertEquals("ab        ", line(0), "a control character ends a CSI as its final byte, without effect");
        assertCursor(2, 0);

        emulator.writeOut("\u001b]4;1;#ff0000\u001b[32mc");
        assertEquals(0xff0000, emulator.paletteColour(1), "another escape ends an OSC");
        assertEquals("abc", line(0).substring(0, 3));
        assertEquals('d', fg(0).charAt(2), "and is handled on its own");

        emulator.writeOut("\u001bPcc-blit;0;0;x\u001b[31m\u001b\\d");
        assertEquals("abcd", line(0).substring(0, 4), "only ST ends a DCS: the escape inside makes it no blit");

        emulator.writeOut("\u001b\u001b[1Ce");
        assertEquals("abcd[1Ce", line(0).substring(0, 8), "ESC ESC is an ignored escape: what follows is text");

        emulator.writeOut("\r\ng\u001b[");
        emulator.writeOut("");
        emulator.writeOut("D");
        emulator.writeOut("\ud83d");
        emulator.writeOut("");
        emulator.writeOut("\ude00f");
        assertEquals("\ud83d\ude00f", line(1).substring(0, 3), "empty writes keep what is pending");
    }

    @Test
    void very_long_parameters() {
        emulator.writeOut("\u001b[2;5H\u001b[" + "9".repeat(10_000) + "A");
        assertCursor(4, 0, "too large a number counts as 0, so one row up");

        emulator.writeOut("\u001b[" + "1;".repeat(1_000) + "34mx");
        assertEquals('b', fg(0).charAt(4), "a thousand parameters, the last one applies");

        emulator.writeOut("\u001b[" + "0".repeat(5_000) + "3B");
        assertCursor(5, 2, "leading zeros are no overflow");

        emulator.writeOut("\u001bP" + "x".repeat(100_000));
        emulator.writeOut("\u001b\\\u001b[1;1Hy");
        assertEquals('y', line(0).charAt(0), "a long DCS ends and the parser goes on");
    }
}
