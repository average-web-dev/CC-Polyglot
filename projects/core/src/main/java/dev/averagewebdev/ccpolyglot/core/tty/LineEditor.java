// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The line editor of readline (a port of Node's {@code lib/internal/readline/interface.js}): the line and its cursor,
 * the editing keys, history browsing, Tab completion's insertion and listing, and the escape sequences that redraw the
 * line. Language-neutral (Q21 of 20.L): every language's {@code readline} wraps it through
 * {@code internal/lineeditor} and keeps what belongs to the language (events, the history list, the completer, the
 * streams).
 * <p>
 * Every method returns what to write to the output, or a {@link Step} that also says what the wrapper does next. The
 * line is held in UTF-16 code units, as JavaScript does, so cursors and the drawing are the same in every language.
 */
public final class LineEditor {
    /** Nothing for the wrapper to do. */
    public static final String NONE = "none";
    /** A line was entered: add it to the history, {@link #clearLine()}, then hand it on. */
    public static final String ACCEPT = "accept";
    /** Ctrl+D on an empty line: close the interface. */
    public static final String CLOSE = "close";
    /** Ctrl+C: SIGINT, or close without a listener. */
    public static final String INTERRUPT = "interrupt";
    /** Tab: ask the completer about the line before the cursor, then {@link #complete}. */
    public static final String COMPLETE = "complete";
    /** Up: {@link #recall} the previous history entry. */
    public static final String PREVIOUS = "previous";
    /** Down: {@link #recall} the next history entry. */
    public static final String NEXT = "next";

    private static final String ESC = "\u001b";
    private static final String CLEAR_SCREEN_DOWN = ESC + "[0J";
    private static final int DEFAULT_CRLF_DELAY = 100;

    // JavaScript's \s, which Java's lacks the Unicode spaces of.
    private static final String SPACE = "\\t\\n\\x0B\\f\\r \\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff";
    private static final Pattern WORD_BEFORE = Pattern.compile("^[" + SPACE + "]*(?:[^\\w" + SPACE + "]+|\\w+)?");
    private static final Pattern WORD_AFTER = Pattern.compile("^(?:[" + SPACE + "]+|[^\\w" + SPACE + "]+|\\w+)[" + SPACE + "]*");
    private static final Pattern DELETE_WORD_AFTER = Pattern.compile("^(?:[" + SPACE + "]+|\\W+|\\w+)[" + SPACE + "]*");
    private static final Pattern LINE_ENDING = Pattern.compile("\\r?\\n|\\r(?!\\n)");
    private static final Pattern VT_CONTROL = Pattern.compile("\u001b\\[[0-9;?]*[ -/]*[@-~]|\u001b[@-Z\\\\-_]");

    /**
     * A key press as the wrapper passes it: the fields of the ROM's {@code TtyKeyInput}, any of them missing
     * ({@code rl.write(null, { ctrlKey: true, code: Key.KEY_U })}).
     *
     * @param code     The physical key.
     * @param key      What it types.
     * @param sequence The sequence it came as ({@code "\n"} makes Enter a line feed).
     * @param ctrlKey  Whether Control was held.
     * @param altKey   Whether Alt was held.
     * @param shiftKey Whether Shift was held.
     * @param metaKey  Whether Meta was held.
     */
    public record KeyPress(
        @Nullable String code, @Nullable String key, @Nullable String sequence, @Nullable Boolean ctrlKey,
        @Nullable Boolean altKey, @Nullable Boolean shiftKey, @Nullable Boolean metaKey
    ) {
        private boolean ctrl() {
            return Boolean.TRUE.equals(ctrlKey);
        }

        private boolean alt() {
            return Boolean.TRUE.equals(altKey);
        }

        private boolean shift() {
            return Boolean.TRUE.equals(shiftKey);
        }

        private boolean meta() {
            return Boolean.TRUE.equals(metaKey);
        }

        /** The text the key types, or null (Enter, the arrows, Ctrl and Alt combinations). */
        private @Nullable String typed() {
            return key != null && key.length() == 1 && !ctrl() && !alt() && !meta() ? key : null;
        }
    }

