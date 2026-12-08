// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.ObjectTable;

import java.util.Map;

class ObjectTableTest implements TableContract<ObjectTable> {
    @Override
    public ObjectTable create(Map<?, ?> map) {
        return new ObjectTable(map);
    }
}
