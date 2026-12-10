// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import com.mojang.serialization.Dynamic;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Turtle upgrades of older versions that are now {@code cc_polyglot:equipment}: the shulker boxes
 * ({@code cc_polyglot:red_shulker_box}, …) and the tank ({@code cc_polyglot:tank}). They saved the item's components
 * as the upgrade's components; now the item itself is saved with the equipment upgrade.
 */
final class LegacyTurtleUpgrades implements UpgradeManager.LegacyData {
    private static final String EQUIPMENT = CCPolyglotAPI.MOD_ID + ":equipment";

    /** The old upgrade ids and the item each stood for. */
    private static final Map<String, String> ITEMS;

    static {
        var colours = new String[]{
            "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan",
            "purple", "blue", "brown", "green", "red", "black",
        };
        var items = new HashMap<String, String>();
        items.put(CCPolyglotAPI.MOD_ID + ":shulker_box", "minecraft:shulker_box");
        for (var colour : colours) items.put(CCPolyglotAPI.MOD_ID + ":" + colour + "_shulker_box", "minecraft:" + colour + "_shulker_box");
        items.put(CCPolyglotAPI.MOD_ID + ":tank", CCPolyglotAPI.MOD_ID + ":tank");
        ITEMS = Map.copyOf(items);
    }

    @Override
    public <D> Dynamic<D> fix(Dynamic<D> data) {
        Optional<String> bareId = data.asString().result();
        var id = bareId.isPresent() ? bareId : data.get("id").asString().result();
        if (id.isEmpty()) return data;

        var item = ITEMS.get(id.get());
        if (item == null) return data;

        var stack = data.emptyMap()
            .set("id", data.createString(item))
            .set("count", data.createInt(1));
        var components = bareId.isPresent() ? Optional.<Dynamic<D>>empty() : data.get("components").result();
        if (components.isPresent()) stack = stack.set("components", components.get());

        return data.emptyMap()
            .set("id", data.createString(EQUIPMENT))
            .set("item", stack);
    }
}
