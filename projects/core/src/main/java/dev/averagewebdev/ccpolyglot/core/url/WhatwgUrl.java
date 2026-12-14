// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.url;

import dev.averagewebdev.ccpolyglot.core.codec.CodecException;
import dev.averagewebdev.ccpolyglot.core.codec.Utf8Decoder;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * The WHATWG URL Standard's basic URL parser (a state machine, with its hosts, IPv4, IPv6 and percent-encoding), its
 * serializer, the setters' state overrides and {@code application/x-www-form-urlencoded}. JavaScript's {@code URL} /
 * {@code URLSearchParams} and Lua's {@code url} wrap it (20.L L6c), so both languages agree on every input.
 * <p>
 * Differences from the standard: host names are mapped to ASCII with NFKC + lower-casing + Punycode instead of the
 * full UTS #46 tables (so exotic mappings and the bidi / joiner checks are missing), and blob URLs are not special.
 */
public final class WhatwgUrl {
    private WhatwgUrl() {
    }

    /** A URL record. {@link #opaquePath} is set for a URL with an opaque path, {@link #path} otherwise. */
    public static final class UrlRecord {
        public String scheme = "";
        public String username = "";
        public String password = "";
        /** The serialized host ({@code example.com}, {@code 127.0.0.1}, {@code [::1]}, empty), or null. */
        public @Nullable String host;
        public @Nullable Integer port;
        public List<String> path = new ArrayList<>();
        public @Nullable String opaquePath;
        public @Nullable String query;
        public @Nullable String fragment;

        public UrlRecord copy() {
            var copy = new UrlRecord();
            copy.scheme = scheme;
            copy.username = username;
            copy.password = password;
            copy.host = host;
            copy.port = port;
            copy.path = new ArrayList<>(path);
            copy.opaquePath = opaquePath;
            copy.query = query;
            copy.fragment = fragment;
            return copy;
        }

        public boolean hasOpaquePath() {
            return opaquePath != null;
        }

        boolean includesCredentials() {
            return !username.isEmpty() || !password.isEmpty();
        }

        public boolean cannotHaveCredentialsOrPort() {
            return host == null || host.isEmpty() || scheme.equals("file");
        }

        boolean isSpecial() {
            return isSpecialScheme(scheme);
        }
    }

    /** The states a setter starts the parser in. */
    public enum State {
        SCHEME_START, SCHEME, NO_SCHEME, SPECIAL_RELATIVE_OR_AUTHORITY, PATH_OR_AUTHORITY, RELATIVE, RELATIVE_SLASH,
        SPECIAL_AUTHORITY_SLASHES, SPECIAL_AUTHORITY_IGNORE_SLASHES, AUTHORITY, HOST, HOSTNAME, PORT, FILE, FILE_SLASH,
        FILE_HOST, PATH_START, PATH, OPAQUE_PATH, QUERY, FRAGMENT,
    }

    private static final Map<String, @Nullable Integer> SPECIAL_PORTS = specialPorts();

    private static Map<String, @Nullable Integer> specialPorts() {
        var ports = new java.util.HashMap<String, @Nullable Integer>();
        ports.put("ftp", 21);
        ports.put("file", null);
        ports.put("http", 80);
        ports.put("https", 443);
        ports.put("ws", 80);
        ports.put("wss", 443);
        return ports;
    }

    static boolean isSpecialScheme(String scheme) {
        return SPECIAL_PORTS.containsKey(scheme);
    }

    private static @Nullable Integer defaultPort(String scheme) {
        return SPECIAL_PORTS.get(scheme);
    }

    // ── Percent-encoding ──────────────────────────────────────────────────────────────────────────────────────────

    private static final int EOF = -1;

    public static final IntPredicate C0_CONTROL = c -> c <= 0x1f || c > 0x7e;
    public static final IntPredicate FRAGMENT = c -> C0_CONTROL.test(c) || c == 0x20 || c == 0x22 || c == 0x3c || c == 0x3e || c == 0x60;
    public static final IntPredicate QUERY = c -> C0_CONTROL.test(c) || c == 0x20 || c == 0x22 || c == 0x23 || c == 0x3c || c == 0x3e;
    public static final IntPredicate SPECIAL_QUERY = c -> QUERY.test(c) || c == 0x27;
    public static final IntPredicate PATH = c -> QUERY.test(c) || c == 0x3f || c == 0x60 || c == 0x7b || c == 0x7d;
    public static final IntPredicate USERINFO = c -> PATH.test(c) || c == 0x2f || c == 0x3a || c == 0x3b || c == 0x3d
        || c == 0x40 || (c >= 0x5b && c <= 0x5e) || c == 0x7c;

    private static final String HEX = "0123456789ABCDEF";

