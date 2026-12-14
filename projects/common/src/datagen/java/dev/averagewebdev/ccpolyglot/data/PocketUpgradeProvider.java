// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCharger;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PocketPlayerUpgrade;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketSpeaker;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;

import static dev.averagewebdev.ccpolyglot.shared.ModRegistry.Items;

class PocketUpgradeProvider {
    public static void addUpgrades(BootstrapContext<IPocketUpgrade> upgrades) {
        upgrades.register(id("speaker"), new PocketSpeaker(new ItemStack(Items.SPEAKER.get())));
        upgrades.register(id("wireless_modem_normal"), new PocketModem(new ItemStack(Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(id("wireless_modem_advanced"), new PocketModem(new ItemStack(Items.WIRELESS_MODEM_ADVANCED.get()), true));
        upgrades.register(id("compass"), new PocketCompass(new ItemStack(net.minecraft.world.item.Items.COMPASS)));
        upgrades.register(id("recovery_compass"), new PocketCompass(new ItemStack(net.minecraft.world.item.Items.RECOVERY_COMPASS)));
        // TODO(#97): own charger item.
        upgrades.register(id("charger"), new PocketCharger(new ItemStack(net.minecraft.world.item.Items.LIGHTNING_ROD)));
        // TODO(#97): own player upgrade item.
        upgrades.register(id("player"), new PocketPlayerUpgrade(new ItemStack(net.minecraft.world.item.Items.ARMOR_STAND)));

        var equipment = new ArrayList<ItemLike>();
        equipment.add(Items.TANK.get());
        equipment.add(Items.MULTI_TANK.get());
        equipment.addAll(TurtleEquipment.SHULKER_BOXES);
        upgrades.register(id("equipment"), new PocketEquipment(Ingredient.of(equipment.toArray(ItemLike[]::new))));
    }

    private static ResourceKey<IPocketUpgrade> id(String id) {
        return ResourceKey.create(IPocketUpgrade.REGISTRY, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id));
    }
}
