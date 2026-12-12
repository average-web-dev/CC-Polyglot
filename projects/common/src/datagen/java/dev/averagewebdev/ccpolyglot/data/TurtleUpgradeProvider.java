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
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleEquipmentModel;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
    private static final ResourceKey<ITurtleUpgrade> SPEAKER = id("speaker");
    private static final ResourceKey<ITurtleUpgrade> CRAFTING_TABLE = vanilla("crafting_table");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_NORMAL = id("wireless_modem_normal");
    private static final ResourceKey<ITurtleUpgrade> WIRELESS_MODEM_ADVANCED = id("wireless_modem_advanced");
    private static final ResourceKey<ITurtleUpgrade> COMPASS = id("compass");
    private static final ResourceKey<ITurtleUpgrade> MECHANICAL_HAND = id("mechanical_hand");
    private static final ResourceKey<ITurtleUpgrade> EQUIPMENT = id("equipment");
    private static final ResourceKey<ITurtleUpgrade> TOOL = id("tool");
    private static final ResourceKey<ITurtleUpgrade> SHEARS = id("shears");

    private static final List<String> TIERS = List.of("wooden", "stone", "iron", "golden", "diamond", "netherite");
    private static final List<String> TOOL_KINDS = List.of("axe", "pickaxe", "hoe", "shovel", "sword");

    /**
     * A tool of every tier. The diamond tools keep their {@code minecraft:} ids, and every tool of a kind shares the
     * diamond tool's adjective ("Mining").
     */
    private static TurtleToolBuilder tieredTool(String tier, String kind) {
        var name = tier + "_" + kind;
        var item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name));
        return tool(tieredToolId(tier, kind), item)
            .adjective(adjective("diamond_" + kind))
            .allowEnchantments();
    }

    private static ResourceKey<ITurtleUpgrade> tieredToolId(String tier, String kind) {
        var name = tier + "_" + kind;
        return tier.equals("diamond") ? vanilla(name) : id(name);
    }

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
        upgrades.register(COMPASS, new TurtleCompass(new ItemStackTemplate(Items.COMPASS)));
        upgrades.register(MECHANICAL_HAND, new TurtleHand(new ItemStackTemplate(ModRegistry.Items.MECHANICAL_HAND.get())));
        // Any item with an item, fluid or energy capability; the ingredient is what recipe viewers show.
        var equipment = new ArrayList<ItemLike>();
        equipment.add(ModRegistry.Items.TANK.get());
        equipment.add(ModRegistry.Items.MULTI_TANK.get());
        equipment.addAll(TurtleEquipment.SHULKER_BOXES);
        upgrades.register(EQUIPMENT, new TurtleEquipment(Ingredient.of(equipment.toArray(ItemLike[]::new))));
        // Any other tool (with the minecraft:tool component or in c:tools); the ingredient is what recipe viewers show.
        upgrades.register(TOOL, new GenericTurtleTool(Ingredient.of(Items.MACE)));

        for (var tier : TIERS) {
            tieredTool(tier, "axe").damageMultiplier(6.0f).register(upgrades);
            tieredTool(tier, "pickaxe").register(upgrades);
            tieredTool(tier, "hoe").breakable(CCPolyglotTags.Blocks.TURTLE_HOE_BREAKABLE).register(upgrades);
            tieredTool(tier, "shovel").breakable(CCPolyglotTags.Blocks.TURTLE_SHOVEL_BREAKABLE).register(upgrades);
            tieredTool(tier, "sword").breakable(CCPolyglotTags.Blocks.TURTLE_SWORD_BREAKABLE).damageMultiplier(9.0f).register(upgrades);
        }
        tool(SHEARS, Items.SHEARS).adjective(adjective("shears")).allowEnchantments()
            .breakable(CCPolyglotTags.Blocks.TURTLE_SHEARS_BREAKABLE).register(upgrades);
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

        for (var tier : TIERS) {
            for (var kind : TOOL_KINDS) out.accept(tieredToolId(tier, kind).identifier(), ItemUpgradeModel.unbaked());
        }
        out.accept(SHEARS.identifier(), ItemUpgradeModel.unbaked());
        out.accept(TOOL.identifier(), ItemUpgradeModel.unbaked());
        out.accept(COMPASS.identifier(), ItemUpgradeModel.unbaked());
        out.accept(MECHANICAL_HAND.identifier(), ItemUpgradeModel.unbaked());
        out.accept(EQUIPMENT.identifier(), TurtleEquipmentModel.unbaked());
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
