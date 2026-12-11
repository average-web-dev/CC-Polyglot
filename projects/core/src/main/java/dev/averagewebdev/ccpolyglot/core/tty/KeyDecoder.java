// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Decodes terminal input (the characters and escape sequences a TTY delivers) into keyboard events (like the browser's
 * KeyboardEvent: {@code type}, {@code key}, {@code code}, {@code repeat}, {@code ctrlKey} …), mouse events and
 * pastes; the counterpart of {@link InputEncoder}. Language-neutral (Q21 of 20.L): the ROM's {@code internal/keys}
 * of every language wraps it through {@code internal/input}.
 * <p>
 * Keys arrive in two encodings: the legacy one (text as typed, xterm sequences for cursor and function keys; only
 * presses, {@code code} guessed from a US keyboard) and the kitty keyboard protocol ({@code CSI code;modifiers:event;
 * text u}: presses, repeats and releases of every key, with its physical key as {@code code}). Both decode to the same
 * events.
 * <p>
 * Text is handled in UTF-16 code units, as JavaScript does, so the events are the same in every language.
 */
public final class KeyDecoder {
    public static final String KEY_DOWN = "keydown";
    public static final String KEY_UP = "keyup";
    public static final String MOUSE = "mouse";
    public static final String PASTE = "paste";

    /** A decoded input. */
    public sealed interface Input permits KeyInput, MouseInput, PasteInput {
    }

    /** A key press, repeat or release; the components in the order of the ROM's {@code TtyKeyInput}. */
    public record KeyInput(
        String type, String key, String code, boolean repeat, boolean ctrlKey, boolean shiftKey, boolean altKey,
        boolean metaKey, String sequence
    ) implements Input {
    }

    /** A mouse report; coordinates from 0, cells or (with {@code pixels}) pixels. */
    public record MouseInput(
        String type, String action, @Nullable String button, int direction, long x, long y, boolean pixels,
        boolean ctrlKey, boolean shiftKey, boolean altKey, boolean metaKey, String sequence
    ) implements Input {
    }

    /** A bracketed paste. */
    public record PasteInput(String type, String text, String sequence) implements Input {
    }

    /** An input and what follows it. */
    public record Decoded(Input input, String rest) {
    }

    /** The inputs of the complete part, and the incomplete rest held back. */
    public record Batch(List<Input> inputs, String rest) {
    }

    private KeyDecoder() {
    }

    // ── Tables ──────────────────────────────────────────────────────────────────

    private static final String UNIDENTIFIED = "Unidentified";

    private record UsKey(String code, boolean shift) {
    }

    private static final Map<Character, UsKey> US_KEYS = new HashMap<>();

    private static void us(String chars, String code) {
        US_KEYS.put(chars.charAt(0), new UsKey(code, false));
        if (chars.length() > 1) US_KEYS.put(chars.charAt(1), new UsKey(code, true));
    }

    static {
        us(" ", "Space");
        us("-_", "Minus");
        us("=+", "Equal");
        us("[{", "BracketLeft");
        us("]}", "BracketRight");
        us("\\|", "Backslash");
        us(";:", "Semicolon");
        us("'\"", "Quote");
        us("`~", "Backquote");
        us(",<", "Comma");
        us(".>", "Period");
        us("/?", "Slash");
        var shifted = ")!@#$%^&*(";
        for (var i = 0; i < shifted.length(); i++) US_KEYS.put(shifted.charAt(i), new UsKey("Digit" + i, true));
    }

    /** The physical key of a character on a US keyboard. */
    private static UsKey usKey(char ch) {
        if (ch >= 'a' && ch <= 'z') return new UsKey("Key" + Character.toUpperCase(ch), false);
        if (ch >= 'A' && ch <= 'Z') return new UsKey("Key" + ch, true);
        if (ch >= '0' && ch <= '9') return new UsKey("Digit" + ch, false);
        var known = US_KEYS.get(ch);
        return known != null ? known : new UsKey(UNIDENTIFIED, false);
    }