    /**
     * What a key did.
     *
     * @param output   What to write to the output first.
     * @param action   What the wrapper does next: one of {@link #NONE}, {@link #ACCEPT}, {@link #CLOSE},
     *                 {@link #INTERRUPT}, {@link #COMPLETE}, {@link #PREVIOUS}, {@link #NEXT}.
     * @param line     For {@link #ACCEPT}, the line; for {@link #COMPLETE}, the line before the cursor.
     * @param rest     For {@link #ACCEPT}, the typed text after the line ending, to {@link #type} once the line is
     *                 handed on.
     * @param repeated For {@link #COMPLETE}, whether the key before was a Tab too (the second Tab lists).
     */
    public record Step(String output, String action, @Nullable String line, @Nullable String rest, boolean repeated) {
    }

    /**
     * Where the cursor is, from the start of the prompt.
     *
     * @param cols The column.
     * @param rows The row.
     */
    public record CursorPos(@Index int cols, @Index int rows) {
    }

    private final StringBuilder out = new StringBuilder();
    private String line = "";
    private int cursor;
    private String prompt;
    private int columns;
    private final int tabSize;
    private final int crlfDelay;
    private int prevRows;

    private int historyIndex = -1;
    private int historyLength;
    private @Nullable String substringSearch;
    private boolean previousWasTab;
    private long sawReturnAt;
    private String lineBuffer = "";

    /**
     * @param prompt    The prompt.
     * @param columns   The output's width, or 0 for none.
     * @param tabSize   How many columns a tab stop is.
     * @param crlfDelay How long, in milliseconds, a {@code \r} and a {@code \n} after it still count as one line ending
     *                  (at least 100).
     */
    public LineEditor(String prompt, int columns, int tabSize, int crlfDelay) {
        this.prompt = prompt;
        this.columns = Math.max(0, columns);
        this.tabSize = Math.max(1, tabSize);
        this.crlfDelay = Math.max(DEFAULT_CRLF_DELAY, crlfDelay);
    }

    // ── State ───────────────────────────────────────────────────────────────────────

    /**
     * The line being edited.
     *
     * @return The line.
     */
    @ScriptFunction
    public String getLine() {
        return line;
    }

    /**
     * Replace the line being edited, without drawing it; the cursor stays within it.
     *
     * @param line The line.
     */
    @ScriptFunction
    public void setLine(String line) {
        this.line = line;
        if (cursor > line.length()) cursor = line.length();
    }

    /**
     * The cursor within the line.
     *
     * @return Its position.
     */
    @ScriptFunction
    public @Index int getCursor() {
        return cursor;
    }

    /**
     * Move the cursor within the line, without drawing it.
     *
     * @param cursor Its position, kept within the line.
     */
    @ScriptFunction
    public void setCursor(@Index int cursor) {
        this.cursor = Math.max(0, Math.min(cursor, line.length()));
    }

    /**
     * The history entry being shown, newest first.
     *
     * @return Its position, or -1 (0 in Lua) when no entry is shown.
     */
    @ScriptFunction
    public @Index int getHistoryIndex() {
        return historyIndex;
    }

    /**
     * Set the history entry being shown (-1, 0 in Lua: none).
     *
     * @param index Its position.
     */
    @ScriptFunction
    public void setHistoryIndex(@Index int index) {
        historyIndex = index;
    }

    /**
     * The prompt.
     *
     * @return The prompt.
     */
    @ScriptFunction
    public String getPrompt() {
        return prompt;
    }

    /**
     * Change the prompt, without drawing it.
     *
     * @param prompt The prompt.
     */
    @ScriptFunction
    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    /**
     * Change the output's width.
     *
     * @param columns The width, or 0 for none.
     */
    @ScriptFunction
    public void setColumns(int columns) {
        this.columns = Math.max(0, columns);
    }

