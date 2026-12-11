// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Renders the output of a {@link Tty} onto a {@link Terminal} grid (a computer screen or a monitor), like a VT100-style
 * terminal emulator.
 * <p>
 * Text wraps at the right edge (pending wrap: a full row only wraps when the next character arrives), scrolls at the
 * bottom and honours {@code \n} (new line, at column 0), {@code \r}, {@code \t} and {@code \b}. Escape sequences:
 * <ul>
 *   <li>SGR colours ({@code ESC [ … m}): 30–37/90–97 and 40–47/100–107 onto the 16 CC colours, 38/48;5;n for the first
 *   16 palette entries, 38/48;6;i for CC colour i (0–15, its blit digit; a CC extension, as the ANSI colours
 *   cannot name all 16 CC colours), 0/39/49 back to the stream's defaults. Truecolor (38/48;2;r;g;b, also with
 *   colons: 38:2::r:g:b) and the rest of the 256-colour palette (38/48;5;16–255: the 6×6×6 cube and the grey ramp)
 *   take the CC colour whose palette entry is nearest, as a terminal with fewer colours does; so a program that changed
 *   the palette with OSC 4 gets its own colours. Everything else (bold, underline, …) is ignored;</li>
 *   <li>Unicode mosaic characters onto CC's 2×3 block characters (128–159), as {@link #mosaicPattern(int)} lists them:
 *   the sextants U+1FB00–U+1FB3B (the same 2×3 teletext mosaic) and {@code █ ▌ ▐} exactly, the half and quadrant
 *   blocks ({@code ▀ ▄ ▖ ▗ ▘ ▝ ▙ ▚ ▛ ▜ ▞ ▟}) approximately (the middle row of pixels counts as the upper half). A
 *   pattern with its bottom right pixel set is drawn inverted with the colours swapped, as CC's characters always
 *   leave that pixel to the background;</li>
 *   <li>cursor movement and erasing: CUU/CUD/CUF/CUB ({@code A B C D}), CNL/CPL ({@code E F}), CHA ({@code G}),
 *   CUP ({@code H f}), ED ({@code J}; {@code ESC [ 3 J} erases the scrollback only, as in xterm), EL ({@code K}),
 *   SU/SD ({@code S T}), save/restore ({@code s u}, {@code ESC 7}, {@code ESC 8}), full reset ({@code ESC c}, which
 *   empties the scrollback too);</li>
 *   <li>DEC private modes ({@code ESC [ ? n h/l}): 25 (cursor blink), 1000/1002/1003 (mouse reporting), 1006 (SGR
 *   mouse encoding) and 1016 (SGR-Pixels: the same reports in pixels, {@link #mouseEncoding()}), which
 *   {@link #mouseMode()} reports to the input side (and {@link Terminal#getMouseReporting()} to
 *   the client), 2004 (bracketed paste, {@link #bracketedPaste()}) and 1049 (the alternate screen, as in xterm: the
 *   cursor, colours and cursor blink are saved and a cleared screen is shown; leaving it shows the saved screen again,
 *   so a full-screen program leaves the shell's output as it was) and 1007 (alternate scroll,
 *   {@link #alternateScroll()}; on by default);</li>
 *   <li>the kitty keyboard protocol's flags ({@code CSI > flags u} push, {@code CSI < n u} pop, {@code CSI = flags ;
 *   mode u} change, {@code CSI ? u} query, answered in the TTY's input), which {@link #keyboardFlags()} reports to the
 *   input side (see {@link InputEncoder});</li>
 *   <li>the palette, as in xterm: OSC 4 ({@code ESC ] 4 ; i ; spec ST}, several {@code i ; spec} pairs allowed)
 *   sets the colour that ANSI colour {@code i} (0–15) shows, {@code spec} being {@code rgb:r/g/b} (1–4 hex digits per
 *   channel) or {@code #rgb} … {@code #rrrrggggbbbb}; OSC 104 ({@code ESC ] 104 [; i …] ST}) resets the given
 *   entries, or all. Each console keeps its own palette, {@code ESC c} resets it. Other OSC sequences are ignored; ST
 *   is {@code ESC \} or BEL;</li>
 *   <li>the CC blit sequence {@code ESC P cc-blit ; <text colours> ; <background colours> ; <text> ESC \}: writes
 *   {@code text} at the cursor with one colour per character ({@code 0}–{@code f}, as {@code term.blit}), without
 *   wrapping, and moves the cursor behind it.</li>
 * </ul>
 * {@code stderr} is written in red. Escape sequences split across writes are completed by the next write of the same
 * stream.
 * <p>
 * With a {@linkplain #setScrollbackLimit(int) scrollback limit}, the rows that scroll off the top of the normal screen
 * (a new line on the last row) are kept, with their colours, for a view to scroll back to (see {@link Screen}); the
 * alternate screen keeps none.
 */
public final class TerminalEmulator {
    /** CC colour indices (blit digits): white = 0 … black = 15. */
    static final int WHITE = 0, ORANGE = 1, MAGENTA = 2, LIGHT_BLUE = 3, YELLOW = 4, LIME = 5, PINK = 6, GRAY = 7,
        LIGHT_GRAY = 8, CYAN = 9, PURPLE = 10, BLUE = 11, BROWN = 12, GREEN = 13, RED = 14, BLACK = 15;

    /**
     * ANSI colour index (0–7 normal, 8–15 bright) → CC colour (blit digit), one CC colour per index: the assignment
     * closest to the Linux console's colours (VGA) by CIEDE2000 over all sixteen. So yellow is brown (as on VGA),
     * bright red is pink and bright cyan is orange, which CC has no closer colour for by default (programs can change
     * what an index shows with OSC 4). The ANSI index is the CC colour's palette index: blit digit d = ANSI index
     * 15 - d.
     */
    static final int[] ANSI_COLOURS = {
        BLACK, RED, GREEN, BROWN, BLUE, PURPLE, CYAN, LIGHT_GRAY,
        GRAY, PINK, LIME, YELLOW, LIGHT_BLUE, MAGENTA, ORANGE, WHITE,
    };

    private static final int DEFAULT_FG = WHITE;
    private static final int DEFAULT_BG = BLACK;
    private static final int ERROR_FG = RED;
    private static final char ESC = 0x1b;
    private static final char BEL = 0x07;
    private static final char DEL = 0x7f;
    /** The last character of CC's character set. */
    private static final int MAX_CHAR = 0xff;
    private static final String HEX = "0123456789abcdef";
    private static final String BLIT_PREFIX = "cc-blit;";
    /** The string terminator, {@code ESC \}. */
    private static final String ST = "\u001b\\";

    /** Which mouse events the program asked for ({@code ESC [ ? 1000/1002/1003 h}). */
    public enum MouseMode {
        /** No mouse reporting. */
        NONE,
        /** Presses and releases (1000). */
        CLICKS,
        /** Also motion while a button is held (1002). */
        DRAG,
        /** All motion (1003). */
        ANY,
    }

    /** How mouse reports are encoded ({@code ESC [ ? 1006 / 1016 h}). */
    public enum MouseEncoding {
        /** {@code ESC [ M b x y}, in cells (the default). */
        X10,
        /** {@code ESC [ < b ; x ; y M/m}, in cells (1006). */
        SGR,
        /** {@code ESC [ < b ; x ; y M/m}, in pixels of the display's framebuffer grid (1016, SGR-Pixels). */
        SGR_PIXELS,
    }

    private final Terminal terminal;
    private final Stream out = new Stream(DEFAULT_FG);
    private final Stream err = new Stream(ERROR_FG);

    private int savedX = -1;
    private int savedY = -1;
    /** The scroll region (DECSTBM), rows from 0; {@code marginBottom < 0} is the whole screen. */
    private int marginTop = 0;
    private int marginBottom = -1;
    /** The last character printed, for REP; -1 for none. */
    private int lastGraphic = -1;
    private MouseMode mouseMode = MouseMode.NONE;
    private MouseEncoding mouseEncoding = MouseEncoding.X10;
    private boolean bracketedPaste;
    /** The normal screen while the alternate one is shown ({@code ESC [ ? 1049 h}), or {@code null}. */
    private @Nullable SavedScreen normalScreen;
    /** Whether the mouse wheel sends cursor keys on the alternate screen ({@code ESC [ ? 1007 h}). */
    private boolean alternateScroll = true;
    /** The rows that scrolled off the top, oldest first, at most {@link #scrollbackLimit}. */
    private final ArrayDeque<Line> scrollback = new ArrayDeque<>();
    private int scrollbackLimit;
    /** How many rows were ever added to the scrollback, so a view can stay where it is while more arrive. */
    private long scrolledOff;
    /** The kitty keyboard flags pushed by programs; the top one applies. */
    private final ArrayDeque<Integer> keyboardFlags = new ArrayDeque<>();
    /** Answers to queries, sent to {@link #replyTo} once the output is rendered. */
    private final StringBuilder replies = new StringBuilder();
    private @Nullable Consumer<String> replyTo;
    /** Receives each finished row of the normal screen (see {@link #setLineListener}). */
    private @Nullable Consumer<String> lineListener;
    /** The rows a line wrapped across so far, before the row it ends on. */
    private final StringBuilder wrappedRows = new StringBuilder();

    /** A row of the terminal: its text, text colours and background colours (blit digits). */
    public record Line(String text, String textColour, String backgroundColour) {
    }

    /** What the alternate screen hides: the normal screen's rows, cursor and colours. */
    private record SavedScreen(
        String[] text, String[] textColour, String[] backgroundColour,
        int cursorX, int cursorY, boolean cursorBlink, int fg, int bg
    ) {
    }

    /** Where the parser is within an escape sequence; a sequence may be split across writes. */
    private enum ParseState {
        GROUND, ESCAPE, CSI_PARAM, CSI_INTERMEDIATE, OSC, OSC_ESCAPE, DCS, DCS_ESCAPE,
    }

    /** A buffer is dropped instead of reused once it grew past this many characters. */
    private static final int MAX_KEPT_BODY = 4096;

    /** Per-stream state: the default text colour and any escape sequence split across writes. */
    private static final class Stream {
        final int defaultFg;
        ParseState state = ParseState.GROUND;
        /** A high surrogate whose other half comes with the next write, or 0. */
        char highSurrogate;
        /** The sequence read so far: a CSI's parameter and intermediate bytes, an OSC's or DCS's body. */
        StringBuilder body = new StringBuilder();
        /** Where a CSI's parameter bytes end in {@link #body} (its intermediate bytes follow). */
        int paramsEnd;

        Stream(int defaultFg) {
            this.defaultFg = defaultFg;
        }

        void endSequence() {
            state = ParseState.GROUND;
            if (body.capacity() > MAX_KEPT_BODY) body = new StringBuilder(); else body.setLength(0);
        }
    }

    /** The printable characters not yet put on the terminal. */
    private StringBuilder run = new StringBuilder();
    /** The parameters of the CSI sequence being executed: {@code params[0 .. paramCount)}. */
    private int[] params = new int[16];
    private int paramCount;

    public TerminalEmulator(Terminal terminal) {
        this.terminal = terminal;
    }

    public Terminal terminal() {
        return terminal;
    }

    /** Attach this emulator to a TTY: its {@code stdout} and {@code stderr} are rendered here, answers go to its input. */
    public void attach(Tty tty) {
        setReplyTo(tty::input);
        tty.attach(this::writeOut, this::writeErr);
    }

    /**
     * Receive the text of each line once a newline ends it, as it is shown: colours and cursor movements applied, a line
     * wrapped across rows joined, trailing blanks dropped. Lines of the alternate screen (full-screen programs) are not
     * reported. Called while this emulator is locked.
     */
    public synchronized void setLineListener(@Nullable Consumer<String> listener) {
        lineListener = listener;
        wrappedRows.setLength(0);
    }

    /** Where answers to queries in the output go: the input of the TTY this emulator shows. */
    public synchronized void setReplyTo(@Nullable Consumer<String> replyTo) {
        this.replyTo = replyTo;
    }

    /** The kitty keyboard flags the program asked for (see {@link InputEncoder}), 0 for the legacy encoding. */
    public synchronized int keyboardFlags() {
        var flags = keyboardFlags.peek();
        return flags == null ? 0 : flags;
    }

    /** The mouse events the program asked for. */
    public synchronized MouseMode mouseMode() {
        return mouseMode;
    }

    /** How mouse events are encoded: X10, SGR ({@code ESC [ < … M/m}) in cells, or SGR in pixels. */
    public synchronized MouseEncoding mouseEncoding() {
        return mouseEncoding;
    }

    /** Whether the alternate screen is shown ({@code ESC [ ? 1049 h}). */
    public synchronized boolean alternateScreen() {
        return normalScreen != null;
    }

    /** Whether the wheel sends cursor keys on the alternate screen while no program asked for the mouse (1007). */
    public synchronized boolean alternateScroll() {
        return alternateScroll;
    }

    /**
     * Keep up to {@code limit} rows that scroll off the top (0, the default, keeps none). A smaller limit drops the
     * oldest rows.
     */
    public synchronized void setScrollbackLimit(int limit) {
        if (limit < 0) throw new IllegalArgumentException("limit must not be negative");
        scrollbackLimit = limit;
        while (scrollback.size() > limit) scrollback.removeFirst();
    }

    public synchronized int scrollbackLimit() {
        return scrollbackLimit;
    }

    /** The number of rows in the scrollback. */
    public synchronized int scrollbackSize() {
        return scrollback.size();
    }

    /** The rows in the scrollback, oldest first. */
    public synchronized List<Line> scrollback() {
        return List.copyOf(scrollback);
    }

    /** How many rows were ever added to the scrollback (also those dropped since). */
    public synchronized long scrolledOff() {
        return scrolledOff;
    }

    /** Whether pasted text should be wrapped in {@code ESC [ 200 ~} … {@code ESC [ 201 ~} (the program asked for it). */
    public synchronized boolean bracketedPaste() {
        return bracketedPaste;
    }

    /**
     * The sequences that switch on the modes a program asked for (alternate screen, mouse reports, bracketed paste), to
     * give them back to a program that was stopped (job control) once it continues; empty if none is on.
     */
    public synchronized String modes() {
        var out = new StringBuilder();
        if (normalScreen != null) out.append("\u001b[?1049h");
        switch (mouseMode) {
            case CLICKS -> out.append("\u001b[?1000h");
            case DRAG -> out.append("\u001b[?1002h");
            case ANY -> out.append("\u001b[?1003h");
            case NONE -> {
            }
        }
        if (mouseMode != MouseMode.NONE) {
            switch (mouseEncoding) {
                case SGR -> out.append("\u001b[?1006h");
                case SGR_PIXELS -> out.append("\u001b[?1016h");
                case X10 -> {
                }
            }
        }
        if (bracketedPaste) out.append("\u001b[?2004h");
        if (!alternateScroll) out.append("\u001b[?1007l");
        return out.toString();
    }

    /**
     * The colour ANSI colour {@code index} (0–15) shows now.
     *
     * @param index The ANSI colour index.
     * @return The colour as {@code 0xRRGGBB}.
     */
    public int paletteColour(int index) {
        synchronized (terminal) {
            var rgb = terminal.getPalette().getColour(paletteIndex(index));
            return channel(rgb[0]) << 16 | channel(rgb[1]) << 8 | channel(rgb[2]);
        }
    }

    private static int channel(double value) {
        return clamp((int) Math.round(value * 255), 0, 255);
    }

    /** Render text written to {@code stdout}. */
    public void writeOut(String text) {
        synchronized (this) {
            write(text, out);
        }
        sendReplies();
    }

    /** Render text written to {@code stderr}, in red. */
    public void writeErr(String text) {
        synchronized (this) {
            if (!terminal.isColour()) {
                write(text, err);
            } else {
                var previous = terminal.getTextColour();
                terminal.setTextColour(ERROR_FG);
                try {
                    write(text, err);
                } finally {
                    terminal.setTextColour(previous);
                }
            }
        }
        sendReplies();
    }

    /** Send the answers to queries, outside this emulator's lock (the TTY's input may echo into it). */
    private void sendReplies() {
        String reply;
        Consumer<String> target;
        synchronized (this) {
            if (replies.isEmpty()) return;
            reply = replies.toString();
            replies.setLength(0);
            target = replyTo;
        }
        if (target != null) target.accept(reply);
    }

    private void write(String text, Stream stream) {
        var length = text.length();
        var i = 0;
        if (stream.highSurrogate != 0 && length > 0) {
            var high = stream.highSurrogate;
            stream.highSurrogate = 0;
            if (Character.isLowSurrogate(text.charAt(0))) {
                print(Character.toCodePoint(high, text.charAt(0)));
                i = 1;
            } else {
                print(high);
            }
        }
        while (i < length) {
            if (stream.state == ParseState.GROUND) {
                i = ground(text, i, stream);
            } else if (stream.body.isEmpty() || stream.state == ParseState.DCS) {
                i = sequence(text, i, stream);
            } else {
                sequence(text.charAt(i++), stream);
            }
        }
        flushRun();
    }

    /**
     * Print and execute the text from {@code text[i]} until an escape sequence starts or the text ends.
     *
     * @return The index after what was handled.
     */
    private int ground(String text, int i, Stream stream) {
        var length = text.length();
        while (i < length) {
            var ch = text.charAt(i);
            if (ch >= 0x20 && ch < DEL) {
                var start = i;
                do i++; while (i < length && (ch = text.charAt(i)) >= 0x20 && ch < DEL);
                run.append(text, start, i);
                lastGraphic = text.charAt(i - 1);
                continue;
            }
            if (ch > DEL) {
                if (Character.isHighSurrogate(ch) && i + 1 == length) {
                    // The other half of the code point comes with the next write.
                    stream.highSurrogate = ch;
                    return length;
                }
                var codePoint = text.codePointAt(i);
                print(codePoint);
                i += Character.charCount(codePoint);
                continue;
            }

            flushRun();
            i++;
            switch (ch) {
                case '\n' -> {
                    endLine();
                    newLine();
                }
                case '\r' -> terminal.setCursorPos(0, terminal.getCursorY());
                case '\t' -> {
                    var x = terminal.getCursorX();
                    var width = terminal.getWidth();
                    if (x >= width) {
                        wrapLine();
                        x = 0;
                    }
                    putText(" ".repeat(Math.min(8 - (x % 8), width - x)));
                }
                case '\b' -> backspace();
                case ESC -> {
                    stream.state = ParseState.ESCAPE;
                    return i;
                }
                default -> {
                    // Other C0 controls (bell, …) and DEL have no visible effect.
                }
            }
        }
        return i;
    }

    /** Print one character, a mosaic character as its pixels. */
    private void print(int codePoint) {
        lastGraphic = codePoint;
        var pattern = mosaicPattern(codePoint);
        if (pattern >= 0) {
            flushRun();
            putMosaic(pattern);
        } else {
            run.appendCodePoint(codePoint);
        }
    }

    private void flushRun() {
        if (run.isEmpty()) return;
        putText(run.toString());
        if (run.capacity() > MAX_KEPT_BODY) run = new StringBuilder(); else run.setLength(0);
    }

    /**
     * Handle the escape sequence that continues at {@code text[i]}, of which nothing is buffered yet (or a DCS): a
     * sequence that ends within this write runs straight from the text, the rest of one that does not is buffered.
     *
     * @return The index after what was handled.
     */
    private int sequence(String text, int i, Stream stream) {
        var length = text.length();
        switch (stream.state) {
            case CSI_PARAM -> {
                var paramsEnd = i;
                while (paramsEnd < length && isCsiParameter(text.charAt(paramsEnd))) paramsEnd++;
                var end = paramsEnd;
                while (end < length && isCsiIntermediate(text.charAt(end))) end++;
                if (end < length) {
                    stream.state = ParseState.GROUND;
                    if (end == paramsEnd) {
                        csi(text, i, paramsEnd, text.charAt(end), stream);
                    } else {
                        csiIntermediate(text, i, paramsEnd, end, text.charAt(end));
                    }
                    return end + 1;
                }
                stream.body.append(text, i, length);
                if (paramsEnd < length) {
                    stream.paramsEnd = paramsEnd - i;
                    stream.state = ParseState.CSI_INTERMEDIATE;
                }
                return length;
            }
            case OSC -> {
                for (var end = i; end < length; end++) {
                    var ch = text.charAt(end);
                    if (ch == BEL) {
                        stream.state = ParseState.GROUND;
                        osc(text.substring(i, end));
                        return end + 1;
                    }
                    if (ch == ESC) {
                        if (end + 1 == length) break;
                        stream.state = ParseState.GROUND;
                        osc(text.substring(i, end));
                        // ST (ESC \) ends the sequence; another escape ends it too and is handled on its own.
                        if (text.charAt(end + 1) == '\\') return end + 2;
                        stream.state = ParseState.ESCAPE;
                        return end + 1;
                    }
                }
                return buffer(text, i, stream, ParseState.OSC_ESCAPE);
            }
            case DCS -> {
                var end = text.indexOf(ST, i);
                if (end >= 0) {
                    var body = stream.body;
                    if (body.isEmpty()) {
                        dcs(text, i, end);
                    } else {
                        body.append(text, i, end);
                        dcs(body.toString(), 0, body.length());
                    }
                    stream.endSequence();
                    return end + 2;
                }
                return buffer(text, i, stream, ParseState.DCS_ESCAPE);
            }
            default -> {
                sequence(text.charAt(i), stream);
                return i + 1;
            }
        }
    }

    /**
     * Buffer the rest of an OSC or DCS that does not end in this write; a final ESC may start its ST.
     *
     * @return The end of the text.
     */
    private static int buffer(String text, int i, Stream stream, ParseState afterEscape) {
        var length = text.length();
        if (text.charAt(length - 1) == ESC) {
            stream.body.append(text, i, length - 1);
            stream.state = afterEscape;
        } else {
            stream.body.append(text, i, length);
        }
        return length;
    }

    /** Feed the next character of an escape sequence, of which some is already buffered. */
    private void sequence(char ch, Stream stream) {
        var body = stream.body;
        switch (stream.state) {
            case ESCAPE -> escape(ch, stream);
            case CSI_PARAM -> {
                if (isCsiParameter(ch)) {
                    body.append(ch);
                } else {
                    stream.paramsEnd = body.length();
                    if (isCsiIntermediate(ch)) {
                        body.append(ch);
                        stream.state = ParseState.CSI_INTERMEDIATE;
                    } else {
                        dispatchCsi(ch, stream);
                    }
                }
            }
            case CSI_INTERMEDIATE -> {
                if (isCsiIntermediate(ch)) body.append(ch); else dispatchCsi(ch, stream);
            }
            case OSC -> {
                if (ch == BEL) {
                    var command = body.toString();
                    stream.endSequence();
                    osc(command);
                } else if (ch == ESC) {
                    stream.state = ParseState.OSC_ESCAPE;
                } else {
                    body.append(ch);
                }
            }
            case OSC_ESCAPE -> {
                var command = body.toString();
                stream.endSequence();
                osc(command);
                // ST (ESC \) ends the sequence; another escape ends it too and is handled on its own.
                if (ch != '\\') {
                    stream.state = ParseState.ESCAPE;
                    escape(ch, stream);
                }
            }
            case DCS -> {
                if (ch == ESC) stream.state = ParseState.DCS_ESCAPE; else body.append(ch);
            }
            case DCS_ESCAPE -> {
                if (ch == '\\') {
                    dcs(body.toString(), 0, body.length());
                    stream.endSequence();
                } else {
                    // Only ST ends a DCS: any other escape belongs to its body.
                    body.append(ESC);
                    if (ch != ESC) {
                        body.append(ch);
                        stream.state = ParseState.DCS;
                    }
                }
            }
            case GROUND -> throw new IllegalStateException("Not in a sequence");
        }
    }

    /** The character after an ESC: the kind of sequence, or a two-character escape. */
    private void escape(char ch, Stream stream) {
        stream.endSequence();
        switch (ch) {
            case '[' -> stream.state = ParseState.CSI_PARAM;
            case ']' -> stream.state = ParseState.OSC;
            case 'P' -> stream.state = ParseState.DCS;
            case 'D' -> index();
            case 'M' -> reverseIndex();
            case '7' -> saveCursor();
            case '8' -> restoreCursor();
            case 'c' -> reset(stream);
            default -> {
                // Other two-character escapes are ignored.
            }
        }
    }

    private void dispatchCsi(char finalChar, Stream stream) {
        var body = stream.body;
        if (body.length() == stream.paramsEnd) {
            csi(body, 0, stream.paramsEnd, finalChar, stream);
        } else {
            csiIntermediate(body, 0, stream.paramsEnd, body.length(), finalChar);
        }
        stream.endSequence();
    }

    /** The parameter bytes of ECMA-48 (0x30–0x3F): digits and {@code : ; < = > ?}. */
    private static boolean isCsiParameter(char ch) {
        return ch >= '0' && ch <= '?';
    }

    /** The intermediate bytes of ECMA-48 (0x20–0x2F), such as the {@code $} of DECFRA. */
    private static boolean isCsiIntermediate(char ch) {
        return ch >= ' ' && ch <= '/';
    }

    // ── Printing ─────────────────────────────────────────────────────────────────

    /** Move to the start of the next row, scrolling the scroll region when the cursor is on its last row. */
    private void newLine() {
        lineDown();
        terminal.setCursorPos(0, terminal.getCursorY());
    }

    /** Continue the text on the next row: the row is part of the line that a newline ends later. */
    private void wrapLine() {
        if (lineListener != null && normalScreen == null) wrappedRows.append(terminal.getLine(terminal.getCursorY()));
        newLine();
    }

    /** A newline ends the line the cursor is on: report it. */
    private void endLine() {
        var listener = lineListener;
        if (listener == null) return;
        if (normalScreen == null) {
            var line = wrappedRows.append(terminal.getLine(terminal.getCursorY())).toString().stripTrailing();
            listener.accept(line);
        }
        wrappedRows.setLength(0);
    }

    /** IND ({@code ESC D}): one row down in the same column, scrolling the region at its last row. */
    private void index() {
        var x = terminal.getCursorX();
        lineDown();
        terminal.setCursorPos(x, terminal.getCursorY());
    }

    private void lineDown() {
        var x = terminal.getCursorX();
        var y = terminal.getCursorY();
        if (y == regionBottom()) {
            // Only what leaves the whole screen goes into the scrollback.
            if (scrollbackLimit > 0 && normalScreen == null && regionTop() == 0) keepTopRow();
            terminal.scroll(1, regionTop(), regionBottom());
        } else if (y + 1 < terminal.getHeight()) {
            terminal.setCursorPos(x, y + 1);
        }
    }

    /** RI ({@code ESC M}): one row up, scrolling the region down at its first row. */
    private void reverseIndex() {
        var y = terminal.getCursorY();
        if (y == regionTop()) {
            terminal.scroll(-1, regionTop(), regionBottom());
        } else if (y > 0) {
            terminal.setCursorPos(terminal.getCursorX(), y - 1);
        }
    }

    /** Whether a scroll region smaller than the screen is set (and still fits the screen). */
    private boolean hasRegion() {
        return marginBottom >= 0 && marginBottom < terminal.getHeight() && marginTop < marginBottom;
    }

    private int regionTop() {
        return hasRegion() ? marginTop : 0;
    }

    private int regionBottom() {
        return hasRegion() ? marginBottom : terminal.getHeight() - 1;
    }

    private void resetRegion() {
        marginTop = 0;
        marginBottom = -1;
    }

    private void keepTopRow() {
        if (scrollback.size() >= scrollbackLimit) scrollback.removeFirst();
        scrollback.addLast(new Line(
            terminal.getLine(0).toString(), terminal.getTextColourLine(0).toString(),
            terminal.getBackgroundColourLine(0).toString()
        ));
        scrolledOff++;
    }

    /** Write printable text at the cursor, wrapping at the right edge. */
    private void putText(String text) {
        var width = terminal.getWidth();
        while (!text.isEmpty()) {
            var room = width - terminal.getCursorX();
            if (room <= 0) { // pending wrap: the row is full
                wrapLine();
                continue;
            }
            if (text.length() <= room) {
                writeAtCursor(text);
                return;
            }
            writeAtCursor(text.substring(0, room));
            text = text.substring(room);
            wrapLine();
        }
    }

    // ── Mosaic characters ────────────────────────────────────────────────────────

    private static final int SEXTANT_FIRST = 0x1FB00, SEXTANT_LAST = 0x1FB3B;

    /** Pixels of a 2×3 cell, as CC's block characters number them (character = 128 + the bits). */
    private static final int TOP_LEFT = 1, TOP_RIGHT = 2, MIDDLE_LEFT = 4, MIDDLE_RIGHT = 8, BOTTOM_LEFT = 16,
        BOTTOM_RIGHT = 32;
    private static final int LEFT = TOP_LEFT | MIDDLE_LEFT | BOTTOM_LEFT, RIGHT = TOP_RIGHT | MIDDLE_RIGHT | BOTTOM_RIGHT;
    /** The half and quadrant blocks: the middle row counts as the upper half (three rows cannot be halved). */
    private static final int UPPER_LEFT = TOP_LEFT | MIDDLE_LEFT, UPPER_RIGHT = TOP_RIGHT | MIDDLE_RIGHT;

    /**
     * The 2×3 pixels a Unicode mosaic character covers.
     *
     * @param codePoint The character.
     * @return Its pixels (bits as {@link #TOP_LEFT} … {@link #BOTTOM_RIGHT}), or -1 if it is no mosaic character.
     */
    static int mosaicPattern(int codePoint) {
        if (codePoint >= SEXTANT_FIRST && codePoint <= SEXTANT_LAST) {
            // The sextants number their cells like CC (1 top left … 6 bottom right, bit n-1) and list the patterns 1–62
            // in order, leaving out the left and right halves, which are ▌ and ▐.
            var pattern = codePoint - SEXTANT_FIRST + 1;
            if (pattern >= LEFT) pattern++;
            if (pattern >= RIGHT) pattern++;
            return pattern;
        }
        return switch (codePoint) {
            case 0x2588 -> LEFT | RIGHT; // █
            case 0x258C -> LEFT; // ▌
            case 0x2590 -> RIGHT; // ▐
            case 0x2580 -> UPPER_LEFT | UPPER_RIGHT; // ▀
            case 0x2584 -> BOTTOM_LEFT | BOTTOM_RIGHT; // ▄
            case 0x2596 -> BOTTOM_LEFT; // ▖
            case 0x2597 -> BOTTOM_RIGHT; // ▗
            case 0x2598 -> UPPER_LEFT; // ▘
            case 0x259D -> UPPER_RIGHT; // ▝
            case 0x2599 -> UPPER_LEFT | BOTTOM_LEFT | BOTTOM_RIGHT; // ▙
            case 0x259A -> UPPER_LEFT | BOTTOM_RIGHT; // ▚
            case 0x259B -> UPPER_LEFT | UPPER_RIGHT | BOTTOM_LEFT; // ▛
            case 0x259C -> UPPER_LEFT | UPPER_RIGHT | BOTTOM_RIGHT; // ▜
            case 0x259E -> UPPER_RIGHT | BOTTOM_LEFT; // ▞
            case 0x259F -> UPPER_RIGHT | BOTTOM_LEFT | BOTTOM_RIGHT; // ▟
            default -> -1;
        };
    }

    /** One cell showing {@code pattern} in the text colour over the background. */
    private void putMosaic(int pattern) {
        if ((pattern & BOTTOM_RIGHT) == 0) {
            putText(String.valueOf((char) (0x80 + pattern)));
            return;
        }
        // CC's characters leave the bottom right pixel to the background: draw the inverse with the colours swapped.
        var fg = terminal.getTextColour();
        var bg = terminal.getBackgroundColour();
        terminal.setTextColour(bg);
        terminal.setBackgroundColour(fg);
        putText(String.valueOf((char) (0x80 + (~pattern & (BOTTOM_RIGHT - 1)))));
        terminal.setTextColour(fg);
        terminal.setBackgroundColour(bg);
    }

    private void writeAtCursor(String text) {
        terminal.write(text);
        terminal.setCursorPos(terminal.getCursorX() + text.length(), terminal.getCursorY());
    }

    /** {@code \b}: one column left; at the start of a row, to the end of the previous one (as the line editor expects). */
    private void backspace() {
        var x = Math.min(terminal.getCursorX(), terminal.getWidth());
        var y = terminal.getCursorY();
        if (x > 0) {
            terminal.setCursorPos(x - 1, y);
        } else if (y > 0) {
            terminal.setCursorPos(terminal.getWidth() - 1, y - 1);
        }
    }

    /** Overwrite {@code count} cells from (x, y) with spaces in the current background, keeping the cursor. */
    private void blank(int x, int y, int count) {
        if (count <= 0) return;
        var cx = terminal.getCursorX();
        var cy = terminal.getCursorY();
        terminal.setCursorPos(x, y);
        terminal.write(" ".repeat(count));
        terminal.setCursorPos(cx, cy);
    }

    private void saveCursor() {
        savedX = terminal.getCursorX();
        savedY = terminal.getCursorY();
    }

    private void restoreCursor() {
        if (savedY >= 0) terminal.setCursorPos(savedX, savedY);
    }

    private void reset(Stream stream) {
        setFg(stream.defaultFg);
        setBg(DEFAULT_BG);
        terminal.clear();
        terminal.setCursorPos(0, 0);
        setMouseMode(MouseMode.NONE);
        mouseEncoding = MouseEncoding.X10;
        bracketedPaste = false;
        normalScreen = null;
        alternateScroll = true;
        resetRegion();
        lastGraphic = -1;
        scrollback.clear();
        keyboardFlags.clear();
        resetPalette(-1);
    }

    // ── Colours ──────────────────────────────────────────────────────────────────

    private void setFg(int colour) {
        if (terminal.isColour()) terminal.setTextColour(colour);
    }

    private void setBg(int colour) {
        if (terminal.isColour()) terminal.setBackgroundColour(colour);
    }

    /** Apply an SGR ({@code ESC [ … m}) parameter list. */
    private void sgr(int[] params, int count, Stream stream) {
        if (count == 0) {
            setFg(stream.defaultFg);
            setBg(DEFAULT_BG);
            return;
        }
        for (var i = 0; i < count; i++) {
            var p = params[i];
            if (p == 0) {
                setFg(stream.defaultFg);
                setBg(DEFAULT_BG);
            } else if (p >= 30 && p <= 37) {
                setFg(ANSI_COLOURS[p - 30]);
            } else if (p >= 90 && p <= 97) {
                setFg(ANSI_COLOURS[p - 90 + 8]);
            } else if (p == 39) {
                setFg(stream.defaultFg);
            } else if (p >= 40 && p <= 47) {
                setBg(ANSI_COLOURS[p - 40]);
            } else if (p >= 100 && p <= 107) {
                setBg(ANSI_COLOURS[p - 100 + 8]);
            } else if (p == 49) {
                setBg(DEFAULT_BG);
            } else if (p == 38 || p == 48 || p == 58) {
                // Extended colours: 5;n (the 256-colour palette), 2;r;g;b (truecolor), 6;i (CC colour i). 58 is the
                // underline colour, which CC has not: its arguments are skipped.
                var mode = i + 1 < count ? params[i + 1] : -1;
                var colour = -1;
                if (mode == 5) {
                    if (i + 2 < count) colour = colour256(params[i + 2]);
                    i += 2;
                } else if (mode == 2) {
                    if (i + 4 < count) colour = nearestColour(params[i + 2], params[i + 3], params[i + 4]);
                    i += 4;
                } else if (mode == 6) {
                    // CC extension: 6;i selects CC colour i (its blit digit, 0 = white … 15 = black) directly.
                    if (i + 2 < count && params[i + 2] >= 0 && params[i + 2] < 16) colour = params[i + 2];
                    i += 2;
                }
                if (colour >= 0 && p == 38) setFg(colour);
                if (colour >= 0 && p == 48) setBg(colour);
            }
            // Everything else (bold, italic, underline, inverse, …) has no equivalent on a CC terminal.
        }
    }

    // ── Control sequences ────────────────────────────────────────────────────────

    /** Execute a CSI sequence with the parameter bytes {@code text[from .. end)} and the final character. */
    private void csi(CharSequence text, int from, int end, char finalChar, Stream stream) {
        char first = end == from ? 0 : text.charAt(from);
        if (finalChar == 'u' && end > from && "<>=?".indexOf(first) >= 0) {
            parseParams(text, from + 1, end);
            keyboard(first, params, paramCount);
            return;
        }
        var priv = first == '?';
        if (first == '<') return; // SGR mouse reports belong to input, not output
        parseParams(text, priv ? from + 1 : from, end);
        var params = this.params;
        var count = paramCount;
        var n = count == 0 || params[0] == 0 ? 1 : params[0];

        if (priv) {
            privateMode(params, count, finalChar == 'h');
            return;
        }
        if (finalChar == 'm') {
            if (indexOf(text, ':', from, end) >= 0) {
                var flattened = sgrParams(text.subSequence(from, end).toString());
                sgr(flattened, flattened.length, stream);
            } else {
                sgr(params, count, stream);
            }
            return;
        }

        // Each terminal call takes its lock: the frequent sequences above read nothing from it.
        var width = terminal.getWidth();
        var height = terminal.getHeight();
        if (finalChar == 'H' || finalChar == 'f') {
            var row = count < 1 || params[0] == 0 ? 1 : params[0];
            var col = count < 2 || params[1] == 0 ? 1 : params[1];
            terminal.setCursorPos(clamp(col - 1, 0, width - 1), clamp(row - 1, 0, height - 1));
            return;
        }
        var y = terminal.getCursorY();
        // A cursor in the pending-wrap position (x == width) counts as being on the last column.
        var x = Math.min(terminal.getCursorX(), width - 1);
        switch (finalChar) {
            case 'A' -> terminal.setCursorPos(x, clamp(y - n, 0, height - 1));
            case 'B' -> terminal.setCursorPos(x, clamp(y + n, 0, height - 1));
            case 'C' -> terminal.setCursorPos(clamp(x + n, 0, width - 1), y);
            case 'D' -> terminal.setCursorPos(clamp(x - n, 0, width - 1), y);
            case 'E' -> terminal.setCursorPos(0, clamp(y + n, 0, height - 1));
            case 'F' -> terminal.setCursorPos(0, clamp(y - n, 0, height - 1));
            case 'G' -> terminal.setCursorPos(clamp(n - 1, 0, width - 1), y);
            case 'J' -> {
                var mode = count == 0 ? 0 : params[0];
                if (mode == 3) {
                    scrollback.clear();
                } else if (mode == 2) {
                    terminal.clear();
                } else if (mode == 0) {
                    blank(x, y, width - x);
                    for (var row = y + 1; row < height; row++) blank(0, row, width);
                } else {
                    for (var row = 0; row < y; row++) blank(0, row, width);
                    blank(0, y, x + 1);
                }
            }
            case 'K' -> {
                var mode = count == 0 ? 0 : params[0];
                if (mode == 0) {
                    blank(x, y, width - x);
                } else if (mode == 1) {
                    blank(0, y, x + 1);
                } else {
                    blank(0, y, width);
                }
            }
            case 'S' -> terminal.scroll(Math.min(n, height), regionTop(), regionBottom());
            case 'T' -> terminal.scroll(-Math.min(n, height), regionTop(), regionBottom());
            case 'r' -> setRegion(params, count, height);
            case 'L', 'M' -> {
                if (y < regionTop() || y > regionBottom()) return;
                var lines = Math.min(n, height);
                terminal.scroll(finalChar == 'L' ? -lines : lines, y, regionBottom());
                terminal.setCursorPos(0, y);
            }
            case '@', 'P' -> shiftCells(x, y, Math.min(n, width), finalChar == '@');
            case 'X' -> blank(x, y, Math.min(n, width - x));
            case 'b' -> repeat(Math.min(n, width * height));
            case 's' -> saveCursor();
            case 'u' -> restoreCursor();
            default -> {
                // Any other sequence is consumed without effect.
            }
        }
    }

    /** DECSTBM ({@code CSI t ; b r}): the scroll region, rows {@code t} to {@code b} from 1; the cursor goes home. */
    private void setRegion(int[] params, int count, int height) {
        var top = count < 1 || params[0] == 0 ? 1 : params[0];
        var bottom = count < 2 || params[1] == 0 ? height : Math.min(params[1], height);
        if (top >= bottom) return;
        if (top == 1 && bottom == height) {
            resetRegion();
        } else {
            marginTop = top - 1;
            marginBottom = bottom - 1;
        }
        terminal.setCursorPos(0, 0);
    }

    /**
     * ICH ({@code CSI n @}) inserts {@code count} blank cells at the cursor, pushing the rest of the row right (what
     * passes the edge is lost); DCH ({@code CSI n P}) deletes {@code count} cells, pulling the rest left and blanking
     * the end. Blanks have the current colours; the cursor stays.
     */
    private void shiftCells(int x, int y, int count, boolean insert) {
        var width = terminal.getWidth();
        count = Math.min(count, width - x);
        if (count <= 0) return;
        var rows = new String[]{
            terminal.getLine(y).toString(), terminal.getTextColourLine(y).toString(),
            terminal.getBackgroundColourLine(y).toString(),
        };
        var blanks = new String[]{
            " ".repeat(count), Character.toString(HEX.charAt(terminal.getTextColour())).repeat(count),
            Character.toString(HEX.charAt(terminal.getBackgroundColour())).repeat(count),
        };
        for (var i = 0; i < rows.length; i++) {
            var row = rows[i];
            rows[i] = insert
                ? row.substring(0, x) + blanks[i] + row.substring(x, width - count)
                : row.substring(0, x) + row.substring(x + count) + blanks[i];
        }
        terminal.setLine(y, rows[0], rows[1], rows[2]);
    }

    /** REP ({@code CSI n b}): print the last printed character {@code count} more times. */
    private void repeat(int count) {
        if (lastGraphic < 0) return;
        var pattern = mosaicPattern(lastGraphic);
        if (pattern >= 0) {
            for (var i = 0; i < count; i++) putMosaic(pattern);
        } else {
            putText(Character.toString(lastGraphic).repeat(count));
        }
    }

    /**
     * A CSI sequence with intermediate bytes: DECFRA ({@code CSI ch ; t ; l ; b ; r $ x}) fills a rectangle with a
     * character, DECERA ({@code CSI t ; l ; b ; r $ z}) blanks one, both in the current colours and keeping the cursor.
     * Rows and columns count from 1; a missing bottom or right is the screen's edge. Others are ignored.
     */
    private void csiIntermediate(CharSequence text, int from, int paramsEnd, int end, char finalChar) {
        var onlyDollar = end == paramsEnd + 1 && text.charAt(paramsEnd) == '$';
        if (!onlyDollar || (paramsEnd > from && text.charAt(from) == '?')) return;
        parseParams(text, from, paramsEnd);
        if (finalChar == 'x') {
            var ch = paramCount < 1 ? 0 : params[0];
            if (ch < ' ' || ch == DEL || ch > MAX_CHAR) return;
            fillRectangle((char) ch, 1);
        } else if (finalChar == 'z') {
            fillRectangle(' ', 0);
        }
    }

    /** Fill the rectangle given by the current {@linkplain #params parameters} from {@code from} on. */
    private void fillRectangle(char ch, int from) {
        var width = terminal.getWidth();
        var height = terminal.getHeight();
        var top = Math.max(param(from, 1), 1) - 1;
        var left = Math.max(param(from + 1, 1), 1) - 1;
        var bottom = Math.min(param(from + 2, height), height) - 1;
        var right = Math.min(param(from + 3, width), width) - 1;
        if (top > bottom || left > right) return;
        var cx = terminal.getCursorX();
        var cy = terminal.getCursorY();
        var fill = Character.toString(ch).repeat(right - left + 1);
        for (var row = top; row <= bottom; row++) {
            terminal.setCursorPos(left, row);
            terminal.write(fill);
        }
        terminal.setCursorPos(cx, cy);
    }

    /** Parameter {@code index}, or {@code fallback} when it is missing or 0. */
    private int param(int index, int fallback) {
        return index < paramCount && params[index] != 0 ? params[index] : fallback;
    }

    /** The kitty keyboard protocol's flag stack (at most 16 entries; pushing more drops the oldest). */
    private void keyboard(char kind, int[] params, int count) {
        var first = count > 0 ? params[0] : 0;
        switch (kind) {
            case '>' -> {
                if (keyboardFlags.size() >= 16) keyboardFlags.removeLast();
                keyboardFlags.push(first & InputEncoder.ALL_FLAGS);
            }
            case '<' -> {
                for (var i = Math.max(first, 1); i > 0 && !keyboardFlags.isEmpty(); i--) keyboardFlags.pop();
            }
            case '=' -> {
                var flags = first & InputEncoder.ALL_FLAGS;
                var current = keyboardFlags.isEmpty() ? 0 : keyboardFlags.pop();
                var mode = count > 1 ? params[1] : 1;
                keyboardFlags.push(switch (mode) {
                    case 2 -> current | flags;
                    case 3 -> current & ~flags;
                    default -> flags;
                });
            }
            default -> replies.append("\u001b[?").append(keyboardFlags()).append('u');
        }
    }

    private void privateMode(int[] params, int count, boolean set) {
        for (var i = 0; i < count; i++) {
            switch (params[i]) {
                case 25 -> terminal.setCursorBlink(set);
                case 1000 -> setMouseMode(set ? MouseMode.CLICKS : MouseMode.NONE);
                case 1002 -> setMouseMode(set ? MouseMode.DRAG : MouseMode.NONE);
                case 1003 -> setMouseMode(set ? MouseMode.ANY : MouseMode.NONE);
                case 1006 -> setMouseEncoding(MouseEncoding.SGR, set);
                case 1016 -> setMouseEncoding(MouseEncoding.SGR_PIXELS, set);
                case 1007 -> alternateScroll = set;
                case 2004 -> bracketedPaste = set;
                case 1049 -> {
                    // Unlike xterm, switching screens also drops the scroll region: a program's end leaves the
                    // alternate screen (internal/tty's resetModes), so the shell never inherits a region.
                    resetRegion();
                    if (set) enterAlternateScreen(); else leaveAlternateScreen();
                }
                default -> {
                }
            }
        }
    }

    private void enterAlternateScreen() {
        if (normalScreen != null) return;
        var height = terminal.getHeight();
        var text = new String[height];
        var textColour = new String[height];
        var backgroundColour = new String[height];
        for (var y = 0; y < height; y++) {
            text[y] = terminal.getLine(y).toString();
            textColour[y] = terminal.getTextColourLine(y).toString();
            backgroundColour[y] = terminal.getBackgroundColourLine(y).toString();
        }
        normalScreen = new SavedScreen(
            text, textColour, backgroundColour, terminal.getCursorX(), terminal.getCursorY(), terminal.getCursorBlink(),
            terminal.getTextColour(), terminal.getBackgroundColour()
        );
        terminal.clear();
    }

    /** Show the normal screen again; rows and columns the terminal gained since are blank. */
    private void leaveAlternateScreen() {
        var saved = normalScreen;
        if (saved == null) return;
        normalScreen = null;
        terminal.setTextColour(saved.fg());
        terminal.setBackgroundColour(saved.bg());
        terminal.clear();
        for (var y = 0; y < Math.min(saved.text().length, terminal.getHeight()); y++) {
            terminal.setLine(y, saved.text()[y], saved.textColour()[y], saved.backgroundColour()[y]);
        }
        terminal.setCursorPos(
            clamp(saved.cursorX(), 0, terminal.getWidth()), clamp(saved.cursorY(), 0, terminal.getHeight() - 1)
        );
        terminal.setCursorBlink(saved.cursorBlink());
    }

    /** As in xterm, the encoding set last wins; resetting it goes back to X10, resetting another one does nothing. */
    private void setMouseEncoding(MouseEncoding encoding, boolean set) {
        if (set) {
            mouseEncoding = encoding;
        } else if (mouseEncoding == encoding) {
            mouseEncoding = MouseEncoding.X10;
        }
    }

    private void setMouseMode(MouseMode mode) {
        mouseMode = mode;
        terminal.setMouseReporting(mode != MouseMode.NONE);
        terminal.setMouseMotion(mode == MouseMode.ANY);
    }

    /** {@code ESC P … ESC \} with the body {@code body[from .. to)}: only the CC blit sequence is understood. */
    private void dcs(String body, int from, int to) {
        if (to - from < BLIT_PREFIX.length() || !body.startsWith(BLIT_PREFIX, from)) return;
        var prefix = from + BLIT_PREFIX.length();
        var fgEnd = body.indexOf(';', prefix);
        if (fgEnd < 0 || fgEnd >= to) return;
        var bgEnd = body.indexOf(';', fgEnd + 1);
        if (bgEnd < 0 || bgEnd >= to) return;

        var count = to - bgEnd - 1;
        if (fgEnd - prefix != count || bgEnd - fgEnd - 1 != count) return;

        // String's own copies are vectorised: faster here than converting character by character.
        var x = Math.min(terminal.getCursorX(), terminal.getWidth());
        terminal.setCursorPos(x, terminal.getCursorY());
        terminal.blit(
            latin1(body.substring(bgEnd + 1, to)),
            latin1(body.substring(prefix, fgEnd).toLowerCase()),
            latin1(body.substring(fgEnd + 1, bgEnd).toLowerCase())
        );
        terminal.setCursorPos(x + count, terminal.getCursorY());
    }

    // ── Palette ──────────────────────────────────────────────────────────────────

    /** {@code ESC ] … ST}: OSC 4 sets palette entries, OSC 104 resets them; other commands are ignored. */
    private void osc(String body) {
        var parts = body.split(";", -1);
        switch (parts[0]) {
            case "4" -> {
                for (var i = 1; i + 1 < parts.length; i += 2) {
                    var index = ansiIndex(parts[i]);
                    var rgb = parseColour(parts[i + 1]);
                    if (index >= 0 && rgb >= 0) setPaletteColour(index, rgb);
                }
            }
            case "104" -> {
                if (parts.length == 1 || (parts.length == 2 && parts[1].isEmpty())) {
                    resetPalette(-1);
                } else {
                    for (var i = 1; i < parts.length; i++) {
                        var index = ansiIndex(parts[i]);
                        if (index >= 0) resetPalette(index);
                    }
                }
            }
            default -> {
            }
        }
    }

    /** Levels of the 256-colour palette's 6×6×6 cube (16–231), as xterm defines them. */
    private static final int[] CUBE_LEVELS = { 0, 95, 135, 175, 215, 255 };

    /**
     * The CC colour of entry {@code n} of the 256-colour palette: the 16 ANSI colours as themselves, the cube and the
     * grey ramp (232–255) by their RGB value.
     *
     * @return The CC colour, or -1 if {@code n} is out of range.
     */
    private int colour256(int n) {
        if (n < 0 || n > 255) return -1;
        if (n < 16) return ANSI_COLOURS[n];
        if (n >= 232) {
            var grey = 8 + 10 * (n - 232);
            return nearestColour(grey, grey, grey);
        }
        var cube = n - 16;
        return nearestColour(CUBE_LEVELS[cube / 36], CUBE_LEVELS[cube / 6 % 6], CUBE_LEVELS[cube % 6]);
    }

    /**
     * The CC colour whose current palette entry is nearest to an RGB colour ("redmean", a cheap approximation of how
     * different colours look).
     *
     * @return The CC colour (blit digit), or -1 if a channel is out of range.
     */
    private int nearestColour(int r, int g, int b) {
        if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) return -1;
        var best = -1;
        var bestDistance = Double.MAX_VALUE;
        synchronized (terminal) {
            var palette = terminal.getPalette();
            for (var colour = 0; colour < 16; colour++) {
                var rgb = palette.getColour(15 - colour);
                double pr = rgb[0] * 255, pg = rgb[1] * 255, pb = rgb[2] * 255;
                var mean = (r + pr) / 2;
                double dr = r - pr, dg = g - pg, db = b - pb;
                var distance = (2 + mean / 256) * dr * dr + 4 * dg * dg + (2 + (255 - mean) / 256) * db * db;
                if (distance < bestDistance) {
                    best = colour;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /**
     * The {@link dev.averagewebdev.ccpolyglot.core.terminal.Palette} entry of ANSI colour {@code index}: the palette is ordered
     * by 15 minus the blit digit (as the renderer reads it), which is the ANSI index itself.
     */
    private static int paletteIndex(int index) {
        return 15 - ANSI_COLOURS[index];
    }

    /** An ANSI colour index 0–15, or -1. */
    private static int ansiIndex(String text) {
        try {
            var index = Integer.parseInt(text);
            return index >= 0 && index < ANSI_COLOURS.length ? index : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * An X11 colour spec, {@code rgb:r/g/b} or {@code #rgb} (1–4 hex digits per channel), as {@code 0xRRGGBB}.
     *
     * @return The colour, or -1 if the spec is invalid.
     */
    private static int parseColour(String spec) {
        String[] channels;
        if (spec.startsWith("rgb:")) {
            channels = spec.substring(4).split("/", -1);
            if (channels.length != 3) return -1;
        } else if (spec.startsWith("#") && (spec.length() - 1) % 3 == 0) {
            var n = (spec.length() - 1) / 3;
            channels = new String[]{
                spec.substring(1, 1 + n), spec.substring(1 + n, 1 + 2 * n), spec.substring(1 + 2 * n),
            };
        } else {
            return -1;
        }
        var rgb = 0;
        for (var channel : channels) {
            if (channel.isEmpty() || channel.length() > 4) return -1;
            int value;
            try {
                value = Integer.parseInt(channel, 16);
            } catch (NumberFormatException e) {
                return -1;
            }
            var max = (1 << (4 * channel.length())) - 1;
            rgb = rgb << 8 | Math.round(value * 255f / max);
        }
        return rgb;
    }

    private void setPaletteColour(int index, int rgb) {
        synchronized (terminal) {
            terminal.getPalette().setColour(paletteIndex(index),
                ((rgb >> 16) & 0xFF) / 255.0, ((rgb >> 8) & 0xFF) / 255.0, (rgb & 0xFF) / 255.0);
        }
        terminal.setChanged();
    }

    /** Reset palette entry {@code index} (an ANSI index), or all of them for -1. */
    private void resetPalette(int index) {
        synchronized (terminal) {
            var palette = terminal.getPalette();
            if (index < 0) palette.resetColours(); else palette.resetColour(paletteIndex(index));
        }
        terminal.setChanged();
    }

    private static ByteBuffer latin1(String text) {
        return ByteBuffer.wrap(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static int indexOf(CharSequence text, char ch, int from, int to) {
        for (var i = from; i < to; i++) {
            if (text.charAt(i) == ch) return i;
        }
        return -1;
    }

    /**
     * SGR parameters with ITU T.416 colon sub-parameters ({@code 38:2::r:g:b}, {@code 38:2:r:g:b}, {@code 38:5:n}),
     * flattened into the semicolon form. Other colon groups ({@code 4:3}, a curly underline) are dropped.
     */
    private static int[] sgrParams(String text) {
        var out = new ArrayList<Integer>();
        for (var part : text.split(";", -1)) {
            if (part.indexOf(':') < 0) {
                if (!part.isEmpty()) out.add(paramValue(part, 0, part.length()));
                continue;
            }
            var sub = part.split(":", -1);
            var values = new int[sub.length];
            for (var i = 0; i < sub.length; i++) {
                try {
                    values[i] = sub[i].isEmpty() ? 0 : Integer.parseInt(sub[i]);
                } catch (NumberFormatException e) {
                    values[i] = -1;
                }
            }
            var extended = values[0] == 38 || values[0] == 48 || values[0] == 58;
            if (extended && values.length >= 3 && values[1] == 5) {
                out.addAll(List.of(values[0], 5, values[2]));
            } else if (extended && values.length >= 5 && values[1] == 2) {
                var first = values.length >= 6 ? 3 : 2; // with or without the colour space id
                out.addAll(List.of(values[0], 2, values[first], values[first + 1], values[first + 2]));
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Parse the parameters {@code text[from .. to)} into {@link #params}: numbers separated by {@code ;}, where an
     * empty one is left out and one that is no number (or too large) counts as 0.
     */
    private void parseParams(CharSequence text, int from, int to) {
        paramCount = 0;
        var start = from;
        for (var i = from; i <= to; i++) {
            if (i < to && text.charAt(i) != ';') continue;
            if (i > start) {
                if (paramCount == params.length) params = java.util.Arrays.copyOf(params, 2 * params.length);
                params[paramCount++] = paramValue(text, start, i);
            }
            start = i + 1;
        }
    }

    /** The number {@code text[from .. to)}, or 0 if it is none or does not fit an {@code int}. */
    private static int paramValue(CharSequence text, int from, int to) {
        long value = 0;
        for (var i = from; i < to; i++) {
            var ch = text.charAt(i);
            if (ch < '0' || ch > '9') return 0;
            if (value <= Integer.MAX_VALUE) value = value * 10 + (ch - '0');
        }
        return value <= Integer.MAX_VALUE ? (int) value : 0;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }
}
