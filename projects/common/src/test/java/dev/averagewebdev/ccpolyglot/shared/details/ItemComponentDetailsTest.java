// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@WithMinecraft
class ItemComponentDetailsTest {
    @AfterEach
    public void restore() {
        Config.itemComponents = true;
    }

    private static Map<String, Object> details(ItemStack stack) {
        var data = new HashMap<String, Object>();
        var read = ItemComponentDetails.read(VanillaRegistries.createLookup(), stack);
        if (read.components() != null) data.put("components", read.components());
        if (read.omitted() != null) data.put("componentsOmitted", read.omitted());
        if (read.removed() != null) data.put("componentsRemoved", read.removed());
        return data;
    }

    @Test
    public void showsThePatch() {
        var stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.DAMAGE, 5);
        stack.set(DataComponents.REPAIR_COST, 3);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Edge"));

        var components = details(stack).get("components");
        assertInstanceOf(Map.class, components);
        var map = (Map<?, ?>) components;
        assertEquals(5, map.get("minecraft:damage"));
        assertEquals(3, map.get("minecraft:repair_cost"));
        assertNotNull(map.get("minecraft:custom_name"));
        assertFalse(map.containsKey("minecraft:max_damage"), "Only the patch, not the item's own components");
    }

    @Test
    public void nothingForAPlainItem() {
        assertEquals(Map.of(), details(new ItemStack(Items.DIAMOND_SWORD)));
    }

    @Test
    public void removedComponentsAreNamed() {
        var stack = new ItemStack(Items.APPLE);
        stack.remove(DataComponents.FOOD);
        stack.remove(DataComponents.RARITY);
        stack.set(DataComponents.REPAIR_COST, 3);
        var data = details(stack);
        assertEquals(List.of("minecraft:food", "minecraft:rarity"), data.get("componentsRemoved"));
        assertEquals(Map.of("minecraft:repair_cost", 3), data.get("components"));
    }

    @Test
    public void removedComponentsAreOffWithTheOption() {
        Config.itemComponents = false;
        var stack = new ItemStack(Items.APPLE);
        stack.remove(DataComponents.FOOD);
        assertEquals(Map.of(), details(stack));
    }

    @Test
    public void offWithTheOption() {
        Config.itemComponents = false;
        var stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.DAMAGE, 5);
        assertEquals(Map.of(), details(stack));
    }

    @Test
    public void limits() {
        Object deep = 1;
        for (var i = 0; i < ItemComponentDetails.MAX_DEPTH; i++) deep = List.of(deep);
        assertNotNull(ItemComponentDetails.toScript(deep, new ItemComponentDetails.Budget(Integer.MAX_VALUE)), "At the depth limit");
        assertNull(ItemComponentDetails.toScript(List.of(deep), new ItemComponentDetails.Budget(Integer.MAX_VALUE)), "Too deep");

        var wide = new ArrayList<>(Collections.nCopies(ItemComponentDetails.MAX_VALUES_PER_COMPONENT - 1, 1));
        assertNotNull(ItemComponentDetails.toScript(wide, new ItemComponentDetails.Budget(ItemComponentDetails.MAX_VALUES_PER_COMPONENT)));
        wide.add(1);
        assertNull(ItemComponentDetails.toScript(wide, new ItemComponentDetails.Budget(ItemComponentDetails.MAX_VALUES_PER_COMPONENT)));

        assertNull(ItemComponentDetails.toScript(new Object(), new ItemComponentDetails.Budget(10)), "No plain value");
    }

    @Test
    public void plainValues() {
        var value = ItemComponentDetails.toScript(
            Map.of("b", (byte) 1, "f", 1.5f, "l", 7L, "flag", true, "ints", new int[]{ 1, 2 }),
            new ItemComponentDetails.Budget(100)
        );
        assertEquals(Map.of("b", 1, "f", 1.5, "l", 7L, "flag", true, "ints", List.of(1, 2)), value);
    }
}