    /**
     * Where the cursor is, from the start of the prompt.
     *
     * @return The column and row.
     */
    @ScriptFunction
    public CursorPos getCursorPos() {
        return cursorPos();
    }

    // ── Drawing ─────────────────────────────────────────────────────────────────────

    /**
     * Draw the prompt and the line.
     *
     * @param preserveCursor Whether the cursor stays where it is, rather than going to the start of the line.
     * @return What to write.
     */
    @ScriptFunction
    public String prompt(boolean preserveCursor) {
        if (!preserveCursor) cursor = 0;
        refreshLine();
        return take();
    }

    /**
     * Draw the prompt and the line again (after the output was resized, or something was written over them).
     *
     * @return What to write.
     */
    @ScriptFunction
    public String refresh() {
        refreshLine();
        return take();
    }

    /**
     * Move below the line and start a new, empty one.
     *
     * @return What to write.
     */
    @ScriptFunction
    public String clearLine() {
        moveCursorBy(Integer.MAX_VALUE);
        out.append("\r\n");
        line = "";
        cursor = 0;
        prevRows = 0;
        return take();
    }

    // ── Keys ────────────────────────────────────────────────────────────────────────

    /**
     * Edit the line for a key press: what it types is inserted.
     *
     * @param key       The key.
     * @param completes Whether Tab completes (the interface has a completer and completion is enabled).
     * @return What to write and to do.
     */
    @ScriptFunction
    public Step press(KeyPress key, boolean completes) {
        return edit(key.typed(), key, completes);
    }

    /**
     * Edit the line for typed text, a key press or both ({@code rl.write(data, key)}); a paste is text alone. Enter as
     * {@code \r} accepts the line, as {@code \n} (or on the keypad) too, but {@code \r\n} counts as one line ending.
     *
     * @param text      The text, inserted unless the key does something else.
     * @param key       The key.
     * @param completes Whether Tab completes.
     * @return What to write and to do.
     */
    @ScriptFunction
    public Step key(Optional<String> text, Optional<KeyPress> key, boolean completes) {
        return edit(text.orElse(null), key.orElse(null), completes);
    }

