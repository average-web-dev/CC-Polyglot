// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import com.google.gson.JsonParser;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyTurtleUpgradesTest {
    private static String fix(String json) {
        var data = new Dynamic<>(JsonOps.INSTANCE, JsonParser.parseString(json));
        return new LegacyTurtleUpgrades().fix(data).getValue().toString();
    }

    @Test
    void bareShulkerBox() {
        assertEquals(
            "{\"id\":\"cc_polyglot:equipment\",\"item\":{\"id\":\"minecraft:red_shulker_box\",\"count\":1}}",
            fix("\"cc_polyglot:red_shulker_box\"")
        );
    }

    @Test
    void tankKeepsItsComponents() {
        assertEquals(
            "{\"id\":\"cc_polyglot:equipment\",\"item\":{\"id\":\"cc_polyglot:tank\",\"count\":1,"
                + "\"components\":{\"cc_polyglot:tank_contents\":{\"fluid\":\"minecraft:water\",\"amount\":1000}}}}",
            fix("{\"id\":\"cc_polyglot:tank\",\"components\":{\"cc_polyglot:tank_contents\":{\"fluid\":\"minecraft:water\",\"amount\":1000}}}")
        );
    }

    @Test
    void otherUpgradesAreLeftAlone() {
        assertEquals("\"cc_polyglot:compass\"", fix("\"cc_polyglot:compass\""));
        assertEquals("{\"id\":\"cc_polyglot:speaker\"}", fix("{\"id\":\"cc_polyglot:speaker\"}"));
    }
}
