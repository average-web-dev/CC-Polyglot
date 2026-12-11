// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import java.util.function.Consumer;

/**
 * The input processing of a {@link Tty}, between what is typed (or written to its {@code stdin}) and what a program
 * reads.
 * <p>
 * In <em>raw</em> mode input passes through unchanged. In <em>cooked</em> mode (the default, as on Unix) the line
 * discipline echoes what is typed, lets the line be edited and hands out complete lines only:
 * <ul>
 *   <li>Enter ({@code \r} or {@code \n}): deliver the line with a trailing {@code \n};</li>
 *   <li>Backspace ({@code \x7f} or {@code \b}): erase the last character;</li>
 *   <li>Ctrl+U: erase the line;</li>
 *   <li>Ctrl+D: on an empty line, end of input (read once); otherwise deliver the line as it is;</li>
 *   <li>Ctrl+C: discard the line and report an interrupt ({@code SIGINT} for the foreground process group);</li>
 *   <li>Ctrl+Z: discard the line and report a suspend request ({@code SIGTSTP});</li>
 *   <li>other control characters and escape sequences (cursor keys, function keys) are ignored.</li>
 * </ul>
 * Not thread-safe: the owning {@link Tty} serialises input.
 */
final class LineDiscipline {
    private static final char ESC = 0x1b;

    private final Pipe input;
    private final Consumer<String> echo;
    private final Runnable interrupt;
    private final Runnable suspend;

    private final StringBuilder line = new StringBuilder();
    private volatile boolean raw;
    /** How much input was written in raw mode since the switch to it: the input pipe's tail, if still unread. */
    private int rawWritten;
    private EscapeState escape = EscapeState.NONE;
    private boolean lastWasCr;

    private enum EscapeState {
        NONE,
        /** After ESC. */
        START,
        /** Inside {@code ESC [ …} or {@code ESC O …}, until the final byte. */
        SEQUENCE,
    }

    /**
     * @param input     The pipe programs read from.
     * @param echo      Receives the echo of cooked input (written to the TTY's output).
     * @param interrupt Called for Ctrl+C in cooked mode.
     * @param suspend   Called for Ctrl+Z in cooked mode.
     */
    LineDiscipline(Pipe input, Consumer<String> echo, Runnable interrupt, Runnable suspend) {
        this.input = input;
        this.echo = echo;
        this.interrupt = interrupt;
        this.suspend = suspend;
    }

    boolean isRaw() {
        return raw;
    }

    /**
     * Switch between raw and cooked mode. As on Linux, nothing typed ahead is lost: a half-typed line becomes readable
     * as it is in raw mode (a program that ended before reading it leaves it to the shell), and input typed in raw mode
     * that nobody has read yet (while a raw reader such as bash's readline hands the terminal to a program) is taken
     * back and handled as if typed now, in cooked mode, so the next reader gets lines it can read.
     */
    void setRaw(boolean raw) {
        if (this.raw == raw) return;
        var typeAhead = raw ? "" : input.takeLast(rawWritten);
        var halfLine = line.toString();
        this.raw = raw;
        rawWritten = 0;
        line.setLength(0);
        escape = EscapeState.NONE;
        lastWasCr = false;
        if (raw && !halfLine.isEmpty()) input.write(halfLine);
        if (!typeAhead.isEmpty()) input(typed(typeAhead));
    }

    /** The cooked line typed so far (not yet delivered). */
    String pendingLine() {
        return line.toString();
    }

    void input(String data) {
        if (raw) {
            if (input.write(data)) rawWritten = (int) Math.min(Integer.MAX_VALUE, (long) rawWritten + data.length());
            return;
        }

        var out = new StringBuilder();
        for (var i = 0; i < data.length(); i++) cooked(data.charAt(i), out);
        if (!out.isEmpty()) echo.accept(out.toString());
    }

    private void cooked(char ch, StringBuilder out) {
        switch (escape) {
            case START -> {
                escape = ch == '[' || ch == 'O' ? EscapeState.SEQUENCE : EscapeState.NONE;
                return;
            }
            case SEQUENCE -> {
                if (ch >= 0x40 && ch <= 0x7e) escape = EscapeState.NONE;
                return;
            }
            case NONE -> {
            }
        }

        var wasCr = lastWasCr;
        lastWasCr = ch == '\r';
        switch (ch) {
            case '\n' -> {
                if (!wasCr) enter(out);
            }
            case '\r' -> enter(out);
            case 0x7f, '\b' -> erase(out);
            case 0x15 -> { // Ctrl+U
                while (!line.isEmpty()) erase(out);
            }
            case 0x04 -> { // Ctrl+D
                flush(out);
                if (line.isEmpty()) {
                    input.writeEof();
                } else {
                    deliver(line.toString());
                    line.setLength(0);
                }
            }
            case 0x03 -> { // Ctrl+C
                line.setLength(0);
                out.append("^C\n");
                flush(out);
                interrupt.run();
            }
            case 0x1a -> { // Ctrl+Z
                line.setLength(0);
                out.append("^Z\n");
                flush(out);
                suspend.run();
            }
            case ESC -> escape = EscapeState.START;
            default -> {
                if (ch < 0x20 && ch != '\t') return;
                line.append(ch);
                out.append(ch);
            }
        }
    }