    private Step edit(@Nullable String text, @Nullable KeyPress key, boolean completes) {
        var previousWasTab = this.previousWasTab;
        var code = key == null ? null : key.code();
        this.previousWasTab = Key.TAB.equals(code);
        boolean ctrl = key != null && key.ctrl(), alt = key != null && key.alt(), shift = key != null && key.shift();
        var lineFeed = Key.NUMPAD_ENTER.equals(code) || (Key.ENTER.equals(code) && key != null && "\n".equals(key.sequence()));

        if ((Key.ARROW_UP.equals(code) || Key.ARROW_DOWN.equals(code)) && !ctrl && !alt && !shift) {
            if (substringSearch == null) substringSearch = line.substring(0, cursor);
        } else if (substringSearch != null) {
            substringSearch = null;
            if (historyIndex == historyLength) historyIndex = -1;
        }

        if (Key.ESCAPE.equals(code)) return step(NONE);

        if (ctrl && shift) {
            switch (code) {
                case Key.BACKSPACE -> deleteLineLeft();
                case Key.DELETE -> deleteLineRight();
                case null, default -> {
                }
            }
        } else if (ctrl) {
            switch (code) {
                case Key.KEY_C -> {
                    return step(INTERRUPT);
                }
                case Key.KEY_H -> deleteLeft();
                case Key.KEY_D -> {
                    if (cursor == 0 && line.isEmpty()) return step(CLOSE);
                    if (cursor < line.length()) deleteRight();
                }
                case Key.KEY_U -> deleteLineLeft();
                case Key.KEY_K -> deleteLineRight();
                case Key.KEY_A -> moveCursorBy(Integer.MIN_VALUE);
                case Key.KEY_E -> moveCursorBy(Integer.MAX_VALUE);
                case Key.KEY_B -> moveCursorBy(-1);
                case Key.KEY_F -> moveCursorBy(1);
                case Key.KEY_L -> {
                    out.append(ESC).append("[1;1H").append(CLEAR_SCREEN_DOWN);
                    prevRows = 0;
                    refreshLine();
                }
                case Key.KEY_N -> {
                    return step(NEXT);
                }
                case Key.KEY_P -> {
                    return step(PREVIOUS);
                }
                case Key.KEY_W, Key.BACKSPACE -> deleteWordLeft();
                case Key.DELETE -> deleteWordRight();
                case Key.ARROW_LEFT -> wordLeft();
                case Key.ARROW_RIGHT -> wordRight();
                case null, default -> {
                }
            }
        } else if (alt) {
            switch (code) {
                case Key.KEY_B, Key.ARROW_LEFT -> wordLeft();
                case Key.KEY_F, Key.ARROW_RIGHT -> wordRight();
                case Key.KEY_D, Key.DELETE -> deleteWordRight();
                case Key.BACKSPACE -> deleteWordLeft();
                case null, default -> {
                }
            }
        } else {
            if (sawReturnAt != 0 && !lineFeed) sawReturnAt = 0;
            switch (lineFeed ? Key.NUMPAD_ENTER : code) {
                case Key.ENTER -> {
                    sawReturnAt = System.currentTimeMillis();
                    return accept(null);
                }
                case Key.NUMPAD_ENTER -> {
                    // \r\n counts as one line ending.
                    var accepts = sawReturnAt == 0 || System.currentTimeMillis() - sawReturnAt > crlfDelay;
                    sawReturnAt = 0;
                    if (accepts) return accept(null);
                }
                case Key.BACKSPACE -> deleteLeft();
                case Key.DELETE -> deleteRight();
                case Key.ARROW_LEFT -> moveCursorBy(-1);
                case Key.ARROW_RIGHT -> moveCursorBy(1);
                case Key.HOME -> moveCursorBy(Integer.MIN_VALUE);
                case Key.END -> moveCursorBy(Integer.MAX_VALUE);
                case Key.ARROW_UP -> {
                    return step(PREVIOUS);
                }
                case Key.ARROW_DOWN -> {
                    return step(NEXT);
                }
                case Key.TAB -> {
                    if (completes) return new Step(take(), COMPLETE, line.substring(0, cursor), null, previousWasTab);
                    return insert(text);
                }
                case null, default -> {
                    return insert(text);
                }
            }
        }
        return step(NONE);
    }

    /**
     * Insert typed text; a line ending in it accepts the line, and the text after it is the step's {@code rest}.
     *
     * @param text The text.
     * @return What to write and to do.
     */
    @ScriptFunction
    public Step type(String text) {
        return insert(text);
    }

    private Step insert(@Nullable String text) {
        if (text == null || text.isEmpty()) return step(NONE);
        var ending = LINE_ENDING.matcher(text);
        if (!ending.find()) {
            insertString(text);
            return step(NONE);
        }
        insertString(text.substring(0, ending.start()));
        return accept(text.substring(ending.end()));
    }

    /**
     * Show the previous ({@link #PREVIOUS}) or next ({@link #NEXT}) history entry that starts with what was typed
     * before browsing.
     *
     * @param historyList The history, newest first.
     * @param direction   {@link #PREVIOUS} or {@link #NEXT}.
     * @return What to write.
     * @throws ScriptException If the history is not a list of strings.
     */
    @ScriptFunction
    public String recall(ScriptValue historyList, String direction) throws ScriptException {
        var history = strings(historyList, "history");
        historyLength = history.size();
        var search = substringSearch == null ? "" : substringSearch;
        if (PREVIOUS.equals(direction)) {
            if (historyIndex < history.size() && !history.isEmpty()) {
                var index = historyIndex + 1;
                while (index < history.size() && skips(history.get(index), search)) index++;
                show(index == history.size() ? search : history.get(index), index);
            }
        } else if (historyIndex >= 0) {
            var index = Math.min(historyIndex, history.size()) - 1;
            while (index >= 0 && skips(history.get(index), search)) index--;
            show(index == -1 ? search : history.get(index), index);
        }
        return take();
    }

