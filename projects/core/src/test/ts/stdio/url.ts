// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// URL and URLSearchParams (#67, 17.6): the URL Standard's parser (schemes, relative references, IPv4 / IPv6 hosts,
// percent-encoding, file URLs), the setters and the live `searchParams`. Run by StdioLibraryTest.

import * as prelude from './prelude';

const eq = prelude.eq, throws = prelude.throws;

eq(typeof Object.getOwnPropertyDescriptor(globalThis, 'URL')!.get, 'function', 'URL is lazy');
eq(typeof URL, 'function');
eq(typeof Object.getOwnPropertyDescriptor(globalThis, 'URL')!.value, 'function', 'and a plain value after the first use');

/** The href of `new URL(input, base)`, or 'ERR' if it does not parse. */
function href(input: string, base?: string): string {
    try {
        return new URL(input, base).href;
    } catch (e) {
        return 'ERR';
    }
}

// ── parsing ──
let url = new URL('https://user:pa ss@EXAMPLE.com:443/a/./b/../c?x=1 2#fr ag');
eq(url.href, 'https://user:pa%20ss@example.com/a/c?x=1%202#fr%20ag');
eq(url.protocol, 'https:');
eq(url.username, 'user');
eq(url.password, 'pa%20ss');
eq(url.host, 'example.com', 'the default port is dropped');
eq(url.hostname, 'example.com');
eq(url.port, '');
eq(url.pathname, '/a/c');
eq(url.search, '?x=1%202');
eq(url.hash, '#fr%20ag');
eq(url.origin, 'https://example.com');
eq(String(url), url.href);
eq(JSON.stringify({ u: url }), '{"u":"' + url.href + '"}');
eq(Object.prototype.toString.call(url), '[object URL]');

url = new URL('http://example.com:8080');
eq(url.href, 'http://example.com:8080/', 'an empty path of a special URL is /');
eq(url.port, '8080');
eq(url.host, 'example.com:8080');
eq(url.origin, 'http://example.com:8080');

// relative references against a base (RFC 3986 section 5.4, as the URL Standard resolves them)
const base = 'http://a/b/c/d;p?q';
const relative: [string, string][] = [
    ['g', 'http://a/b/c/g'], ['./g', 'http://a/b/c/g'], ['g/', 'http://a/b/c/g/'], ['/g', 'http://a/g'],
    ['//g', 'http://g/'], ['?y', 'http://a/b/c/d;p?y'], ['g?y', 'http://a/b/c/g?y'], ['#s', 'http://a/b/c/d;p?q#s'],
    ['g#s', 'http://a/b/c/g#s'], ['g?y#s', 'http://a/b/c/g?y#s'], [';x', 'http://a/b/c/;x'], ['g;x', 'http://a/b/c/g;x'],
    ['', 'http://a/b/c/d;p?q'], ['.', 'http://a/b/c/'], ['./', 'http://a/b/c/'], ['..', 'http://a/b/'], ['../', 'http://a/b/'],
    ['../g', 'http://a/b/g'], ['../..', 'http://a/'], ['../../g', 'http://a/g'], ['../../../g', 'http://a/g'],
    ['/./g', 'http://a/g'], ['g.', 'http://a/b/c/g.'], ['.g', 'http://a/b/c/.g'], ['g..', 'http://a/b/c/g..'],
    ['./../g', 'http://a/b/g'], ['g/./h', 'http://a/b/c/g/h'], ['g/../h', 'http://a/b/c/h'], ['g;x=1/../y', 'http://a/b/c/y'],
    ['https:g', 'https://g/'], ['http:g', 'http://a/b/c/g'], ['/%2e/x', 'http://a/x'], ['a/%2E%2e/b', 'http://a/b/c/b'],
];
for (let [input, expected] of relative) eq(href(input, base), expected, 'resolve ' + JSON.stringify(input));
eq(href('x', 'mailto:a@b'), 'ERR', 'an opaque base cannot resolve a path');
eq(href('#f', 'mailto:a@b'), 'mailto:a@b#f', 'but a fragment');
eq(href('/x'), 'ERR', 'relative without a base');
eq(href('/x', 'not a url'), 'ERR', 'with an invalid base');

