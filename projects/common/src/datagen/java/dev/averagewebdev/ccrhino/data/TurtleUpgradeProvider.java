// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.data;

import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.CCRhinoTags;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccrhino.shared.ModRegistry;
import dev.averagewebdev.ccrhino.shared.turtle.upgrades.TurtleCompass;
import dev.averagewebdev.ccrhino.shared.turtle.upgrades.TurtleCraftingTable;
import dev.averagewebdev.ccrhino.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccrhino.shared.turtle.upgrades.TurtleSpeaker;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.averagewebdev.ccrhino.api.turtle.TurtleToolBuilder.tool;

class TurtleUpgradeProvider {
    public static void addUpgrades(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(id("speaker"), new TurtleSpeaker(new ItemStack(ModRegistry.Items.SPEAKER.get())));
        upgrades.register(vanilla("crafting_table"), new TurtleCraftingTable(new ItemStack(Items.CRAFTING_TABLE)));
        upgrades.register(id("wireless_modem_normal"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(id("wireless_modem_advanced"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get()), true));
        upgrades.register(id("compass"), new TurtleCompass(new ItemStack(Items.COMPASS)));

        tool(vanilla("diamond_axe").location(), Items.DIAMOND_AXE).adjective(adjective("diamond_axe")).damageMultiplier(6.0f).register(upgrades);
        tool(vanilla("diamond_pickaxe"), Items.DIAMOND_PICKAXE).adjective(adjective("diamond_pickaxe")).register(upgrades);
        tool(vanilla("diamond_hoe"), Items.DIAMOND_HOE).adjective(adjective("diamond_hoe")).breakable(CCRhinoTags.Blocks.TURTLE_HOE_BREAKABLE).register(upgrades);
        tool(vanilla("diamond_shovel"), Items.DIAMOND_SHOVEL).adjective(adjective("diamond_shovel")).breakable(CCRhinoTags.Blocks.TURTLE_SHOVEL_BREAKABLE).register(upgrades);
        tool(vanilla("diamond_sword"), Items.DIAMOND_SWORD).adjective(adjective("diamond_sword")).breakable(CCRhinoTags.Blocks.TURTLE_SWORD_BREAKABLE).damageMultiplier(9.0f).register(upgrades);
    }

    private static ResourceKey<ITurtleUpgrade> id(String id) {
        return ITurtleUpgrade.createKey(ResourceLocation.fromNamespaceAndPath(CCRhinoAPI.MOD_ID, id));
    }

    // The default adjective of a "minecraft:" upgrade would be CC: Tweaked's translation key too.
    private static Component adjective(String upgrade) {
        return Component.translatable("upgrade." + CCRhinoAPI.MOD_ID + "." + upgrade + ".adjective");
    }

    private static ResourceKey<ITurtleUpgrade> vanilla(String id) {
        // Naughty, please don't do this. Mostly here for some semblance of backwards compatibility.
        return ITurtleUpgrade.createKey(ResourceLocation.fromNamespaceAndPath("minecraft", id));
    }
}