    /**
     * Add the line to the history (newest first) unless it is empty or blank, or the history is off; a line that is
     * already the newest entry is not added again.
     *
     * @param historyList      The history.
     * @param size             How many entries it keeps (0: none).
     * @param removeDuplicates Whether an older copy of the line is removed.
     * @return The new history, or null when the line is not a history entry (nothing changed, no 'history' event).
     * @throws ScriptException If the history is not a list of strings.
     */
    @ScriptFunction
    public @Nullable List<String> remember(ScriptValue historyList, int size, boolean removeDuplicates) throws ScriptException {
        var history = strings(historyList, "history");
        if (line.isEmpty() || size == 0 || line.strip().isEmpty()) return null;
        var entries = new ArrayList<>(history);
        if (entries.isEmpty() || !entries.getFirst().equals(line)) {
            if (removeDuplicates) entries.remove(line);
            entries.addFirst(line);
            while (entries.size() > size) entries.removeLast();
        }
        historyIndex = -1;
        return entries;
    }

    private boolean skips(String entry, String search) {
        return !entry.startsWith(search) || line.equals(entry);
    }

    private void show(String entry, int index) {
        line = entry;
        historyIndex = index;
        cursor = line.length();
        refreshLine();
    }

    /**
     * Apply what the completer found for the line before the cursor: insert the candidates' common prefix, or on the
     * second Tab list them in columns below the line.
     *
     * @param completionList The candidates (an empty one starts a new group in the listing).
     * @param completeOn     The end of the line they complete.
     * @param repeated       Whether this is the second Tab.
     * @return What to write.
     * @throws ScriptException If the candidates are not a list of strings.
     */
    @ScriptFunction
    public String complete(ScriptValue completionList, String completeOn, boolean repeated) throws ScriptException {
        var completions = strings(completionList, "completions");
        if (completions.isEmpty()) return take();

        var nonEmpty = new ArrayList<String>();
        for (var completion : completions) if (!completion.isEmpty()) nonEmpty.add(completion);
        var prefix = commonPrefix(nonEmpty);
        if (prefix.startsWith(completeOn) && prefix.length() > completeOn.length()) {
            insertString(prefix.substring(completeOn.length()));
            return take();
        } else if (!completeOn.startsWith(prefix)) {
            var start = Math.max(0, cursor - completeOn.length());
            line = line.substring(0, start) + prefix + line.substring(cursor);
            cursor = start + prefix.length();
            refreshLine();
            return take();
        }
        if (!repeated) return take();

        var maxWidth = 0;
        for (var completion : completions) maxWidth = Math.max(maxWidth, completion.length());
        var width = maxWidth + 2;
        var maxColumns = columns == 0 ? 1 : Math.max(1, columns / width);
        var listing = new StringBuilder("\r\n");
        var lineIndex = 0;
        var whitespace = 0;
        for (var completion : completions) {
            if (completion.isEmpty() || lineIndex == maxColumns) {
                listing.append("\r\n");
                lineIndex = 0;
                whitespace = 0;
            } else {
                listing.repeat(' ', whitespace);
            }
            if (!completion.isEmpty()) {
                listing.append(completion);
                whitespace = width - completion.length();
                lineIndex++;
            } else {
                listing.append("\r\n");
            }
        }
        if (lineIndex != 0) listing.append("\r\n\r\n");
        // Move below the edited line first, so a line spanning several rows is not overwritten.
        moveCursorBy(Integer.MAX_VALUE);
        out.append(listing);
        prevRows = 0;
        refreshLine();
        return take();
    }

    /** A list of strings from a script: an array, a Lua sequence (an empty table is an empty list). */
    private static List<String> strings(ScriptValue value, String name) throws ScriptException {
        if (value instanceof MapValue map && map.isEmpty()) return List.of();
        if (!(value instanceof ListValue list)) throw new ScriptException(name + ": expected a list of strings");
        var strings = new ArrayList<String>(list.items().size());
        for (var item : list.items()) {
            if (!(item instanceof Text text)) throw new ScriptException(name + ": expected a list of strings");
            strings.add(text.value());
        }
        return strings;
    }

