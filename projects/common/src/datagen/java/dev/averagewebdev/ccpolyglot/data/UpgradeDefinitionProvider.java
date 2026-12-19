// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

/**
 * The upgrades built into the mod (#97), as {@link UpgradeDefinition}s.
 */
final class UpgradeDefinitionProvider {
    private UpgradeDefinitionProvider() {
    }

    public static void register(BootstrapContext<UpgradeDefinition> context) {
        var items = context.lookup(Registries.ITEM);
        var hooks = context.lookup(UpgradeHook.REGISTRY);

        // The mechanical hand brings the turtle's hands.
        context.register(id("mechanical_hand"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(item(ModRegistry.Items.MECHANICAL_HAND.get()))),
            List.of(CarrierKind.TURTLE), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.HANDS.id())))
        ));

        // The crafting upgrade brings a crafting grid. TODO(#97): own crafting upgrade item.
        context.register(id("crafting_table"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(item(Items.CRAFTING_TABLE))), List.of(CarrierKind.TURTLE, CarrierKind.POCKET), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.CRAFTING.id())))
        ));

        // The player upgrade lets a pocket computer act on its player. TODO(#97): own player upgrade item.
        context.register(id("player"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(item(Items.ARMOR_STAND))), List.of(CarrierKind.POCKET), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.PLAYER.id())))
        ));
        context.register(id("charger"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(item(ModRegistry.Items.POCKET_CHARGER.get()))), List.of(CarrierKind.POCKET), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.CHARGER.id())))
        ));
    }

    private static ResourceKey<Item> item(Item item) {
        return ResourceKey.create(Registries.ITEM, BuiltInRegistries.ITEM.getKey(item));
    }

    private static ResourceKey<UpgradeDefinition> id(String name) {
        return ResourceKey.create(UpgradeDefinition.REGISTRY, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name));
    }
}
