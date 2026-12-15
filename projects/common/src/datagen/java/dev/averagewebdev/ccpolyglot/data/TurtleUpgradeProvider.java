// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCompass;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCraftingTable;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleSpeaker;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;

class TurtleUpgradeProvider {
    public static void addUpgrades(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(id("speaker"), new TurtleSpeaker(new ItemStack(ModRegistry.Items.SPEAKER.get())));
        upgrades.register(vanilla("crafting_table"), new TurtleCraftingTable(new ItemStack(Items.CRAFTING_TABLE)));
        upgrades.register(id("wireless_modem_normal"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(id("wireless_modem_advanced"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get()), true));
        upgrades.register(id("compass"), new TurtleCompass(new ItemStack(Items.COMPASS)));
        // Any item with an item, fluid or energy capability; the ingredient is what recipe viewers show.
        var equipment = new ArrayList<ItemLike>();
        equipment.add(ModRegistry.Items.TANK.get());
        equipment.add(ModRegistry.Items.MULTI_TANK.get());
        equipment.addAll(TurtleEquipment.SHULKER_BOXES);
        upgrades.register(id("equipment"), new TurtleEquipment(Ingredient.of(equipment.toArray(ItemLike[]::new))));
    }

    private static ResourceKey<ITurtleUpgrade> id(String id) {
        return ITurtleUpgrade.createKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id));
    }

    // The default adjective of a "minecraft:" upgrade would be CC: Tweaked's translation key too.
    private static Component adjective(String upgrade) {
        return Component.translatable("upgrade." + CCPolyglotAPI.MOD_ID + "." + upgrade + ".adjective");
    }

    private static ResourceKey<ITurtleUpgrade> vanilla(String id) {
        // Naughty, please don't do this. Mostly here for some semblance of backwards compatibility.
        return ITurtleUpgrade.createKey(ResourceLocation.fromNamespaceAndPath("minecraft", id));
    }
}
