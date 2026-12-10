// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The neutral type model of the script API, built from the {@code @ScriptFunction} declarations and their Javadoc
 * ({@link ModelBuilder}). Language backends render it as type stubs and docs.
 *
 * @param modules The entry points ({@code @cc.module} types with script functions), in source order.
 * @param records Every record the API uses or the sources declare, by qualified name.
 * @param enums   Every enum the API uses or the sources declare, by qualified name.
 */
public record ApiModel(List<ModuleDef> modules, Map<String, RecordDef> records, Map<String, EnumDef> enums) {
    /** The records that describe an event ({@code @Event}), by event name. */
    public List<RecordDef> events() {
        return records.values().stream().filter(r -> r.event() != null)
            .sorted(Comparator.comparing(RecordDef::event)).toList();
    }
}