    private static void percentEncode(StringBuilder out, int cp, IntPredicate set) {
        if (cp < 0x80) {
            if (set.test(cp)) {
                out.append('%').append(HEX.charAt(cp >> 4)).append(HEX.charAt(cp & 15));
            } else {
                out.append((char) cp);
            }
            return;
        }
        if (!set.test(cp)) {
            out.appendCodePoint(cp);
            return;
        }
        for (var b : new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8)) {
            var v = b & 0xff;
            out.append('%').append(HEX.charAt(v >> 4)).append(HEX.charAt(v & 15));
        }
    }

    /** Percent-encode every code point of {@code input} that is in {@code set}, as UTF-8. */
    public static String percentEncode(String input, IntPredicate set) {
        var out = new StringBuilder(input.length());
        input.codePoints().forEach(cp -> percentEncode(out, cp, set));
        return out.toString();
    }

    private static int hexValue(int b) {
        if (b >= 0x30 && b <= 0x39) return b - 0x30;
        if (b >= 0x41 && b <= 0x46) return b - 0x41 + 10;
        if (b >= 0x61 && b <= 0x66) return b - 0x61 + 10;
        return -1;
    }

    /** The bytes of {@code input} (UTF-8) with {@code %XX} sequences decoded. */
    public static byte[] percentDecodeBytes(String input) {
        var bytes = input.getBytes(StandardCharsets.UTF_8);
        var out = new byte[bytes.length];
        var n = 0;
        for (var i = 0; i < bytes.length; i++) {
            var b = bytes[i] & 0xff;
            if (b == 0x25 && i + 2 < bytes.length && hexValue(bytes[i + 1]) >= 0 && hexValue(bytes[i + 2]) >= 0) {
                out[n++] = (byte) (hexValue(bytes[i + 1]) * 16 + hexValue(bytes[i + 2]));
                i += 2;
            } else {
                out[n++] = (byte) b;
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** Percent-decode {@code input} and read the bytes as UTF-8 (invalid bytes become U+FFFD). */
    public static String percentDecode(String input) {
        if (input.indexOf('%') < 0) return input;
        return utf8(percentDecodeBytes(input));
    }

    private static String utf8(byte[] bytes) {
        try {
            return Utf8Decoder.decode(bytes, false, true);
        } catch (CodecException e) {
            throw new IllegalStateException("A decoder that is not fatal failed", e);
        }
    }

    // ── Hosts ─────────────────────────────────────────────────────────────────────────────────────────────────────

    private static final String FORBIDDEN_HOST = "\u0000\t\n\r #/:<>?@[\\]^|";

    private static boolean isForbiddenHostCodePoint(int cp) {
        return cp >= 0 && cp < 0x80 && FORBIDDEN_HOST.indexOf(cp) >= 0;
    }

    private static boolean isForbiddenDomainCodePoint(int cp) {
        return isForbiddenHostCodePoint(cp) || cp <= 0x1f || cp == 0x25 || cp == 0x7f;
    }

    // Punycode (RFC 3492) encoding, for non-ASCII labels.
    private static final int BASE = 36, T_MIN = 1, T_MAX = 26, SKEW = 38, DAMP = 700, INITIAL_BIAS = 72, INITIAL_N = 128;

    private static int adapt(int delta, int numPoints, boolean first) {
        delta = first ? delta / DAMP : delta >> 1;
        delta += delta / numPoints;
        var k = 0;
        while (delta > ((BASE - T_MIN) * T_MAX) >> 1) {
            delta = delta / (BASE - T_MIN);
            k += BASE;
        }
        return k + ((BASE - T_MIN + 1) * delta) / (delta + SKEW);
    }

    private static char digit(int d) {
        return (char) (d < 26 ? d + 97 : d + 22);
    }

    static String punycodeEncode(String label) {
        var cps = label.codePoints().toArray();
        var out = new StringBuilder();
        for (var c : cps) if (c < 0x80) out.append((char) c);
        var handled = out.length();
        var basic = handled;
        if (basic > 0) out.append('-');
        int n = INITIAL_N, delta = 0, bias = INITIAL_BIAS;
        while (handled < cps.length) {
            var m = Integer.MAX_VALUE;
            for (var c : cps) if (c >= n && c < m) m = c;
            delta += (m - n) * (handled + 1);
            n = m;
            for (var c : cps) {
                if (c < n) delta++;
                if (c == n) {
                    var q = delta;
                    for (var k = BASE; ; k += BASE) {
                        var t = k <= bias ? T_MIN : k >= bias + T_MAX ? T_MAX : k - bias;
                        if (q < t) break;
                        out.append(digit(t + ((q - t) % (BASE - t))));
                        q = (q - t) / (BASE - t);
                    }
                    out.append(digit(q));
                    bias = adapt(delta, handled + 1, handled == basic);
                    delta = 0;
                    handled++;
                }
            }
            delta++;
            n++;
        }
        return out.toString();
    }

    private static boolean isAscii(String text) {
        for (var i = 0; i < text.length(); i++) if (text.charAt(i) >= 0x80) return false;
        return true;
    }

    /** An approximation of UTS #46 "domain to ASCII" (see the class comment); null is failure. */
    private static @Nullable String domainToAscii(String domain) {
        var mapped = domain;
        if (!isAscii(mapped)) {
            mapped = Normalizer.normalize(mapped, Normalizer.Form.NFKC)
                .replaceAll("[­​⁠﻿]", "")
                .replaceAll("[。．｡]", ".");
        }
        mapped = mapped.toLowerCase(Locale.ROOT);
        if (mapped.isEmpty()) return null;
        var labels = mapped.split("\\.", -1);
        var out = new StringBuilder();
        for (var i = 0; i < labels.length; i++) {
            if (i > 0) out.append('.');
            out.append(isAscii(labels[i]) ? labels[i] : "xn--" + punycodeEncode(labels[i]));
        }
        return out.toString();
    }

    private static @Nullable BigInteger parseIpv4Number(String input) {
        if (input.isEmpty()) return null;
        var radix = 10;
        if (input.length() >= 2 && (input.startsWith("0x") || input.startsWith("0X"))) {
            input = input.substring(2);
            radix = 16;
        } else if (input.length() >= 2 && input.charAt(0) == '0') {
            input = input.substring(1);
            radix = 8;
        }
        if (input.isEmpty()) return BigInteger.ZERO;
        for (var i = 0; i < input.length(); i++) {
            if (Character.digit(input.charAt(i), radix) < 0 || input.charAt(i) >= 0x80) return null;
        }
        return new BigInteger(input, radix);
    }

    private static boolean isAsciiDigits(String text) {
        if (text.isEmpty()) return false;
        for (var i = 0; i < text.length(); i++) {
            var ch = text.charAt(i);
            if (ch < '0' || ch > '9') return false;
        }
        return true;
    }

    private static List<String> splitDots(String input) {
        return new ArrayList<>(List.of(input.split("\\.", -1)));
    }

    private static boolean endsInANumber(String input) {
        var parts = splitDots(input);
        if (parts.getLast().isEmpty()) {
            if (parts.size() == 1) return false;
            parts.removeLast();
        }
        var last = parts.getLast();
        if (isAsciiDigits(last)) return true;
        return parseIpv4Number(last) != null;
    }

    private static @Nullable String parseIpv4(String input) {
        var parts = splitDots(input);
        if (parts.getLast().isEmpty() && parts.size() > 1) parts.removeLast();
        if (parts.size() > 4) return null;
        var numbers = new ArrayList<BigInteger>();
        for (var part : parts) {
            var number = parseIpv4Number(part);
            if (number == null) return null;
            numbers.add(number);
        }
        var limit = BigInteger.valueOf(255);
        for (var i = 0; i < numbers.size() - 1; i++) if (numbers.get(i).compareTo(limit) > 0) return null;
        if (numbers.getLast().compareTo(BigInteger.valueOf(256).pow(5 - numbers.size())) >= 0) return null;
        var ipv4 = numbers.getLast().longValue();
        for (var i = 0; i < numbers.size() - 1; i++) ipv4 += numbers.get(i).longValue() << (8 * (3 - i));
        return ((ipv4 >> 24) & 255) + "." + ((ipv4 >> 16) & 255) + "." + ((ipv4 >> 8) & 255) + "." + (ipv4 & 255);
    }

    private static boolean isHexDigit(int c) {
        return hexValue(c) >= 0;
    }

    private static boolean isAsciiDigit(int c) {
        return c >= 0x30 && c <= 0x39;
    }

    private static int @Nullable [] parseIpv6(String text) {
        var input = text.codePoints().toArray();
        var address = new int[8];
        var pieceIndex = 0;
        var compress = -1;
        var p = 0;

        if (at(input, p) == ':') {
            if (at(input, p + 1) != ':') return null;
            p += 2;
            pieceIndex++;
            compress = pieceIndex;
        }
        while (at(input, p) != EOF) {
            if (pieceIndex == 8) return null;
            if (at(input, p) == ':') {
                if (compress >= 0) return null;
                p++;
                pieceIndex++;
                compress = pieceIndex;
                continue;
            }
            int value = 0, length = 0;
            while (length < 4 && isHexDigit(at(input, p))) {
                value = value * 16 + hexValue(at(input, p));
                p++;
                length++;
            }
            if (at(input, p) == '.') {
                if (length == 0) return null;
                p -= length;
                if (pieceIndex > 6) return null;
                var numbersSeen = 0;
                while (at(input, p) != EOF) {
                    var ipv4Piece = -1;
                    if (numbersSeen > 0) {
                        if (at(input, p) == '.' && numbersSeen < 4) p++;
                        else return null;
                    }
                    if (!isAsciiDigit(at(input, p))) return null;
                    while (isAsciiDigit(at(input, p))) {
                        var number = at(input, p) - '0';
                        if (ipv4Piece == -1) ipv4Piece = number;
                        else if (ipv4Piece == 0) return null;
                        else ipv4Piece = ipv4Piece * 10 + number;
                        if (ipv4Piece > 255) return null;
                        p++;
                    }
                    address[pieceIndex] = address[pieceIndex] * 0x100 + ipv4Piece;
                    numbersSeen++;
                    if (numbersSeen == 2 || numbersSeen == 4) pieceIndex++;
                }
                if (numbersSeen != 4) return null;
                break;
            } else if (at(input, p) == ':') {
                p++;
                if (at(input, p) == EOF) return null;
            } else if (at(input, p) != EOF) {
                return null;
            }
            address[pieceIndex] = value;
            pieceIndex++;
        }
        if (compress >= 0) {
            var swaps = pieceIndex - compress;
            pieceIndex = 7;
            while (pieceIndex != 0 && swaps > 0) {
                var target = compress + swaps - 1;
                var tmp = address[pieceIndex];
                address[pieceIndex] = address[target];
                address[target] = tmp;
                pieceIndex--;
                swaps--;
            }
        } else if (pieceIndex != 8) {
            return null;
        }
        return address;
    }

    private static int at(int[] input, int i) {
        return i >= 0 && i < input.length ? input[i] : EOF;
    }

    private static String serializeIpv6(int[] address) {
        // The first longest run of at least two zero pieces is compressed.
        int best = -1, bestLength = 1;
        for (var i = 0; i < 8; ) {
            if (address[i] != 0) {
                i++;
                continue;
            }
            var j = i;
            while (j < 8 && address[j] == 0) j++;
            if (j - i > bestLength) {
                best = i;
                bestLength = j - i;
            }
            i = j;
        }
        var out = new StringBuilder();
        var ignore0 = false;
        for (var i = 0; i < 8; i++) {
            if (ignore0 && address[i] == 0) continue;
            ignore0 = false;
            if (best == i) {
                out.append(i == 0 ? "::" : ":");
                ignore0 = true;
                continue;
            }
            out.append(Integer.toHexString(address[i]));
            if (i != 7) out.append(':');
        }
        return out.toString();
    }

    /** The host parser; null is failure. */
    private static @Nullable String parseHost(String input, boolean isOpaque) {
        if (input.startsWith("[")) {
            if (!input.endsWith("]") || input.length() < 2) return null;
            var address = parseIpv6(input.substring(1, input.length() - 1));
            return address == null ? null : "[" + serializeIpv6(address) + "]";
        }
        if (isOpaque) {
            if (input.codePoints().anyMatch(WhatwgUrl::isForbiddenHostCodePoint)) return null;
            return percentEncode(input, C0_CONTROL);
        }
        var ascii = domainToAscii(percentDecode(input));
        if (ascii == null) return null;
        if (ascii.codePoints().anyMatch(WhatwgUrl::isForbiddenDomainCodePoint)) return null;
        if (endsInANumber(ascii)) return parseIpv4(ascii);
        return ascii;
    }

    // ── The basic URL parser ──────────────────────────────────────────────────────────────────────────────────────

    private static boolean isAlpha(int c) {
        return (c >= 0x41 && c <= 0x5a) || (c >= 0x61 && c <= 0x7a);
    }

    private static boolean isWindowsDriveLetter(String s) {
        return s.length() == 2 && isAlpha(s.charAt(0)) && (s.charAt(1) == ':' || s.charAt(1) == '|');
    }

    private static boolean isNormalizedWindowsDriveLetter(String s) {
        return s.length() == 2 && isAlpha(s.charAt(0)) && s.charAt(1) == ':';
    }

    private static boolean startsWithWindowsDriveLetter(int[] cps, int from) {
        if (cps.length - from < 2) return false;
        if (!isAlpha(cps[from]) || (cps[from + 1] != 0x3a && cps[from + 1] != 0x7c)) return false;
        if (cps.length - from == 2) return true;
        var third = cps[from + 2];
        return third == 0x2f || third == 0x5c || third == 0x3f || third == 0x23;
    }

    private static boolean isSingleDot(String s) {
        return s.equals(".") || s.equalsIgnoreCase("%2e");
    }

    private static boolean isDoubleDot(String s) {
        s = s.toLowerCase(Locale.ROOT);
        return s.equals("..") || s.equals(".%2e") || s.equals("%2e.") || s.equals("%2e%2e");
    }

    private static void shortenPath(UrlRecord url) {
        var path = url.path;
        if (url.scheme.equals("file") && path.size() == 1 && isNormalizedWindowsDriveLetter(path.getFirst())) return;
        if (!path.isEmpty()) path.removeLast();
    }

    private static boolean isC0ControlOrSpace(char c) {
        return c <= 0x20;
    }

    private static String stripC0AndSpace(String input) {
        int start = 0, end = input.length();
        while (start < end && isC0ControlOrSpace(input.charAt(start))) start++;
        while (end > start && isC0ControlOrSpace(input.charAt(end - 1))) end--;
        return input.substring(start, end);
    }

    private static String removeTabsAndNewlines(String input) {
        if (input.indexOf('\t') < 0 && input.indexOf('\n') < 0 && input.indexOf('\r') < 0) return input;
        var out = new StringBuilder(input.length());
        for (var i = 0; i < input.length(); i++) {
            var c = input.charAt(i);
            if (c != '\t' && c != '\n' && c != '\r') out.append(c);
        }
        return out.toString();
    }

    private static boolean endsComponent(int c, UrlRecord record) {
        return c == EOF || c == 0x2f || c == 0x3f || c == 0x23 || (record.isSpecial() && c == 0x5c);
    }

    /** Parse {@code input} against {@code base}: a new record, or null on failure. */
    public static @Nullable UrlRecord parse(String input, @Nullable UrlRecord base) {
        return basicParse(input, base, null, null);
    }

    /** Parse {@code input} and then {@code base}, as {@code new URL(input, base)} does: null on failure of either. */
    public static @Nullable UrlRecord parse(String input, @Nullable String base) {
        UrlRecord baseRecord = null;
        if (base != null) {
            baseRecord = parse(base, (UrlRecord) null);
            if (baseRecord == null) return null;
        }
        return parse(input, baseRecord);
    }

    /**
     * Run the basic URL parser. Without {@code url} a new record is returned (null on failure). With {@code url} and a
     * state override the record is changed in place, and the result is null only if that failed.
     */
    @SuppressWarnings("StatementWithEmptyBody")
    private static @Nullable UrlRecord basicParse(String input, @Nullable UrlRecord base, @Nullable UrlRecord url, @Nullable State override) {
        var record = url != null ? url : new UrlRecord();
        if (url == null) input = stripC0AndSpace(input);
        input = removeTabsAndNewlines(input);

        var cps = input.codePoints().toArray();
        var state = override != null ? override : State.SCHEME_START;
        var buffer = new StringBuilder();
        boolean atSignSeen = false, insideBrackets = false, passwordTokenSeen = false;
        var pointer = 0;

        for (; ; pointer++) {
            var c = pointer < cps.length ? cps[pointer] : EOF;

            switch (state) {
                case SCHEME_START -> {
                    if (isAlpha(c)) {
                        buffer.append(Character.toLowerCase((char) c));
                        state = State.SCHEME;
                    } else if (override == null) {
                        state = State.NO_SCHEME;
                        pointer--;
                    } else {
                        return null;
                    }
                }
                case SCHEME -> {
                    if (isAlpha(c) || isAsciiDigit(c) || c == 0x2b || c == 0x2d || c == 0x2e) {
                        buffer.append(Character.toLowerCase((char) c));
                    } else if (c == 0x3a) {
                        var scheme = buffer.toString();
                        if (override != null) {
                            if (isSpecialScheme(record.scheme) != isSpecialScheme(scheme)) return record;
                            if ((record.includesCredentials() || record.port != null) && scheme.equals("file")) return record;
                            if (record.scheme.equals("file") && Objects.equals(record.host, "")) return record;
                        }
                        record.scheme = scheme;
                        if (override != null) {
                            if (record.port != null && record.port.equals(defaultPort(record.scheme))) record.port = null;
                            return record;
                        }
                        buffer.setLength(0);
                        if (record.scheme.equals("file")) {
                            state = State.FILE;
                        } else if (record.isSpecial() && base != null && base.scheme.equals(record.scheme)) {
                            state = State.SPECIAL_RELATIVE_OR_AUTHORITY;
                        } else if (record.isSpecial()) {
                            state = State.SPECIAL_AUTHORITY_SLASHES;
                        } else if (at(cps, pointer + 1) == 0x2f) {
                            state = State.PATH_OR_AUTHORITY;
                            pointer++;
                        } else {
                            record.opaquePath = "";
                            state = State.OPAQUE_PATH;
                        }
                    } else if (override == null) {
                        buffer.setLength(0);
                        state = State.NO_SCHEME;
                        pointer = -1;
                    } else {
                        return null;
                    }
                }
                case NO_SCHEME -> {
                    if (base == null || (base.hasOpaquePath() && c != 0x23)) return null;
                    if (base.hasOpaquePath() && c == 0x23) {
                        record.scheme = base.scheme;
                        record.opaquePath = base.opaquePath;
                        record.query = base.query;
                        record.fragment = "";
                        state = State.FRAGMENT;
                    } else if (!base.scheme.equals("file")) {
                        state = State.RELATIVE;
                        pointer--;
                    } else {
                        state = State.FILE;
                        pointer--;
                    }
                }
                case SPECIAL_RELATIVE_OR_AUTHORITY -> {
                    if (c == 0x2f && at(cps, pointer + 1) == 0x2f) {
                        state = State.SPECIAL_AUTHORITY_IGNORE_SLASHES;
                        pointer++;
                    } else {
                        state = State.RELATIVE;
                        pointer--;
                    }
                }
                case PATH_OR_AUTHORITY -> {
                    if (c == 0x2f) {
                        state = State.AUTHORITY;
                    } else {
                        state = State.PATH;
                        pointer--;
                    }
                }
                case RELATIVE -> {
                    Objects.requireNonNull(base);
                    record.scheme = base.scheme;
                    if (c == 0x2f || (record.isSpecial() && c == 0x5c)) {
                        state = State.RELATIVE_SLASH;
                    } else {
                        record.username = base.username;
                        record.password = base.password;
                        record.host = base.host;
                        record.port = base.port;
                        record.path = new ArrayList<>(base.path);
                        record.query = base.query;
                        if (c == 0x3f) {
                            record.query = "";
                            state = State.QUERY;
                        } else if (c == 0x23) {
                            record.fragment = "";
                            state = State.FRAGMENT;
                        } else if (c != EOF) {
                            record.query = null;
                            shortenPath(record);
                            state = State.PATH;
                            pointer--;
                        }
                    }
                }
                case RELATIVE_SLASH -> {
                    Objects.requireNonNull(base);
                    if (record.isSpecial() && (c == 0x2f || c == 0x5c)) {
                        state = State.SPECIAL_AUTHORITY_IGNORE_SLASHES;
                    } else if (c == 0x2f) {
                        state = State.AUTHORITY;
                    } else {
                        record.username = base.username;
                        record.password = base.password;
                        record.host = base.host;
                        record.port = base.port;
                        state = State.PATH;
                        pointer--;
                    }
                }
                case SPECIAL_AUTHORITY_SLASHES -> {
                    if (c == 0x2f && at(cps, pointer + 1) == 0x2f) {
                        pointer++;
                    } else {
                        pointer--;
                    }
                    state = State.SPECIAL_AUTHORITY_IGNORE_SLASHES;
                }
                case SPECIAL_AUTHORITY_IGNORE_SLASHES -> {
                    if (c != 0x2f && c != 0x5c) {
                        state = State.AUTHORITY;
                        pointer--;
                    }
                }
                case AUTHORITY -> {
                    if (c == 0x40) {
                        if (atSignSeen) buffer.insert(0, "%40");
                        atSignSeen = true;
                        var username = new StringBuilder(record.username);
                        var password = new StringBuilder(record.password);
                        var text = buffer.toString();
                        for (var cp : text.codePoints().toArray()) {
                            if (cp == 0x3a && !passwordTokenSeen) {
                                passwordTokenSeen = true;
                                continue;
                            }
                            percentEncode(passwordTokenSeen ? password : username, cp, USERINFO);
                        }
                        record.username = username.toString();
                        record.password = password.toString();
                        buffer.setLength(0);
                    } else if (endsComponent(c, record)) {
                        if (atSignSeen && buffer.isEmpty()) return null;
                        pointer -= buffer.codePointCount(0, buffer.length()) + 1;
                        buffer.setLength(0);
                        state = State.HOST;
                    } else {
                        buffer.appendCodePoint(c);
                    }
                }
                case HOST, HOSTNAME -> {
                    if (override != null && record.scheme.equals("file")) {
                        pointer--;
                        state = State.FILE_HOST;
                    } else if (c == 0x3a && !insideBrackets) {
                        if (buffer.isEmpty()) return null;
                        if (override == State.HOSTNAME) return null;
                        var host = parseHost(buffer.toString(), !record.isSpecial());
                        if (host == null) return null;
                        record.host = host;
                        buffer.setLength(0);
                        state = State.PORT;
                    } else if (endsComponent(c, record)) {
                        pointer--;
                        if (record.isSpecial() && buffer.isEmpty()) return null;
                        if (override != null && buffer.isEmpty() && (record.includesCredentials() || record.port != null)) {
                            return null;
                        }
                        var host = parseHost(buffer.toString(), !record.isSpecial());
                        if (host == null) return null;
                        record.host = host;
                        buffer.setLength(0);
                        state = State.PATH_START;
                        if (override != null) return record;
                    } else {
                        if (c == 0x5b) insideBrackets = true;
                        if (c == 0x5d) insideBrackets = false;
                        buffer.appendCodePoint(c);
                    }
                }
                case PORT -> {
                    if (isAsciiDigit(c)) {
                        buffer.append((char) c);
                    } else if (endsComponent(c, record) || override != null) {
                        if (!buffer.isEmpty()) {
                            var port = new BigInteger(buffer.toString());
                            if (port.compareTo(BigInteger.valueOf(65535)) > 0) return null;
                            var value = port.intValue();
                            record.port = Objects.equals(value, defaultPort(record.scheme)) ? null : value;
                            buffer.setLength(0);
                            if (override != null) return record;
                        }
                        if (override != null) return null;
                        state = State.PATH_START;
                        pointer--;
                    } else {
                        return null;
                    }
                }
                case FILE -> {
                    record.scheme = "file";
                    record.host = "";
                    if (c == 0x2f || c == 0x5c) {
                        state = State.FILE_SLASH;
                    } else if (base != null && base.scheme.equals("file")) {
                        record.host = base.host;
                        record.path = new ArrayList<>(base.path);
                        record.query = base.query;
                        if (c == 0x3f) {
                            record.query = "";
                            state = State.QUERY;
                        } else if (c == 0x23) {
                            record.fragment = "";
                            state = State.FRAGMENT;
                        } else if (c != EOF) {
                            record.query = null;
                            if (!startsWithWindowsDriveLetter(cps, pointer)) shortenPath(record);
                            else record.path = new ArrayList<>();
                            state = State.PATH;
                            pointer--;
                        }
                    } else {
                        state = State.PATH;
                        pointer--;
                    }
                }
                case FILE_SLASH -> {
                    if (c == 0x2f || c == 0x5c) {
                        state = State.FILE_HOST;
                    } else {
                        if (base != null && base.scheme.equals("file")) {
                            record.host = base.host;
                            if (!startsWithWindowsDriveLetter(cps, pointer) && !base.path.isEmpty()
                                && isNormalizedWindowsDriveLetter(base.path.getFirst())) {
                                record.path.add(base.path.getFirst());
                            }
                        }
                        state = State.PATH;
                        pointer--;
                    }
                }
                case FILE_HOST -> {
                    if (c == EOF || c == 0x2f || c == 0x5c || c == 0x3f || c == 0x23) {
                        pointer--;
                        var text = buffer.toString();
                        if (override == null && isWindowsDriveLetter(text)) {
                            state = State.PATH;
                        } else if (text.isEmpty()) {
                            record.host = "";
                            if (override != null) return record;
                            state = State.PATH_START;
                        } else {
                            var host = parseHost(text, !record.isSpecial());
                            if (host == null) return null;
                            if (host.equals("localhost")) host = "";
                            record.host = host;
                            if (override != null) return record;
                            buffer.setLength(0);
                            state = State.PATH_START;
                        }
                    } else {
                        buffer.appendCodePoint(c);
                    }
                }
                case PATH_START -> {
                    if (record.isSpecial()) {
                        state = State.PATH;
                        if (c != 0x2f && c != 0x5c) pointer--;
                    } else if (override == null && c == 0x3f) {
                        record.query = "";
                        state = State.QUERY;
                    } else if (override == null && c == 0x23) {
                        record.fragment = "";
                        state = State.FRAGMENT;
                    } else if (c != EOF) {
                        state = State.PATH;
                        if (c != 0x2f) pointer--;
                    } else if (override != null && record.host == null) {
                        record.path.add("");
                    }
                }
                case PATH -> {
                    var special = record.isSpecial();
                    if (c == EOF || c == 0x2f || (special && c == 0x5c) || (override == null && (c == 0x3f || c == 0x23))) {
                        var slash = c == 0x2f || (special && c == 0x5c);
                        var segment = buffer.toString();
                        if (isDoubleDot(segment)) {
                            shortenPath(record);
                            if (!slash) record.path.add("");
                        } else if (isSingleDot(segment) && !slash) {
                            record.path.add("");
                        } else if (!isSingleDot(segment)) {
                            if (record.scheme.equals("file") && record.path.isEmpty() && isWindowsDriveLetter(segment)) {
                                segment = segment.charAt(0) + ":";
                            }
                            record.path.add(segment);
                        }
                        buffer.setLength(0);
                        if (c == 0x3f) {
                            record.query = "";
                            state = State.QUERY;
                        }
                        if (c == 0x23) {
                            record.fragment = "";
                            state = State.FRAGMENT;
                        }
                    } else {
                        percentEncode(buffer, c, PATH);
                    }
                }
                case OPAQUE_PATH -> {
                    if (c == 0x3f) {
                        record.query = "";
                        state = State.QUERY;
                    } else if (c == 0x23) {
                        record.fragment = "";
                        state = State.FRAGMENT;
                    } else if (c != EOF) {
                        var path = new StringBuilder(Objects.requireNonNull(record.opaquePath));
                        percentEncode(path, c, C0_CONTROL);
                        record.opaquePath = path.toString();
                    }
                }
                case QUERY -> {
                    if ((override == null && c == 0x23) || c == EOF) {
                        var query = record.query == null ? "" : record.query;
                        record.query = query + percentEncode(buffer.toString(), record.isSpecial() ? SPECIAL_QUERY : QUERY);
                        buffer.setLength(0);
                        if (c == 0x23) {
                            record.fragment = "";
                            state = State.FRAGMENT;
                        }
                    } else {
                        buffer.appendCodePoint(c);
                    }
                }
                case FRAGMENT -> {
                    if (c != EOF) {
                        var fragment = new StringBuilder(record.fragment == null ? "" : record.fragment);
                        percentEncode(fragment, c, FRAGMENT);
                        record.fragment = fragment.toString();
                    }
                }
            }

            if (pointer >= cps.length) break;
        }
        return record;
    }

    // ── Serializing ───────────────────────────────────────────────────────────────────────────────────────────────

    public static String serializePath(UrlRecord url) {
        if (url.opaquePath != null) return url.opaquePath;
        var out = new StringBuilder();
        for (var segment : url.path) out.append('/').append(segment);
        return out.toString();
    }

    /** The host and port as the {@code host} getter gives them ({@code example.com:8080}). */
    public static String serializeHost(UrlRecord url) {
        return (url.host == null ? "" : url.host) + (url.port == null ? "" : ":" + url.port);
    }

    public static String serialize(UrlRecord url, boolean excludeFragment) {
        var out = new StringBuilder(url.scheme).append(':');
        if (url.host != null) {
            out.append("//");
            if (url.includesCredentials()) {
                out.append(url.username);
                if (!url.password.isEmpty()) out.append(':').append(url.password);
                out.append('@');
            }
            out.append(serializeHost(url));
        } else if (url.opaquePath == null && url.path.size() > 1 && url.path.getFirst().isEmpty()) {
            out.append("/.");
        }
        out.append(serializePath(url));
        if (url.query != null) out.append('?').append(url.query);
        if (!excludeFragment && url.fragment != null) out.append('#').append(url.fragment);
        return out.toString();
    }

    public static String origin(UrlRecord url) {
        return switch (url.scheme) {
            case "ftp", "http", "https", "ws", "wss" -> url.scheme + "://" + serializeHost(url);
            default -> "null";
        };
    }

    // ── The setters ───────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * Apply the setter of {@code component} to {@code url} in place, as the {@code URL} class's setters do (the state
     * override changes what it got to before a failure, as the standard's setters do). {@code href} is not one: parse
     * the new value instead; {@code query} sets the query as it is (empty: none), for {@code URLSearchParams}.
     *
     * @throws IllegalArgumentException If the component is not one of the setters.
     */
    public static void set(UrlRecord url, String component, String value) {
        switch (component) {
            case "protocol" -> basicParse(value + ":", null, url, State.SCHEME_START);
            case "username" -> {
                if (!url.cannotHaveCredentialsOrPort()) url.username = percentEncode(value, USERINFO);
            }
            case "password" -> {
                if (!url.cannotHaveCredentialsOrPort()) url.password = percentEncode(value, USERINFO);
            }
            case "host" -> {
                if (!url.hasOpaquePath()) basicParse(value, null, url, State.HOST);
            }
            case "hostname" -> {
                if (!url.hasOpaquePath()) basicParse(value, null, url, State.HOSTNAME);
            }
            case "port" -> {
                if (url.cannotHaveCredentialsOrPort()) return;
                if (value.isEmpty()) url.port = null;
                else basicParse(value, null, url, State.PORT);
            }
            case "pathname" -> {
                if (url.hasOpaquePath()) return;
                url.path = new ArrayList<>();
                basicParse(value, null, url, State.PATH_START);
            }
            case "search" -> {
                if (value.isEmpty()) {
                    url.query = null;
                    return;
                }
                url.query = "";
                basicParse(value.startsWith("?") ? value.substring(1) : value, null, url, State.QUERY);
            }
            case "hash" -> {
                if (value.isEmpty()) {
                    url.fragment = null;
                    return;
                }
                url.fragment = "";
                basicParse(value.startsWith("#") ? value.substring(1) : value, null, url, State.FRAGMENT);
            }
            case "query" -> url.query = value.isEmpty() ? null : value;
            default -> throw new IllegalArgumentException("Unknown URL component '" + component + "'");
        }
    }

    // ── application/x-www-form-urlencoded ─────────────────────────────────────────────────────────────────────────

    /** A name and its value. */
    public record Pair(String name, String value) {
    }

    /** Encode one name or value: spaces as {@code +}, the rest of the urlencoded set as {@code %XX}. */
    public static String formEncode(String input) {
        var out = new StringBuilder(input.length());
        for (var raw : input.getBytes(StandardCharsets.UTF_8)) {
            var b = raw & 0xff;
            if (b == 0x20) {
                out.append('+');
            } else if (b == 0x2a || b == 0x2d || b == 0x2e || b == 0x5f || (b >= 0x30 && b <= 0x39)
                || (b >= 0x41 && b <= 0x5a) || (b >= 0x61 && b <= 0x7a)) {
                out.append((char) b);
            } else {
                out.append('%').append(HEX.charAt(b >> 4)).append(HEX.charAt(b & 15));
            }
        }
        return out.toString();
    }

    private static String formDecode(String input) {
        return percentDecode(input.replace('+', ' '));
    }

    /** Parse {@code application/x-www-form-urlencoded} text into its pairs, in order. */
    public static List<Pair> parseForm(String input) {
        var list = new ArrayList<Pair>();
        for (var sequence : input.split("&", -1)) {
            if (sequence.isEmpty()) continue;
            var eq = sequence.indexOf('=');
            var name = eq < 0 ? sequence : sequence.substring(0, eq);
            var value = eq < 0 ? "" : sequence.substring(eq + 1);
            list.add(new Pair(formDecode(name), formDecode(value)));
        }
        return list;
    }
}