    private static String commonPrefix(List<String> strings) {
        if (strings.isEmpty()) return "";
        var prefix = strings.getFirst();
        for (var s : strings) {
            var i = 0;
            while (i < prefix.length() && i < s.length() && prefix.charAt(i) == s.charAt(i)) i++;
            prefix = prefix.substring(0, i);
            if (prefix.isEmpty()) break;
        }
        return prefix;
    }

    // ── Lines without a terminal ────────────────────────────────────────────────────

    /**
     * Split input read without a terminal into lines ({@code \n}, {@code \r\n} or {@code \r}); the text after the
     * last line ending is held back for the next call.
     *
     * @param text The input.
     * @return The complete lines.
     */
    @ScriptFunction
    public List<String> lines(String text) {
        if (text.isEmpty()) return List.of();
        // A \r\n split across two chunks is one line ending.
        if (sawReturnAt != 0 && System.currentTimeMillis() - sawReturnAt <= crlfDelay && text.charAt(0) == '\n') {
            text = text.substring(1);
        }
        sawReturnAt = !text.isEmpty() && text.charAt(text.length() - 1) == '\r' ? System.currentTimeMillis() : 0;
        var parts = LINE_ENDING.split(lineBuffer + text, -1);
        lineBuffer = parts[parts.length - 1];
        return List.of(parts).subList(0, parts.length - 1);
    }

    /**
     * Take the text held back by {@link #lines}, at the input's end.
     *
     * @return The text, empty for none.
     */
    @ScriptFunction
    public String rest() {
        var rest = lineBuffer;
        lineBuffer = "";
        return rest;
    }

    // ── Editing ─────────────────────────────────────────────────────────────────────

    private String take() {
        var text = out.toString();
        out.setLength(0);
        return text;
    }

    private Step step(String action) {
        return new Step(take(), action, null, null, false);
    }

    private Step accept(@Nullable String rest) {
        return new Step(take(), ACCEPT, line, rest, false);
    }

    /** Rows and columns a string occupies when written from the start of a row (Node's _getDisplayPos). */
    private CursorPos displayPos(String str) {
        var offset = 0;
        var rows = 0;
        str = VT_CONTROL.matcher(str).replaceAll("");
        for (var i = 0; i < str.length(); i++) {
            var ch = str.charAt(i);
            if (ch == '\n') {
                rows += columns == 0 ? 1 : Math.max(1, Math.ceilDiv(offset, columns));
                offset = 0;
            } else if (ch == '\t') {
                offset += tabSize - (offset % tabSize);
            } else {
                offset++;
            }
        }
        if (columns == 0) return new CursorPos(offset, rows);
        var cols = offset % columns;
        return new CursorPos(cols, rows + (offset - cols) / columns);
    }

    private CursorPos cursorPos() {
        return displayPos(prompt + line.substring(0, cursor));
    }

    private void moveCursor(int dx, int dy) {
        if (dx < 0) out.append(ESC).append('[').append(-dx).append('D');
        else if (dx > 0) out.append(ESC).append('[').append(dx).append('C');
        if (dy < 0) out.append(ESC).append('[').append(-dy).append('A');
        else if (dy > 0) out.append(ESC).append('[').append(dy).append('B');
    }

    private void cursorToColumn(int x) {
        out.append(ESC).append('[').append(x + 1).append('G');
    }

    private void refreshLine() {
        var all = prompt + line;
        var dispPos = displayPos(all);
        var pos = cursorPos();

        if (prevRows > 0) moveCursor(0, -prevRows);
        cursorToColumn(0);
        out.append(CLEAR_SCREEN_DOWN).append(all);
        // Make the terminal allocate the next row when the line exactly fills the last one.
        if (dispPos.cols() == 0) out.append(' ');
        cursorToColumn(pos.cols());
        var diff = dispPos.rows() - pos.rows();
        if (diff > 0) moveCursor(0, -diff);
        prevRows = pos.rows();
    }

