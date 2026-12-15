// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.url;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The parser on cases of the URL Standard's web platform tests (urltestdata.json). The JS {@code URL} tests
 * ({@code src/test/ts/stdio/url.ts}) and Lua's ({@code src/test/lua/stdio/url.lua}) cover it through the languages.
 */
class WhatwgUrlTest {
    private static String href(String input, String base) {
        var url = WhatwgUrl.parse(input, base.isEmpty() ? null : base);
        return url == null ? "FAIL" : WhatwgUrl.serialize(url, false);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "  HTTP://User:Pass@EXAMPLE.com:80/a/../b|  |http://User:Pass@example.com/b",
        "https://h:443/x?y#z|                       |https://h/x?y#z",
        "g;x?y#s|                     http://a/b/c/d;p?q|http://a/b/c/g;x?y#s",
        "../../../g|                  http://a/b/c/d;p?q|http://a/g",
        "//g|                         http://a/b/c/d;p?q|http://g/",
        "?y|                          http://a/b/c/d;p?q|http://a/b/c/d;p?y",
        "#s|                          http://a/b/c/d;p?q|http://a/b/c/d;p?q#s",
        "http://[1:0::]|                                |http://[1::]/",
        "http://[::127.0.0.1]|                          |http://[::7f00:1]/",
        "http://[0:0:0:0:0:0:13.1.68.3]|                |http://[::d01:4403]/",
        "http://0x7f.0.0.1|                             |http://127.0.0.1/",
        "http://4294967295|                             |http://255.255.255.255/",
        "http://4294967296|                             |FAIL",
        "http://1.2.3.4.5|                              |FAIL",
        "http://ExAmPlE.CoM|                            |http://example.com/",
        "http://www.ÄÖÜ.de|                             |http://www.xn--4ca0bs.de/",
        "http://a.b%2Ec/|                               |http://a.b.c/",
        "http://a b/|                                   |FAIL",
        "http://[::1|                                   |FAIL",
        "http://h:65536|                                |FAIL",
        "file://localhost/x|                            |file:///x",
        "/x|                          file:///C:/a/b    |file:///C:/x",
        "mailto:a b@c|                                  |mailto:a b@c",
        "non-spec:/.//p|                                |non-spec:/.//p",
        "sc://ñ/x|                                      |sc://%C3%B1/x",
        "http://h/a/%2e%2E/b|                          |http://h/b",
        "http://h/ü?ü#ü|                                |http://h/%C3%BC?%C3%BC#%C3%BC",
        "x|                                             |FAIL",
        "x|                           mailto:a          |FAIL",
    })
    void parses(String input, String base, String expected) {
        assertEquals(expected, href(input, base == null ? "" : base.strip()));
    }

    private static WhatwgUrl.UrlRecord url(String href) {
        return Objects.requireNonNull(WhatwgUrl.parse(href, (String) null));
    }

    @Test
    void dropsTabsNewlinesAndDriveLetterPipes() {
        assertEquals("http://example.org/", href("http://example\t.\norg", ""));
        assertEquals("file:///C:/foo", href("file:///C|/foo", ""));
    }

    @Test
    void settersFollowTheStandard() {
        var url = url("https://user@example.com:8080/p?q#f");
        WhatwgUrl.set(url, "protocol", "http");
        WhatwgUrl.set(url, "port", "80");
        WhatwgUrl.set(url, "hostname", "Other.ORG");
        WhatwgUrl.set(url, "pathname", "a b/../c");
        WhatwgUrl.set(url, "search", "?x=1");
        WhatwgUrl.set(url, "hash", "");
        WhatwgUrl.set(url, "password", "p@ss");
        assertEquals("http://user:p%40ss@other.org/c?x=1", WhatwgUrl.serialize(url, false));

        WhatwgUrl.set(url, "protocol", "mailto");
        assertEquals("http", url.scheme, "a special scheme cannot become a non-special one");
        WhatwgUrl.set(url, "port", "x");
        assertNull(url.port, "a port that is no number is ignored");
        WhatwgUrl.set(url, "host", "h:99");
        assertEquals("h", url.host);
        assertEquals(99, url.port);

        var opaque = url("mailto:a@b");
        WhatwgUrl.set(opaque, "pathname", "/x");
        WhatwgUrl.set(opaque, "username", "u");
        assertEquals("mailto:a@b", WhatwgUrl.serialize(opaque, false));
    }

    @Test
    void originOfSpecialSchemesOnly() {
        assertEquals("https://h:1", WhatwgUrl.origin(url("https://u@h:1/p")));
        assertEquals("null", WhatwgUrl.origin(url("file:///x")));
        assertEquals("null", WhatwgUrl.origin(url("sc://h/")));
    }

    @Test
    void formUrlencoded() {
        assertEquals(
            List.of(new WhatwgUrl.Pair("a", "1"), new WhatwgUrl.Pair("b c", "ü"), new WhatwgUrl.Pair("d", ""),
                new WhatwgUrl.Pair("%zz", "=")),
            WhatwgUrl.parseForm("a=1&&b+c=%C3%BC&d&%zz==")
        );
        assertEquals("a+b%26c%3D*-._%C3%BC", WhatwgUrl.formEncode("a b&c=*-._ü"));
    }

    @Test
    void punycode() {
        assertEquals("bcher-kva", WhatwgUrl.punycodeEncode("bücher"));
        assertEquals("wgv71a119e", WhatwgUrl.punycodeEncode("日本語"));
    }
}