// special schemes treat backslashes as slashes and strip tabs / newlines
eq(href('http:\\\\a\\b\\c'), 'http://a/b/c');
eq(href('ht\ttp://a/\nb'), 'http://a/b');
eq(href('  http://a/  '), 'http://a/', 'surrounding spaces are stripped');
eq(href('HTTP://A/B'), 'http://a/B');
eq(href('http:/a'), 'http://a/', 'special schemes ignore missing slashes');
eq(href('http:///a'), 'http://a/');

// hosts
eq(new URL('http://[::1]:8080/').host, '[::1]:8080');
eq(new URL('http://[::1]:8080/').hostname, '[::1]');
eq(new URL('http://[2001:0db8:0:0:0:0:0:1]/').hostname, '[2001:db8::1]', 'IPv6 is compressed');
eq(new URL('http://[::ffff:1.2.3.4]/').hostname, '[::ffff:102:304]');
eq(new URL('http://[1:0:0:2:0:0:0:3]/').hostname, '[1:0:0:2::3]', 'the longest run of zeros');
eq(new URL('http://[0:0:0:0:0:0:0:0]/').hostname, '[::]');
eq(new URL('http://[1:2:3:4:5:6:7:8]/').hostname, '[1:2:3:4:5:6:7:8]');
for (let bad of ['http://[::1', 'http://[1::2::3]/', 'http://[:1]/', 'http://[1:2:3:4:5:6:7:8:9]/', 'http://[::1.2.3]/', 'http://[g::1]/']) {
    eq(href(bad), 'ERR', bad);
}
eq(new URL('http://0x7f.1/').hostname, '127.0.0.1', 'IPv4 in hex and short form');
eq(new URL('http://1.2.3/').hostname, '1.2.0.3');
eq(new URL('http://0300.0250.0.1/').hostname, '192.168.0.1', 'octal');
eq(new URL('http://3232235777/').hostname, '192.168.1.1', 'a single number');
eq(new URL('http://1.2.3.4./').hostname, '1.2.3.4');
eq(href('http://192.168.0.257/'), 'ERR');
eq(href('http://1.2.3.4.5/'), 'ERR', 'five parts: not an IPv4 address, but ends in a number');
eq(new URL('http://example.123.com/').hostname, 'example.123.com');
eq(href('http://exa mple.com/'), 'ERR');
eq(href('http://a<b/'), 'ERR');
eq(href('http://a%b/'), 'ERR');
eq(href('http:///'), 'ERR', 'a special URL needs a host');
eq(href('http://a:b/'), 'ERR');
eq(href('http://a:65536/'), 'ERR');
eq(href('http://@/'), 'ERR');
eq(new URL('http://a:65535/').port, '65535');
eq(new URL('http://%41.com/').hostname, 'a.com', 'percent-decoded host');
eq(new URL('http://münchen.de/ü?ü#ü').href, 'http://xn--mnchen-3ya.de/%C3%BC?%C3%BC#%C3%BC', 'IDNA and UTF-8 percent-encoding');
eq(new URL('http://EXAMPLE.COM.').hostname, 'example.com.', 'a trailing dot stays');
eq(new URL('foo://EXAMPLE.com/').host, 'EXAMPLE.com', 'non-special hosts are opaque');

// credentials and encoding
eq(new URL('http://%75ser:p%40ss@a/').href, 'http://%75ser:p%40ss@a/');
eq(new URL('http://u@v:w@a/').username, 'u%40v', 'only the last @ separates');
eq(new URL("http://a/a b\"c<d>e`f{g}h?k l'm#n o").href, "http://a/a%20b%22c%3Cd%3Ee%60f%7Bg%7Dh?k%20l%27m#n%20o");
eq(new URL('foo://a/?k l\'m').href, "foo://a/?k%20l'm", "the special-query set only encodes ' for special schemes");

// other schemes
url = new URL('mailto:a@b.c?subject=hi');
eq(url.pathname, 'a@b.c');
eq(url.search, '?subject=hi');
eq(url.origin, 'null');
eq(url.host, '');
eq(new URL('data:text/plain,hi there').href, 'data:text/plain,hi there');
eq(new URL('javascript:alert(1)').pathname, 'alert(1)');
url = new URL('foo://bar:81/baz/../qux');
eq(url.host, 'bar:81');
eq(url.pathname, '/qux');
eq(new URL('foo:/a/b').pathname, '/a/b');
eq(new URL('foo:a/b').pathname, 'a/b');
eq(new URL('foo:/..//x').href, 'foo:/.//x', 'an empty first segment needs /. to survive');
eq(new URL('ws://a:80/').href, 'ws://a/');
eq(new URL('wss://a:443/').href, 'wss://a/');
eq(new URL('ftp://a:21/').href, 'ftp://a/');
eq(new URL('http://a/').origin, 'http://a');
eq(new URL('file:///a').origin, 'null');

