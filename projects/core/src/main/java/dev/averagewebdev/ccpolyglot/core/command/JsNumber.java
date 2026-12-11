// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * JavaScript's conversions between text and numbers ({@code Number(text)}, {@code String(number)}), so that a command
 * line reads and the help shows numbers the same in every language.
 */
public final class JsNumber {
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:Infinity|(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?)");
    private static final Pattern BINARY = Pattern.compile("0[bB][01]+");
    private static final Pattern OCTAL = Pattern.compile("0[oO][0-7]+");
    private static final Pattern HEX = Pattern.compile("0[xX][0-9a-fA-F]+");

    private JsNumber() {
    }

    /** Whether {@code c} is white space or a line terminator to JavaScript's {@code trim()}. */
    public static boolean isWhitespace(char c) {
        return switch (c) {
            case '\t', '\u000B', '\f', '﻿', '\n', '\r', ' ', ' ' -> true;
            default -> Character.getType(c) == Character.SPACE_SEPARATOR;
        };
    }

    /** {@code text.trim()}. */
    public static String trim(String text) {
        int start = 0, end = text.length();
        while (start < end && isWhitespace(text.charAt(start))) start++;
        while (end > start && isWhitespace(text.charAt(end - 1))) end--;
        return text.substring(start, end);
    }

    /** {@code Number(text)}: NaN for text that is not a number, 0 for empty text. */
    public static double parse(String text) {
        var trimmed = trim(text);
        if (trimmed.isEmpty()) return 0;
        if (DECIMAL.matcher(trimmed).matches()) {
            if (trimmed.endsWith("Infinity")) {
                return trimmed.charAt(0) == '-' ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
            }
            return Double.parseDouble(trimmed);
        }
        if (BINARY.matcher(trimmed).matches()) return new BigInteger(trimmed.substring(2), 2).doubleValue();
        if (OCTAL.matcher(trimmed).matches()) return new BigInteger(trimmed.substring(2), 8).doubleValue();
        if (HEX.matcher(trimmed).matches()) return new BigInteger(trimmed.substring(2), 16).doubleValue();
        return Double.NaN;
    }

    /** {@code Number.isInteger(value)}. */
    public static boolean isInteger(double value) {
        return !Double.isInfinite(value) && !Double.isNaN(value) && Math.floor(value) == value;
    }

    /** {@code String(value)}: the shortest digits that read back as the value, as ECMAScript's Number::toString. */
    public static String toString(double value) {
        if (Double.isNaN(value)) return "NaN";
        if (value == 0) return "0";
        if (Double.isInfinite(value)) return value > 0 ? "Infinity" : "-Infinity";
        if (value < 0) return "-" + toString(-value);

        // Double.toString gives the shortest digits (JDK 19+); take them apart into digits and exponent.
        var java = Double.toString(value);
        var e = java.indexOf('E');
        var mantissa = e < 0 ? java : java.substring(0, e);
        var exponent = e < 0 ? 0 : Integer.parseInt(java.substring(e + 1));
        var dot = mantissa.indexOf('.');
        var digits = new StringBuilder(mantissa.substring(0, dot)).append(mantissa, dot + 1, mantissa.length());
        var point = dot + exponent; // the decimal point is after this many digits
        var lead = 0;
        while (lead < digits.length() - 1 && digits.charAt(lead) == '0') lead++;
        digits.delete(0, lead);
        point -= lead;
        while (digits.length() > 1 && digits.charAt(digits.length() - 1) == '0') digits.setLength(digits.length() - 1);

        var k = digits.length();
        var n = point;
        if (k <= n && n <= 21) return digits + "0".repeat(n - k);
        if (0 < n && n <= 21) return digits.substring(0, n) + "." + digits.substring(n);
        if (-6 < n && n <= 0) return "0." + "0".repeat(-n) + digits;
        var exp = n - 1;
        var sign = exp < 0 ? "-" : "+";
        var head = k == 1 ? digits.toString() : digits.charAt(0) + "." + digits.substring(1);
        return head + "e" + sign + Math.abs(exp);
    }
}
