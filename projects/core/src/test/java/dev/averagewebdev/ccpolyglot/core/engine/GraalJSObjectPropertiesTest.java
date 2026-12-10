// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Script objects with data properties ({@link ObjectProperties}), like the {@code id} of an HTTP request handle. */
class GraalJSObjectPropertiesTest {
    public static final class Handle implements ObjectProperties {
        @Override
        public Map<String, Object> getScriptProperties() {
            return Map.of("id", 42);
        }

        @ScriptFunction
        public boolean abort() {
            return true;
        }
    }

    @Test
    void properties_sit_next_to_the_methods_and_are_read_only() throws Exception {
        var rec = new GraalJSMachineBuilder.Recorder();
        var machine = new GraalJSMachineBuilder()
            .api(rec, rec.methods())
            .api("make", Map.of("make", (target, context, args) -> MethodResult.of(new Handle())))
            .bios("""
                var probe = require('probe'); var h = require('make').make();
                probe.record(h.id);
                probe.record(typeof h.id);
                probe.record(h.abort());
                h.id = 7;
                probe.record(h.id);
                """)
            .build();
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "bios should succeed: " + result.getMessage());
            assertEquals(List.of(42L, "number", true, 42L), List.copyOf(rec.values));
        } finally {
            machine.close();
        }
    }
}
