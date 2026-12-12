// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.client.turtle.BasicUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.ItemUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.SelectUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolBuilder;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.GenericTurtleTool;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCompass;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCraftingTable;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleHand;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleSpeaker;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.worldgen.BootstrapContext;
<<<<<<< HEAD
import net.minecraft.network.chat.Component;
=======
import net.minecraft.resources.Identifier;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;

import java.util.function.BiConsumer;

import static dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolBuilder.tool;

class TurtleUpgradeProvider {
<<<<<<< HEAD
    public static void addUpgrades(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(id("speaker"), new TurtleSpeaker(new ItemStack(ModRegistry.Items.SPEAKER.get())));
        upgrades.register(vanilla("crafting_table"), new TurtleCraftingTable(new ItemStack(Items.CRAFTING_TABLE)));
        upgrades.register(id("wireless_modem_normal"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(id("wireless_modem_advanced"), new TurtleModem(new ItemStack(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get()), true));
        upgrades.register(id("compass"), new TurtleCompass(new ItemStack(Items.COMPASS)));
        upgrades.register(id("mechanical_hand"), new TurtleHand(new ItemStack(ModRegistry.Items.MECHANICAL_HAND.get())));
        // Any item with an item, fluid or energy capability; the ingredient is what recipe viewers show.
        var equipment = new ArrayList<ItemLike>();
        equipment.add(ModRegistry.Items.TANK.get());
        equipment.add(ModRegistry.Items.MULTI_TANK.get());
        equipment.addAll(TurtleEquipment.SHULKER_BOXES);
        upgrades.register(id("equipment"), new TurtleEquipment(Ingredient.of(equipment.toArray(ItemLike[]::new))));
        // Any other tool (with the minecraft:tool component or in c:tools); the ingredient is what recipe viewers show.
        upgrades.register(id("tool"), new GenericTurtleTool(Ingredient.of(Items.MACE)));

        for (var tier : TIERS) {
            tieredTool(tier, "axe").damageMultiplier(6.0f).register(upgrades);
            tieredTool(tier, "pickaxe").register(upgrades);
            tieredTool(tier, "hoe").breakable(CCPolyglotTags.Blocks.TURTLE_HOE_BREAKABLE).register(upgrades);
            tieredTool(tier, "shovel").breakable(CCPolyglotTags.Blocks.TURTLE_SHOVEL_BREAKABLE).register(upgrades);
            tieredTool(tier, "sword").breakable(CCPolyglotTags.Blocks.TURTLE_SWORD_BREAKABLE).damageMultiplier(9.0f).register(upgrades);
        }
        tool(id("shears"), Items.SHEARS).adjective(adjective("shears")).allowEnchantments()
            .breakable(CCPolyglotTags.Blocks.TURTLE_SHEARS_BREAKABLE).register(upgrades);
    }

    private static final List<String> TIERS = List.of("wooden", "stone", "iron", "golden", "diamond", "netherite");

    /**
     * A tool of every tier. The diamond tools keep their {@code minecraft:} ids, and every tool of a kind shares the
     * diamond tool's adjective ("Mining").
     */
    private static TurtleToolBuilder tieredTool(String tier, String kind) {
        var name = tier + "_" + kind;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(name));
        return tool(tier.equals("diamond") ? vanilla(name) : id(name), item)
            .adjective(adjective("diamond_" + kind))
            .allowEnchantments();
    }
=======
    private static final ResourceKey<ITurtleUpgrade> SPEAKER = id("speaker");
    private static final ResourceKey<ITurtleUpgrade> CRAFTING_TABLE = vanilla("crafting_table");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_NORMAL = id("wireless_modem_normal");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_ADVANCED = id("wireless_modem_advanced");

    private static final ResourceKey<ITurtleUpgrade> DIAMOND_AXE = vanilla("diamond_axe");
    private static final ResourceKey<ITurtleUpgrade> DIAMOND_PICKAXE = vanilla("diamond_pickaxe");
    private static final ResourceKey<ITurtleUpgrade> DIAMOND_HOE = vanilla("diamond_hoe");
    private static final ResourceKey<ITurtleUpgrade> DIAMOND_SHOVEL = vanilla("diamond_shovel");
    private static final ResourceKey<ITurtleUpgrade> DIAMOND_SWORD = vanilla("diamond_sword");
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

    private static ResourceKey<ITurtleUpgrade> id(String id) {
        return ITurtleUpgrade.createKey(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id));
    }