// file URLs
eq(new URL('file:///C:/a/../b').href, 'file:///C:/b');
eq(new URL('file:///C|/x').href, 'file:///C:/x', 'a Windows drive letter is normalized');
eq(new URL('file://localhost/etc/passwd').href, 'file:///etc/passwd');
eq(new URL('file:///a/b/../..').href, 'file:///');
eq(new URL('file:c:/x').href, 'file:///c:/x');
eq(href('../x', 'file:///a/b/c'), 'file:///a/x');
eq(href('/x', 'file:///C:/a'), 'file:///C:/x', 'the drive letter of the base stays');
eq(href('d:/x', 'file:///C:/a'), 'd:/x', 'a drive letter is a scheme here');
eq(href('x', 'file:///C:/a'), 'file:///C:/x');
eq(new URL('file://host/p').host, 'host');

// errors
let invalid = throws(function () { new URL('not a url'); }, 'ERR_INVALID_URL') as any;
eq(invalid instanceof TypeError, true);
eq(invalid.input, 'not a url');
eq(invalid.message, 'Invalid URL');
throws(function () { (URL as any)(); });
throws(function () { new (URL as any)(); });
eq(URL.canParse('/x'), false);
eq(URL.canParse('/x', 'http://a'), true);
eq(URL.canParse('http://a'), true);
eq(URL.parse('x'), null);
eq(URL.parse('x', 'http://a/y/z')!.href, 'http://a/y/x');
eq(new URL(new URL('http://a/b')).href, 'http://a/b', 'a URL object is converted with toString');
eq(new URL('/b', new URL('http://a/c')).href, 'http://a/b');

// ── setters ──
url = new URL('http://a/b?x=1#h');
url.pathname = '/c d/../e';
eq(url.pathname, '/e');
url.pathname = '/c d';
eq(url.pathname, '/c%20d');
url.pathname = '';
eq(url.pathname, '/', 'the path of a special URL is never empty');
url.search = 'y=2';
eq(url.search, '?y=2');
eq(url.searchParams.get('y'), '2', 'searchParams follows search');
eq(url.searchParams.get('x'), null);
url.search = '';
eq(url.href, 'http://a/#h', 'an empty search removes the ?');
url.hash = 'z';
eq(url.hash, '#z');
url.hash = '#a b';
eq(url.hash, '#a%20b');
url.hash = '';
eq(url.href, 'http://a/');
url.port = '8080';
eq(url.host, 'a:8080');
url.port = '80';
eq(url.port, '', 'the default port is dropped');
url.port = '8080abc';
eq(url.port, '8080', 'digits up to the first other character');
url.port = 'abc';
eq(url.port, '8080', 'no digits: unchanged');
url.port = '99999';
eq(url.port, '8080', 'out of range: unchanged');
url.port = '';
eq(url.port, '');
url.protocol = 'https';
eq(url.protocol, 'https:');
url.protocol = 'foo:';
eq(url.protocol, 'https:', 'special <-> non-special is refused');
url.protocol = 'http:';
url.host = 'b.com:81';
eq(url.host, 'b.com:81');
url.hostname = 'c.org';
eq(url.href, 'http://c.org:81/');
url.hostname = 'bad host';
eq(url.hostname, 'c.org', 'an invalid host is ignored');
url.host = '';
eq(url.hostname, 'c.org', 'a special URL cannot lose its host');
url.username = 'u@x';
url.password = 'p:w';
eq(url.href, 'http://u%40x:p%3Aw@c.org:81/');
url.username = '';
url.password = '';
eq(url.href, 'http://c.org:81/');
url.href = 'ftp://z/q?r#s';
eq(url.href, 'ftp://z/q?r#s');
eq(url.searchParams.get('r'), '', 'href resets searchParams too');
throws(function () { url.href = 'nope'; }, 'ERR_INVALID_URL');
let opaque = new URL('mailto:a@b');
opaque.pathname = 'x';
opaque.host = 'h';
opaque.username = 'u';
eq(opaque.href, 'mailto:a@b', 'opaque paths cannot be changed, nor given a host');
let fileUrl = new URL('file:///a');
fileUrl.username = 'u';
fileUrl.port = '81';
eq(fileUrl.href, 'file:///a', 'file URLs have no credentials or port');