    private void enter(StringBuilder out) {
        out.append('\n');
        flush(out);
        line.append('\n');
        deliver(line.toString());
        line.setLength(0);
    }

    private void erase(StringBuilder out) {
        if (line.isEmpty()) return;
        line.setLength(line.length() - 1);
        out.append("\b \b");
    }

    /** Echo what is pending before the input it belongs to becomes readable. */
    private void flush(StringBuilder out) {
        if (out.isEmpty()) return;
        echo.accept(out.toString());
        out.setLength(0);
    }

    private void deliver(String text) {
        input.write(text);
    }

    // ── Raw input as typed text ──────────────────────────────────────────────────────

    /** The first code of the kitty protocol's functional keys (no character), up to {@link #KITTY_FUNCTIONAL_LAST}. */
    private static final int KITTY_FUNCTIONAL_FIRST = 0xE000;
    private static final int KITTY_FUNCTIONAL_LAST = 0xF8FF;
    /** The kitty codes of the keypad (0–9, then {@code . / * - + Enter =}) and what they type. */
    private static final int KITTY_KEYPAD_FIRST = 57399;
    private static final String KEYPAD_TEXT = "0123456789./*-+\r=";
    private static final int KITTY_RELEASE = 3;
    private static final int MOD_SHIFT = 1;
    private static final int MOD_ALT = 2;
    private static final int MOD_CTRL = 4;

    /**
     * What the keys in raw-mode input {@code raw} type on a terminal in cooked mode: the kitty keyboard protocol's
     * reports ({@code CSI code ; modifiers : event ; text u}) become the characters they stand for (releases nothing);
     * plain characters and other escape sequences (cooked mode skips those) stay.
     */
    static String typed(String raw) {
        var out = new StringBuilder();
        var i = 0;
        while (i < raw.length()) {
            var end = kittyReportEnd(raw, i);
            if (end < 0) {
                out.append(raw.charAt(i++));
            } else {
                appendKittyKey(out, raw.substring(i + 2, end));
                i = end + 1;
            }
        }
        return out.toString();
    }

    /** The index of the final {@code u} of a kitty key report starting at {@code start}, or -1. */
    private static int kittyReportEnd(String text, int start) {
        if (text.charAt(start) != ESC || start + 2 >= text.length() || text.charAt(start + 1) != '[') return -1;
        var i = start + 2;
        while (i < text.length() && (Character.isDigit(text.charAt(i)) || text.charAt(i) == ';' || text.charAt(i) == ':')) i++;
        return i > start + 2 && i < text.length() && text.charAt(i) == 'u' ? i : -1;
    }

    private static void appendKittyKey(StringBuilder out, String params) {
        var fields = params.split(";", -1);
        var code = number(fields[0].split(":", -1)[0], -1);
        var modifiers = fields.length > 1 ? fields[1].split(":", -1) : new String[0];
        var mods = (modifiers.length > 0 ? number(modifiers[0], 1) : 1) - 1;
        var event = modifiers.length > 1 ? number(modifiers[1], 1) : 1;
        if (event == KITTY_RELEASE) return;
        if (fields.length > 2 && !fields[2].isEmpty()) {
            for (var codePoint : fields[2].split(":", -1)) {
                var value = number(codePoint, -1);
                if (value > 0) out.appendCodePoint(value);
            }
            return;
        }

        if (code >= KITTY_KEYPAD_FIRST && code < KITTY_KEYPAD_FIRST + KEYPAD_TEXT.length()) {
            code = KEYPAD_TEXT.charAt(code - KITTY_KEYPAD_FIRST);
        }
        if (code < 0 || (code >= KITTY_FUNCTIONAL_FIRST && code <= KITTY_FUNCTIONAL_LAST)) return;
        if ((mods & MOD_ALT) != 0) out.append(ESC);
        if ((mods & MOD_CTRL) != 0) {
            if (code >= 'a' && code <= 'z') code -= 'a' - 1;
            else if (code >= '@' && code <= '_') code &= 0x1f;
        } else if ((mods & MOD_SHIFT) != 0 && code >= 'a' && code <= 'z') {
            code = Character.toUpperCase(code);
        }
        out.appendCodePoint(code);
    }

    private static int number(String text, int fallback) {
        try {
            return text.isEmpty() ? fallback : Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