    /** xterm CSI sequences (final character, or number + '~'): the physical key, also the {@code key} value. */
    private static final Map<String, String> CSI_KEYS = Map.ofEntries(
        Map.entry("A", "ArrowUp"), Map.entry("B", "ArrowDown"), Map.entry("C", "ArrowRight"),
        Map.entry("D", "ArrowLeft"), Map.entry("H", "Home"), Map.entry("F", "End"), Map.entry("E", "Numpad5"),
        Map.entry("1~", "Home"), Map.entry("2~", "Insert"), Map.entry("3~", "Delete"), Map.entry("4~", "End"),
        Map.entry("5~", "PageUp"), Map.entry("6~", "PageDown"), Map.entry("7~", "Home"), Map.entry("8~", "End"),
        Map.entry("P", "F1"), Map.entry("Q", "F2"), Map.entry("R", "F3"), Map.entry("S", "F4"), Map.entry("13~", "F3"),
        Map.entry("15~", "F5"), Map.entry("17~", "F6"), Map.entry("18~", "F7"), Map.entry("19~", "F8"),
        Map.entry("20~", "F9"), Map.entry("21~", "F10"), Map.entry("23~", "F11"), Map.entry("24~", "F12")
    );

    private record KittyKey(String code, String key) {
    }

    /** The kitty protocol's numbers for keys without a character. */
    private static final Map<Long, KittyKey> KITTY_KEYS = new HashMap<>();

    private static void kitty(long number, String code, String key) {
        KITTY_KEYS.put(number, new KittyKey(code, key));
    }

    static {
        kitty(27, "Escape", "Escape");
        kitty(13, "Enter", "Enter");
        kitty(9, "Tab", "Tab");
        kitty(127, "Backspace", "Backspace");
        kitty(57358, "CapsLock", "CapsLock");
        kitty(57359, "ScrollLock", "ScrollLock");
        kitty(57360, "NumLock", "NumLock");
        kitty(57361, "PrintScreen", "PrintScreen");
        kitty(57362, "Pause", "Pause");
        kitty(57363, "ContextMenu", "ContextMenu");
        kitty(57409, "NumpadDecimal", ".");
        kitty(57410, "NumpadDivide", "/");
        kitty(57411, "NumpadMultiply", "*");
        kitty(57412, "NumpadSubtract", "-");
        kitty(57413, "NumpadAdd", "+");
        kitty(57414, "NumpadEnter", "Enter");
        kitty(57415, "NumpadEqual", "=");
        kitty(57441, "ShiftLeft", "Shift");
        kitty(57442, "ControlLeft", "Control");
        kitty(57443, "AltLeft", "Alt");
        kitty(57444, "MetaLeft", "Meta");
        kitty(57447, "ShiftRight", "Shift");
        kitty(57448, "ControlRight", "Control");
        kitty(57449, "AltRight", "Alt");
        kitty(57450, "MetaRight", "Meta");
        for (var i = 0; i <= 9; i++) kitty(57399 + i, "Numpad" + i, String.valueOf(i));
        for (var i = 13; i <= 25; i++) kitty(57376 + i - 13, "F" + i, "F" + i);
    }

    // ── JavaScript's number semantics, for identical events ─────────────────────

    /** {@code parseInt(text, 10)} of a run of digits (the sequences hold no other characters): NaN for none. */
    private static double parseInt(@Nullable String text) {
        if (text == null) return Double.NaN;
        var end = 0;
        while (end < text.length() && Character.isDigit(text.charAt(end)) && text.charAt(end) < 128) end++;
        return end == 0 ? Double.NaN : Double.parseDouble(text.substring(0, end));
    }

    /** {@code parseInt(text, 10) || fallback}. */
    private static double parseIntOr(@Nullable String text, double fallback) {
        var value = parseInt(text);
        return Double.isNaN(value) || value == 0 ? fallback : value;
    }

    /** ECMAScript's ToInt32, for the bit operations. */
    private static int toInt32(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return 0;
        return (int) (long) value;
    }

    /** {@code String.fromCharCode(value)}: the value as one UTF-16 code unit (ToUint16). */
    private static char fromCharCode(double value) {
        return (char) toInt32(value);
    }

    /** {@code text.split(separator)}, keeping empty fields as JavaScript does. */
    private static String[] split(String text, char separator) {
        return text.split(java.util.regex.Pattern.quote(String.valueOf(separator)), -1);
    }

    private static @Nullable String field(String[] fields, int index) {
        return index < fields.length ? fields[index] : null;
    }

    private static boolean isParam(char c, boolean colon) {
        return (c >= '0' && c <= '9') || c == ';' || (colon && c == ':');
    }

    private static String slice(String text, int start, int end) {
        return text.substring(Math.min(start, text.length()), Math.min(end, text.length()));
    }

