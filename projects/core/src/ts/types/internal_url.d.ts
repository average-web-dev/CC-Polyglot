// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/url` — the WHATWG URL parser behind `URL` / `URLSearchParams` (and Lua's `url`) and the MIME type parser
// behind `util.MIMEType` (and Lua's `http.parseContentType`), Java's `UrlAPI`.
// Engine-internal and hand-written (the class carries no `@cc.module` tag); every function is plain computation.

/** A parsed URL: what `URL`'s getters give, and the raw query and fragment. */
interface UrlNativeParts {
    readonly href: string;
    readonly origin: string;
    readonly protocol: string;
    readonly username: string;
    readonly password: string;
    readonly host: string;
    readonly hostname: string;
    readonly port: string;
    readonly pathname: string;
    readonly search: string;
    readonly hash: string;
    /** The query without `?`; absent if there is none. */
    readonly query?: string;
    /** The fragment without `#`; absent if there is none. */
    readonly fragment?: string;
}

interface UrlNativePair {
    readonly name: string;
    readonly value: string;
}

interface UrlNativeMimeType {
    readonly type: string;
    readonly subtype: string;
    readonly params: UrlNativePair[];
}

type UrlNativeComponent =
    | 'protocol' | 'username' | 'password' | 'host' | 'hostname' | 'port' | 'pathname' | 'search' | 'hash' | 'query';

interface UrlNativeAPI {
    /** Parse a URL against an optional base; undefined if either does not parse. */
    parse(input: string, base?: string): UrlNativeParts | undefined;
    /** One of `URL`'s setters applied to `href` (`query`: the query as it is, empty for none). */
    set(href: string, component: UrlNativeComponent, value: string): UrlNativeParts;
    /** `application/x-www-form-urlencoded` text into its pairs, in order. */
    parseForm(text: string): UrlNativePair[];
    /** One name or value as `application/x-www-form-urlencoded` writes it. */
    formEncode(text: string): string;
    /** A MIME type as the MIME Sniffing Standard parses it; throws `ERR_INVALID_MIME_SYNTAX`. */
    parseMimeType(text: string): UrlNativeMimeType;
}

declare module "internal/url" { const url: UrlNativeAPI; export = url; }
