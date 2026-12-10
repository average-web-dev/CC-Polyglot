// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import java.util.LinkedHashMap;

/**
 * The Java representation of a JS object converted for a native method (or, as {@link ArrayTable}, of a JS array), by
 * either engine: string keys, the values converted in turn.
 */
@SuppressWarnings("serial")
public class JSTable extends LinkedHashMap<Object, Object> {
}
