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
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

/**
 * The upgrade definitions CC: Polyglot ships (#97).
 */
final class UpgradeDefinitions {
    private UpgradeDefinitions() {
    }

    public static void register(BootstrapContext<UpgradeDefinition> registry) {
        var items = registry.lookup(Registries.ITEM);
        var hooks = registry.lookup(UpgradeHook.REGISTRY);

        // TODO(#97): own player upgrade item.
        registry.register(id("player"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(key(Items.ARMOR_STAND))), List.of(CarrierKind.POCKET), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.PLAYER.id())))
        ));
        registry.register(id("charger"), new UpgradeDefinition(
            HolderSet.direct(items.getOrThrow(key(ModRegistry.Items.POCKET_CHARGER.get()))), List.of(CarrierKind.POCKET), List.of(),
            Optional.of(hooks.getOrThrow(ResourceKey.create(UpgradeHook.REGISTRY, ModRegistry.UpgradeHooks.CHARGER.id())))
        ));
    }

    private static ResourceKey<Item> key(Item item) {
        return item.builtInRegistryHolder().key();
    }

    private static ResourceKey<UpgradeDefinition> id(String id) {
        return ResourceKey.create(UpgradeDefinition.REGISTRY, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id));
    }
}