    /** {@code text.charAt(i)}: the code unit, or 0 past the end (where JavaScript's is the empty string). */
    private static char charAt(String text, int i) {
        return i < text.length() ? text.charAt(i) : 0;
    }

    // ── Mouse ───────────────────────────────────────────────────────────────────

    private record MouseReport(int code, long x, long y, boolean release, boolean sgr) {
    }

    private static final @Nullable String[] BUTTONS = { "left", "middle", "right", null };
    private static final int MOUSE_SHIFT = 4;
    private static final int MOUSE_ALT = 8;
    private static final int MOUSE_CTRL = 16;
    private static final int MOUSE_MOTION = 32;
    private static final int MOUSE_WHEEL = 64;

    private static long clampLong(double value) {
        return (long) value;
    }

    /** The mouse report at {@code data[i]} (an ESC) and its length, or null: SGR or X10. */
    private static @Nullable MouseReport mouseReportAt(String data, int i, int[] length) {
        if (charAt(data, i) != '\u001b' || charAt(data, i + 1) != '[') return null;
        var kind = charAt(data, i + 2);
        if (kind == '<' && i + 2 < data.length()) {
            var j = i + 3;
            while (j < data.length() && isParam(data.charAt(j), false)) j++;
            var fin = charAt(data, j);
            if (j >= data.length() || (fin != 'M' && fin != 'm')) return null;
            var parts = split(data.substring(i + 3, j), ';');
            length[0] = j + 1 - i;
            return new MouseReport(toInt32(parseIntOr(field(parts, 0), 0)), clampLong(parseIntOr(field(parts, 1), 1)),
                clampLong(parseIntOr(field(parts, 2), 1)), fin == 'm', true);
        }
        if (kind == 'M' && i + 2 < data.length() && data.length() >= i + 6) {
            int code = data.charAt(i + 3) - 32;
            length[0] = 6;
            // Button 3 is a release, or with the motion bit a move without a button.
            return new MouseReport(code, data.charAt(i + 4) - 32, data.charAt(i + 5) - 32,
                (code & 3) == 3 && (code & MOUSE_MOTION) == 0, false);
        }
        return null;
    }

    private static int mouseReportLength(String data, int i) {
        var length = new int[1];
        return mouseReportAt(data, i, length) == null ? 0 : length[0];
    }

    private static MouseInput mouseInput(MouseReport report, String sequence, boolean mousePixels) {
        var code = report.code();
        var button = BUTTONS[code & 3];
        String action;
        var direction = 0;
        if ((code & MOUSE_WHEEL) != 0) {
            action = "scroll";
            direction = (code & 1) == 0 ? -1 : 1;
            button = null;
        } else if (report.release()) {
            action = "release";
        } else if ((code & MOUSE_MOTION) != 0) {
            action = button == null ? "move" : "drag";
        } else {
            action = "press";
        }
        return new MouseInput(MOUSE, action, button, direction, report.x() - 1, report.y() - 1,
            report.sgr() && mousePixels, (code & MOUSE_CTRL) != 0, (code & MOUSE_SHIFT) != 0, (code & MOUSE_ALT) != 0,
            false, sequence);
    }

    // ── Keys ────────────────────────────────────────────────────────────────────

    private static final int MOD_SHIFT = 1;
    private static final int MOD_ALT = 2;
    private static final int MOD_CTRL = 4;
    private static final int MOD_META = 8;
    private static final int EVENT_REPEAT = 2;
    private static final int EVENT_RELEASE = 3;

    private static KeyInput keyEvent(String key, String code, String sequence, int modifiers, int event) {
        return new KeyInput(event == EVENT_RELEASE ? KEY_UP : KEY_DOWN, key, code, event == EVENT_REPEAT,
            (modifiers & MOD_CTRL) != 0, (modifiers & MOD_SHIFT) != 0, (modifiers & MOD_ALT) != 0,
            (modifiers & MOD_META) != 0, sequence);
    }

    private static KeyInput keyEvent(String key, String code, String sequence, int modifiers) {
        return keyEvent(key, code, sequence, modifiers, 1);
    }