// ── searchParams is live ──
url = new URL('http://a/?x=1');
let params = url.searchParams;
eq(url.searchParams, params, 'always the same object');
params.append('a', 'b c');
eq(url.search, '?x=1&a=b+c');
params.set('x', '2&3');
eq(url.href, 'http://a/?x=2%263&a=b+c');
params.delete('x');
params.delete('a');
eq(url.href, 'http://a/', 'no pairs: no ?');
url.search = '?q=%E2%82%AC';
eq(params.get('q'), '€');
params.sort();
eq(url.search, '?q=%E2%82%AC');

// ── URLSearchParams ──
let sp = new URLSearchParams('?a=1&b=2&a=3&c');
eq(sp.size, 4);
eq(sp.get('a'), '1');
eq(sp.getAll('a').join(), '1,3');
eq(sp.get('c'), '');
eq(sp.get('zz'), null);
eq(sp.has('b'), true);
eq(sp.has('a', '3'), true);
eq(sp.has('a', '4'), false);
eq(sp.toString(), 'a=1&b=2&a=3&c=');
sp.delete('a', '3');
eq(sp.toString(), 'a=1&b=2&c=');
sp.delete('a');
sp.append('z', 'last');
sp.set('b', 'two');
sp.set('new', 'v');
eq(sp.toString(), 'b=two&c=&z=last&new=v');
sp.set('c', 'x');
sp.append('c', 'y');
sp.set('c', 'only');
eq(sp.toString(), 'b=two&c=only&z=last&new=v', 'set replaces the first and drops the others');

eq(new URLSearchParams('q=%E2%82%AC+x&r=%zz&s=%').toString(), 'q=%E2%82%AC+x&r=%25zz&s=%25', 'decoding then encoding');
eq(new URLSearchParams('q=%E2%82%AC+x').get('q'), '€ x');
eq(new URLSearchParams('a=b=c&=d&e=').toString(), 'a=b%3Dc&=d&e=');
eq(new URLSearchParams('&&a=1&&').size, 1);
eq(new URLSearchParams({ 'a b': 'c&d', 'é': '~*' }).toString(), 'a+b=c%26d&%C3%A9=%7E*');
eq(new URLSearchParams([['x', '1'], ['y', '2']]).toString(), 'x=1&y=2');
eq(new URLSearchParams(new Map([['m', 'n']]) as any).toString(), 'm=n', 'any iterable of pairs');
eq(new URLSearchParams(new URLSearchParams('p=q')).toString(), 'p=q');
eq(new URLSearchParams().toString(), '');
eq(new URLSearchParams(undefined).size, 0);
eq(new URLSearchParams('\ud800').toString(), '%EF%BF%BD=', 'lone surrogates become U+FFFD');
throws(function () { new URLSearchParams([['x']] as any); }, undefined, 'pairs need two items');
throws(function () { new URLSearchParams([1] as any); });
throws(function () { (sp as any).append('only name'); }, 'ERR_MISSING_ARGS');

// sort is stable and by code units
sp = new URLSearchParams('z=1&b=2&a=3&b=1&é=0&B=9');
sp.sort();
eq(sp.toString(), 'B=9&a=3&b=2&b=1&z=1&%C3%A9=0');

// iteration, also over a changing list
let seen: string[] = [];
sp = new URLSearchParams('a=1&b=2');
for (let [name, value] of sp) {
    seen.push(name + value);
    if (name === 'a') sp.append('c', '3');
}
eq(seen.join(), 'a1,b2,c3', 'the iterator is live');
eq(Array.from(sp.keys()).join(), 'a,b,c');
eq(Array.from(sp.values()).join(), '1,2,3');
eq(Array.from(sp.entries()).join('|'), 'a,1|b,2|c,3');
let each: string[] = [];
sp.forEach(function (value, name, parent) { each.push(name + value + (parent === sp)); });
eq(each.join(), 'a1true,b2true,c3true');
eq(Object.prototype.toString.call(sp), '[object URLSearchParams]');
eq(Object.prototype.toString.call(sp.keys()), '[object URLSearchParams Iterator]');