    private void insertString(String c) {
        if (c.isEmpty()) return;
        if (cursor < line.length()) {
            line = line.substring(0, cursor) + c + line.substring(cursor);
            cursor += c.length();
            refreshLine();
        } else {
            var oldPos = cursorPos();
            line += c;
            cursor += c.length();
            var newPos = cursorPos();
            if (oldPos.rows() < newPos.rows()) refreshLine();
            else out.append(c);
        }
    }

    /** Move the cursor; {@link Integer#MIN_VALUE} / {@link Integer#MAX_VALUE} go to the start / end of the line. */
    private void moveCursorBy(int dx) {
        if (dx == 0) return;
        var oldPos = cursorPos();
        cursor = (int) Math.max(0, Math.min((long) cursor + dx, line.length()));
        var newPos = cursorPos();
        if (oldPos.rows() == newPos.rows()) moveCursor(newPos.cols() - oldPos.cols(), 0);
        else refreshLine();
    }

    private static int matchLength(Pattern pattern, CharSequence text) {
        var matcher = pattern.matcher(text);
        return matcher.find() ? matcher.end() : 0;
    }

    private static String reverse(String text) {
        var chars = text.toCharArray();
        for (int i = 0, j = chars.length - 1; i < j; i++, j--) {
            var c = chars[i];
            chars[i] = chars[j];
            chars[j] = c;
        }
        return new String(chars);
    }

    private void wordLeft() {
        if (cursor > 0) moveCursorBy(-matchLength(WORD_BEFORE, reverse(line.substring(0, cursor))));
    }

    private void wordRight() {
        if (cursor < line.length()) moveCursorBy(matchLength(WORD_AFTER, line.substring(cursor)));
    }

    private void deleteLeft() {
        if (cursor > 0 && !line.isEmpty()) {
            line = line.substring(0, cursor - 1) + line.substring(cursor);
            cursor--;
            refreshLine();
        }
    }

    private void deleteRight() {
        if (cursor < line.length()) {
            line = line.substring(0, cursor) + line.substring(cursor + 1);
            refreshLine();
        }
    }

    private void deleteWordLeft() {
        if (cursor > 0) {
            var leading = line.substring(0, cursor);
            leading = leading.substring(0, leading.length() - matchLength(WORD_BEFORE, reverse(leading)));
            line = leading + line.substring(cursor);
            cursor = leading.length();
            refreshLine();
        }
    }

    private void deleteWordRight() {
        if (cursor < line.length()) {
            var trailing = line.substring(cursor);
            line = line.substring(0, cursor) + trailing.substring(matchLength(DELETE_WORD_AFTER, trailing));
            refreshLine();
        }
    }

    private void deleteLineLeft() {
        line = line.substring(cursor);
        cursor = 0;
        refreshLine();
    }

    private void deleteLineRight() {
        line = line.substring(0, cursor);
        refreshLine();
    }

    /** The physical keys the editor knows (the browser's KeyboardEvent.code, as the ROM's {@code Key}). */
    private static final class Key {
        static final String KEY_A = "KeyA", KEY_B = "KeyB", KEY_C = "KeyC", KEY_D = "KeyD", KEY_E = "KeyE",
            KEY_F = "KeyF", KEY_H = "KeyH", KEY_K = "KeyK", KEY_L = "KeyL", KEY_N = "KeyN", KEY_P = "KeyP",
            KEY_U = "KeyU", KEY_W = "KeyW";
        static final String ENTER = "Enter", NUMPAD_ENTER = "NumpadEnter", TAB = "Tab", BACKSPACE = "Backspace",
            DELETE = "Delete", ESCAPE = "Escape", HOME = "Home", END = "End";
        static final String ARROW_UP = "ArrowUp", ARROW_DOWN = "ArrowDown", ARROW_LEFT = "ArrowLeft",
            ARROW_RIGHT = "ArrowRight";
    }
}