    /** One character of legacy input (a typed character or a control character). */
    private static KeyInput decodeChar(char ch, String sequence, boolean alt) {
        var mods = alt ? MOD_ALT : 0;
        switch (ch) {
            case '\r', '\n' -> {
                return keyEvent("Enter", "Enter", sequence, mods);
            }
            case '\t' -> {
                return keyEvent("Tab", "Tab", sequence, mods);
            }
            case '\u007f' -> {
                return keyEvent("Backspace", "Backspace", sequence, mods);
            }
            case '\b' -> {
                return keyEvent("Backspace", "Backspace", sequence, mods | MOD_CTRL);
            }
            case '\u001b' -> {
                return keyEvent("Escape", "Escape", sequence, mods);
            }
            default -> {
            }
        }
        if (ch > 0 && ch <= 26) {
            // Ctrl+letter.
            var letter = (char) (ch + 96);
            return keyEvent(String.valueOf(letter), usKey(letter).code(), sequence, mods | MOD_CTRL);
        }
        var us = usKey(ch);
        return keyEvent(String.valueOf(ch), us.code(), sequence, mods | (us.shift() ? MOD_SHIFT : 0));
    }

    /** The modifier parameter ({@code 1 + bits}, optionally {@code :event}): modifier bits and event type. */
    private static int[] parseModifiers(@Nullable String field) {
        if (field == null || field.isEmpty()) return new int[]{ 0, 1 };
        var parts = split(field, ':');
        var mods = Math.max(parseIntOr(parts[0], 1) - 1, 0);
        return new int[]{ toInt32(mods), toInt32(parseIntOr(field(parts, 1), 1)) };
    }

    /** A kitty {@code CSI … u} key: {@code code[:shifted[:base]] ; modifiers[:event] ; text}. */
    private static KeyInput decodeKittyKey(String params, String sequence) {
        var fields = split(params, ';');
        var numbers = split(fields[0], ':');
        var number = parseInt(numbers[0]);
        var shifted = parseInt(field(numbers, 1));
        var modifiers = parseModifiers(field(fields, 1));
        int mods = modifiers[0], event = modifiers[1];
        var textField = field(fields, 2);
        String text = null;
        if (textField != null && !textField.isEmpty()) {
            var builder = new StringBuilder();
            for (var code : split(textField, ':')) builder.append(fromCharCode(parseIntOr(code, 0)));
            text = builder.toString();
        }
        if (!Double.isNaN(number)) {
            var known = KITTY_KEYS.get((long) number);
            if (known != null) return keyEvent(known.key(), known.code(), sequence, mods, event);
        }
        var base = fromCharCode(number);
        String key;
        if (text != null) {
            key = text;
        } else if ((mods & MOD_SHIFT) != 0) {
            key = Double.isNaN(shifted)
                ? String.valueOf(base).toUpperCase(Locale.ROOT)
                : String.valueOf(fromCharCode(shifted));
        } else {
            key = String.valueOf(base);
        }
        return keyEvent(key, usKey(base).code(), sequence, mods, event);
    }

    /** A CSI (or SS3) key sequence other than {@code u}: cursor, editing and function keys. */
    private static KeyInput decodeCsiKey(String params, String fin, String sequence) {
        var fields = split(params, ';');
        if (fin.equals("Z")) return keyEvent("Tab", "Tab", sequence, MOD_SHIFT);
        var id = fin.equals("~") ? fields[0] + "~" : fin;
        var modifiers = parseModifiers(field(fields, 1));
        var code = CSI_KEYS.getOrDefault(id, UNIDENTIFIED);
        var key = code.equals("Numpad5") ? "Clear" : code;
        return keyEvent(key, code, sequence, modifiers[0], modifiers[1]);
    }

    // ── Pastes ──────────────────────────────────────────────────────────────────

    private static final String PASTE_START = "\u001b[200~";
    private static final String PASTE_END = "\u001b[201~";

    /** The length of the bracketed paste at {@code data[i]}, or 0; an unterminated one runs to the end. */
    private static int pasteAt(String data, int i) {
        if (!data.startsWith(PASTE_START, i)) return 0;
        var end = data.indexOf(PASTE_END, i + PASTE_START.length());
        return end < 0 ? data.length() - i : end + PASTE_END.length() - i;
    }

    private static String pasteText(String sequence) {
        var text = sequence.substring(PASTE_START.length());
        return text.endsWith(PASTE_END) ? text.substring(0, text.length() - PASTE_END.length()) : text;
    }

    // ── Decoding ────────────────────────────────────────────────────────────────

