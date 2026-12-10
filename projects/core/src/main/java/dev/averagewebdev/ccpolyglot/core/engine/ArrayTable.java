// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

/**
 * The Java representation of a JS array: a {@link java.util.Map} with 1-based {@link Long} keys (holes and
 * unconvertible elements are absent), which also remembers the array's length so it turns back into a JS array of
 * that length. Both engines use it, so a value keeps its shape between computers on different engines (e.g. a modem
 * message).
 */
@SuppressWarnings("serial")
public final class ArrayTable extends JSTable {
    private final long length;

    public ArrayTable(long length) {
        this.length = length;
    }

    /** The length of the JS array. */
    public long length() {
        return length;
    }
}
