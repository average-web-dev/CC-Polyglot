---
module: globals
class: URL
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# URL

A URL as the URL Standard parses it, with its parts readable and changeable. Host names are made ASCII with Unicode
normalisation (NFKC), lower case and Punycode, without the full tables of UTS #46.

## URL {#URL}

Parses a URL, optionally relative to a base URL. Fails with a `TypeError` for text that is no URL.

## href {#URL.href}

The whole URL; setting it parses a new one.

## origin {#URL.origin}

The scheme, host and port (`https://example.com`).

## protocol {#URL.protocol}

The scheme with its colon (`https:`).

## username {#URL.username}

The user name before the host.

## password {#URL.password}

The password before the host.

## host {#URL.host}

The host name and port (`example.com:8080`).

## hostname {#URL.hostname}

The host name without the port.

## port {#URL.port}

The port as text; empty for the scheme's default port.

## pathname {#URL.pathname}

The path (`/a/b`).

## search {#URL.search}

The query with its question mark (`?q=1`), or empty.

## searchParams {#URL.searchParams}

The query as [URL parameters](./URLSearchParams.md); changing them changes the URL.

## hash {#URL.hash}

The fragment with its hash sign (`#top`), or empty.

## toString {#URL.toString}

The whole URL.

## toJSON {#URL.toJSON}

The whole URL, for JSON.