    /** The input at {@code data[i]}, and (in {@code next}) the index after it. */
    private static Input decodeAt(String data, int i, boolean mousePixels, int[] next) {
        var ch = data.charAt(i);
        if (ch != '\u001b') {
            next[0] = i + 1;
            return decodeChar(ch, String.valueOf(ch), false);
        }
        var paste = pasteAt(data, i);
        if (paste > 0) {
            var sequence = data.substring(i, i + paste);
            next[0] = i + paste;
            return new PasteInput(PASTE, pasteText(sequence), sequence);
        }
        var length = new int[1];
        var report = mouseReportAt(data, i, length);
        if (report != null) {
            next[0] = i + length[0];
            return mouseInput(report, data.substring(i, i + length[0]), mousePixels);
        }
        if (i + 1 >= data.length()) {
            next[0] = i + 1;
            return decodeChar('\u001b', "\u001b", false);
        }
        var second = data.charAt(i + 1);
        if (second == '[' || second == 'O') {
            var j = i + 2;
            while (j < data.length() && isParam(data.charAt(j), true)) j++;
            var params = slice(data, i + 2, j);
            var fin = j < data.length() ? String.valueOf(data.charAt(j)) : "";
            var sequence = slice(data, i, j + 1);
            next[0] = j + 1;
            return fin.equals("u") && second == '['
                ? decodeKittyKey(params, sequence)
                : decodeCsiKey(params, fin, sequence);
        }
        // ESC + character: the character with Alt.
        next[0] = i + 2;
        return decodeChar(second, "\u001b" + second, true);
    }

    /**
     * Whether the input at the start of {@code data} may be a sequence whose rest has not arrived yet:
     * {@code "sequence"} for an ESC at the end, a CSI / SS3 sequence or a mouse report without its final character;
     * {@code "paste"} for a bracketed paste without its end; null otherwise.
     */
    public static @Nullable String incomplete(String data) {
        return incompleteAt(data, 0);
    }

    private static @Nullable String incompleteAt(String data, int i) {
        if (charAt(data, i) != '\u001b' || i >= data.length()) return null;
        if (i + 1 == data.length()) return "sequence";
        if (data.startsWith(PASTE_START, i)) {
            return data.indexOf(PASTE_END, i + PASTE_START.length()) >= 0 ? null : "paste";
        }
        var second = data.charAt(i + 1);
        if (second != '[' && second != 'O') return null;
        if (second == '[' && charAt(data, i + 2) == 'M' && i + 2 < data.length()) {
            return data.length() < i + 6 ? "sequence" : null;
        }
        var j = i + 2;
        if (second == '[' && charAt(data, j) == '<' && j < data.length()) j++;
        while (j < data.length() && isParam(data.charAt(j), true)) j++;
        return j == data.length() ? "sequence" : null;
    }

    /** Every input in {@code data}, in order. */
    public static List<Input> decode(String data, boolean mousePixels) {
        var out = new ArrayList<Input>();
        var next = new int[1];
        var i = 0;
        while (i < data.length()) {
            out.add(decodeAt(data, i, mousePixels, next));
            i = next[0];
        }
        return out;
    }

    /** The inputs before an incomplete sequence at the end (held back as {@code rest}). */
    public static Batch decodeComplete(String data, boolean mousePixels) {
        var out = new ArrayList<Input>();
        var next = new int[1];
        var i = 0;
        while (i < data.length() && incompleteAt(data, i) == null) {
            out.add(decodeAt(data, i, mousePixels, next));
            i = next[0];
        }
        return new Batch(out, slice(data, i, data.length()));
    }

    /** The first input in {@code data} and what follows it, or null for no data. */
    public static @Nullable Decoded decodeFirst(String data, boolean mousePixels) {
        if (data.isEmpty()) return null;
        var next = new int[1];
        var input = decodeAt(data, 0, mousePixels, next);
        return new Decoded(input, slice(data, next[0], data.length()));
    }

    // ── Back to the legacy encoding ─────────────────────────────────────────────

