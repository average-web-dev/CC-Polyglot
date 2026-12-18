// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeBase;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Utilities for recipe mod plugins (such as JEI).
 */
public final class RecipeModHelpers {
    static final List<Supplier<TurtleItem>> TURTLES = List.of(ModRegistry.Items.TURTLE_NORMAL, ModRegistry.Items.TURTLE_ADVANCED, ModRegistry.Items.TURTLE_NETHERITE);
    static final List<Supplier<PocketComputerItem>> POCKET_COMPUTERS = List.of(ModRegistry.Items.POCKET_COMPUTER_NORMAL, ModRegistry.Items.POCKET_COMPUTER_ADVANCED, ModRegistry.Items.POCKET_COMPUTER_NETHERITE);

    private RecipeModHelpers() {
    }

    /**
     * Determine if a recipe should be hidden. This should be used in conjunction with {@link UpgradeRecipeGenerator}
     * to hide our upgrade crafting recipes.
     *
     * @param id The recipe ID.
     * @return Whether it should be removed.
     */
    public static boolean shouldRemoveRecipe(ResourceLocation id) {
        if (!id.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return false;

        var path = id.getPath();
        return isTurtleUpgradeRecipe(id) || path.startsWith("pocket_normal/") || path.startsWith("pocket_advanced/") || path.startsWith("pocket_netherite/");
    }

    /**
     * Determine if a recipe is one of the generated recipes which add an upgrade to a turtle.
     *
     * @param id The recipe ID.
     * @return Whether it is a turtle upgrade recipe.
     */
    public static boolean isTurtleUpgradeRecipe(ResourceLocation id) {
        if (!id.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return false;

        var path = id.getPath();
        return path.startsWith("turtle_normal/") || path.startsWith("turtle_advanced/") || path.startsWith("turtle_netherite/");
    }

    /**
     * Get additional CC: Polyglot-related items which are not in a creative tab: a turtle for each module. The creative
     * tab only has turtles without modules, but every pocket computer variant.
     *
     * @param registries The currently available registries.
     * @return The additional stacks to show.
     */
    public static List<ItemStack> getExtraStacks(HolderLookup.Provider registries) {
        var modules = turtleModules(registries);
        List<ItemStack> moduleItems = new ArrayList<>();
        for (var turtle : TURTLES) {
            for (var module : modules) moduleItems.add(turtle(turtle.get(), module));
        }
        return moduleItems;
    }

    /**
     * Every turtle module with its default item, sorted by id.
     *
     * @param registries The currently available registries.
     * @return The modules.
     */
    public static List<UpgradeData<ITurtleUpgrade>> turtleModules(HolderLookup.Provider registries) {
        return defaultUpgrades(registries, ITurtleUpgrade.REGISTRY).stream()
            .filter(x -> x.upgrade() instanceof TurtleModuleUpgrade)
            .toList();
    }

    /**
     * Every pocket upgrade with its default item, sorted by id.
     *
     * @param registries The currently available registries.
     * @return The upgrades.
     */
    public static List<UpgradeData<IPocketUpgrade>> pocketUpgrades(HolderLookup.Provider registries) {
        return defaultUpgrades(registries, IPocketUpgrade.REGISTRY);
    }

    private static <T extends UpgradeBase> List<UpgradeData<T>> defaultUpgrades(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry) {
        List<Holder.Reference<T>> holders = new ArrayList<>();
        forEachRegistry(registries, registry, holders::add);
        holders.sort(Comparator.comparing(x -> x.key().location()));
        return holders.stream().map(UpgradeData::ofDefault).toList();
    }

    /**
     * The upgrades an upgrade's crafting ingredient stands for, one for each of its items. Most upgrades have one item;
     * the equipment upgrade lists the tank and the shulker boxes.
     *
     * @param upgrade The upgrade.
     * @param <T>     The type of upgrade.
     * @return The upgrade with each item of its ingredient.
     */
    public static <T extends UpgradeBase> List<UpgradeData<T>> withEachItem(UpgradeData<T> upgrade) {
        var holder = upgrade.holder();
        var items = holder.value().getCraftingIngredient().getItems();
        if (items.length == 0) return List.of(upgrade);
        return Arrays.stream(items)
            .map(x -> x.copyWithCount(1))
            .map(x -> UpgradeData.of(holder, x, holder.value().getUpgradeData(x)))
            .toList();
    }

    /**
     * Create a turtle with a module in its first module slot, as crafting puts it there.
     *
     * @param turtle The turtle item.
     * @param module The module.
     * @return The turtle stack.
     */
    public static ItemStack turtle(TurtleItem turtle, UpgradeData<ITurtleUpgrade> module) {
        var stack = new ItemStack(turtle);
        stack.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), new TurtleModuleContents(List.of(new TurtleModuleContents.Entry(0, module))));
        return stack;
    }

    /**
     * What tells turtle items apart in recipe mods: their modules, by slot and upgrade (not the module's item).
     *
     * @param stack The turtle item.
     * @return A key, equal for turtles with the same modules.
     */
    public static String modulesKey(ItemStack stack) {
        var key = new StringBuilder();
        for (var entry : stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY).modules()) {
            if (!key.isEmpty()) key.append('|');
            key.append(entry.slot()).append('=').append(entry.module().holder().key().location());
        }
        return key.toString();
    }

    /**
     * What tells pocket computer items apart in recipe mods: their modules, by slot and upgrade (not the module's item),
     * and the items in their upgrade slots.
     *
     * @param stack The pocket computer.
     * @return A key, equal for pocket computers with the same modules and upgrades.
     */
    public static String pocketPartsKey(ItemStack stack) {
        var key = new StringBuilder();
        for (var entry : PocketModuleContents.of(stack).modules()) {
            if (!key.isEmpty()) key.append('|');
            key.append(entry.slot()).append('=').append(entry.module().holder().key().location());
        }
        var upgrades = stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY);
        var slot = 0;
        for (var upgrade : upgrades.stream().toList()) {
            if (!upgrade.isEmpty()) key.append("|u").append(slot).append('=').append(upgrade.getItemHolder().getRegisteredName());
            slot++;
        }
        return key.toString();
    }

    /**
     * An item for each upgrade a pocket computer takes in its upgrade slots, sorted by the definitions' ids. Items that
     * are also pocket modules are left out: crafting plugs those in as modules.
     *
     * @param registries The currently available registries.
     * @return The items.
     */
    public static List<ItemStack> pocketUpgradeItems(HolderLookup.Provider registries) {
        List<Holder.Reference<UpgradeDefinition>> definitions = new ArrayList<>();
        forEachRegistry(registries, UpgradeDefinition.REGISTRY, definitions::add);
        definitions.sort(Comparator.comparing(x -> x.key().location()));
        return definitions.stream()
            .filter(x -> x.value().fits(CarrierKind.POCKET))
            .flatMap(x -> x.value().item().stream())
            .map(ItemStack::new)
            .filter(x -> PocketUpgrades.instance().get(registries, x) == null && UpgradeDefinition.find(registries, x, CarrierKind.POCKET) != null)
            .distinct()
            .toList();
    }

    static <T> void forEachRegistry(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry, Consumer<Holder.Reference<T>> consumer) {
        registries.lookup(registry).map(HolderLookup::listElements).orElse(Stream.empty()).forEach(consumer);
    }
}