    // The default adjective of a "minecraft:" upgrade would be CC: Tweaked's translation key too.
    private static Component adjective(String upgrade) {
        return Component.translatable("upgrade." + CCPolyglotAPI.MOD_ID + "." + upgrade + ".adjective");
    }

    private static ResourceKey<ITurtleUpgrade> vanilla(String id) {
        // Naughty, please don't do this. Mostly here for some semblance of backwards compatibility.
        return ITurtleUpgrade.createKey(Identifier.fromNamespaceAndPath("minecraft", id));
    }

    public static void register(BootstrapContext<ITurtleUpgrade> upgrades) {
        upgrades.register(SPEAKER, new TurtleSpeaker(new ItemStackTemplate(ModRegistry.Items.SPEAKER.get())));
        upgrades.register(CRAFTING_TABLE, new TurtleCraftingTable(new ItemStackTemplate(Items.CRAFTING_TABLE)));
        upgrades.register(WIRELESS_MODEM_NORMAL, new TurtleModem(new ItemStackTemplate(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(WIRELESS_MODEM_ADVANCED, new TurtleModem(new ItemStackTemplate(ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get()), true));

        tool(DIAMOND_AXE, Items.DIAMOND_AXE).damageMultiplier(6.0f).register(upgrades);
        tool(DIAMOND_PICKAXE, Items.DIAMOND_PICKAXE).register(upgrades);
        tool(DIAMOND_HOE, Items.DIAMOND_HOE).breakable(CCPolyglotTags.Blocks.TURTLE_HOE_BREAKABLE).register(upgrades);
        tool(DIAMOND_SHOVEL, Items.DIAMOND_SHOVEL).breakable(CCPolyglotTags.Blocks.TURTLE_SHOVEL_BREAKABLE).register(upgrades);
        tool(DIAMOND_SWORD, Items.DIAMOND_SWORD).breakable(CCPolyglotTags.Blocks.TURTLE_SWORD_BREAKABLE).damageMultiplier(9.0f).register(upgrades);
    }

    public static void addModels(BiConsumer<Identifier, TurtleUpgradeModel.Unbaked> out) {
        out.accept(SPEAKER.identifier(), BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_speaker_left"),
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_speaker_right")
        ));
        out.accept(CRAFTING_TABLE.identifier(), BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_crafting_table_left"),
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_crafting_table_right")
        ));

        out.accept(WIRELESS_MODEM_NORMAL.identifier(), createModemModel("normal"));
        out.accept(WIRELESS_MODEM_ADVANCED.identifier(), createModemModel("advanced"));

        out.accept(DIAMOND_AXE.identifier(), ItemUpgradeModel.unbaked());
        out.accept(DIAMOND_PICKAXE.identifier(), ItemUpgradeModel.unbaked());
        out.accept(DIAMOND_HOE.identifier(), ItemUpgradeModel.unbaked());
        out.accept(DIAMOND_SHOVEL.identifier(), ItemUpgradeModel.unbaked());
        out.accept(DIAMOND_SWORD.identifier(), ItemUpgradeModel.unbaked());
    }

    private static TurtleUpgradeModel.Unbaked createModemModel(String type) {
        return SelectUpgradeModel.onComponent(ModRegistry.DataComponents.ON.get())
            .when(false, createBaseModemModel(type, "off"))
            .when(true, createBaseModemModel(type, "on"))
            .fallback(createBaseModemModel(type, "off"))
            .create();
    }

    private static TurtleUpgradeModel.Unbaked createBaseModemModel(String type, String state) {
        return BasicUpgradeModel.unbaked(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_" + state + "_left"),
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_" + state + "_right")
        );
    }
}