    private static final Map<String, String> LEGACY_CURSOR = Map.of(
        "ArrowUp", "A", "ArrowDown", "B", "ArrowRight", "C", "ArrowLeft", "D", "Home", "H", "End", "F");
    private static final Map<String, Integer> LEGACY_TILDE = Map.ofEntries(
        Map.entry("Insert", 2), Map.entry("Delete", 3), Map.entry("PageUp", 5), Map.entry("PageDown", 6),
        Map.entry("F5", 15), Map.entry("F6", 17), Map.entry("F7", 18), Map.entry("F8", 19), Map.entry("F9", 20),
        Map.entry("F10", 21), Map.entry("F11", 23), Map.entry("F12", 24));
    private static final Map<String, String> LEGACY_SS3 = Map.of("F1", "P", "F2", "Q", "F3", "R", "F4", "S");

    /** What a terminal without the kitty protocol sends for a key press ("" for keys it sends nothing for). */
    private static String legacySequence(KeyInput event) {
        var alt = event.altKey() ? "\u001b" : "";
        var mods = 1 + (event.shiftKey() ? 1 : 0) + (event.altKey() ? 2 : 0) + (event.ctrlKey() ? 4 : 0);
        switch (event.code()) {
            case "Enter", "NumpadEnter" -> {
                return alt + "\r";
            }
            case "Tab" -> {
                return event.shiftKey() ? "\u001b[Z" : alt + "\t";
            }
            case "Backspace" -> {
                return alt + "\u007f";
            }
            case "Escape" -> {
                return alt + "\u001b";
            }
            default -> {
            }
        }
        var cursor = LEGACY_CURSOR.get(event.code());
        if (cursor != null) return mods > 1 ? "\u001b[1;" + mods + cursor : "\u001b[" + cursor;
        var tilde = LEGACY_TILDE.get(event.code());
        if (tilde != null) return "\u001b[" + tilde + (mods > 1 ? ";" + mods : "") + "~";
        var ss3 = LEGACY_SS3.get(event.code());
        if (ss3 != null) return mods > 1 ? "\u001b[1;" + mods + ss3 : "\u001bO" + ss3;
        // Modifier keys, locks, F13 and up: nothing. Otherwise the key types its text (Ctrl+letter a control
        // character).
        var key = event.key();
        if (key.codePointCount(0, key.length()) != 1) return "";
        if (event.ctrlKey()) {
            var c = key.toLowerCase(Locale.ROOT).charAt(0);
            return c >= 'a' && c <= 'z' ? alt + (char) (c - 96) : "";
        }
        return alt + key;
    }

    /**
     * Terminal input with kitty-encoded keys rewritten as a terminal without the protocol would send them: presses as
     * text and xterm sequences, releases dropped; everything else (text, legacy sequences, mouse reports, pastes)
     * unchanged.
     */
    public static String toLegacy(String data) {
        if (!data.contains("\u001b[")) return data;
        var out = new StringBuilder();
        var i = 0;
        while (i < data.length()) {
            var paste = pasteAt(data, i);
            if (paste > 0) {
                out.append(data, i, i + paste); // pasted text is not keys
                i += paste;
                continue;
            }
            if (data.charAt(i) == '\u001b' && charAt(data, i + 1) == '[' && i + 1 < data.length()
                && mouseReportLength(data, i) == 0) {
                var j = i + 2;
                while (j < data.length() && isParam(data.charAt(j), true)) j++;
                var params = slice(data, i + 2, j);
                var fin = j < data.length() ? String.valueOf(data.charAt(j)) : "";
                var sequence = slice(data, i, j + 1);
                if (fin.equals("u") || params.contains(":")) {
                    var event = fin.equals("u")
                        ? decodeKittyKey(params, sequence)
                        : decodeCsiKey(params, fin, sequence);
                    if (event.type().equals(KEY_DOWN)) out.append(legacySequence(event));
                } else {
                    out.append(sequence);
                }
                i = j + 1;
                continue;
            }
            out.append(data.charAt(i));
            i++;
        }
        return out.toString();
    }

    /** Terminal input without its mouse reports and with the brackets of pastes removed (for readers of text). */
    public static String stripMouse(String data) {
        if (!data.contains("\u001b[")) return data;
        var out = new StringBuilder();
        var i = 0;
        while (i < data.length()) {
            var paste = pasteAt(data, i);
            if (paste > 0) {
                out.append(pasteText(data.substring(i, i + paste)));
                i += paste;
                continue;
            }
            var length = data.charAt(i) == '\u001b' ? mouseReportLength(data, i) : 0;
            if (length > 0) {
                i += length;
                continue;
            }
            out.append(data.charAt(i));
            i++;
        }
        return out.toString();
    }
}
