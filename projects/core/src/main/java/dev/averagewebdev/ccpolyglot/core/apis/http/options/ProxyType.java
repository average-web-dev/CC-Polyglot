// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.options;

/**
 * The type of proxy to use for HTTP requests.
 *
 * @see dev.averagewebdev.ccpolyglot.core.apis.http.NetworkUtils#getProxyHandler(Options, int)
 * @see dev.averagewebdev.ccpolyglot.core.CoreConfig#httpProxyType
 */
public enum ProxyType {
    HTTP,
    HTTPS,
    SOCKS4,
    SOCKS5
}
