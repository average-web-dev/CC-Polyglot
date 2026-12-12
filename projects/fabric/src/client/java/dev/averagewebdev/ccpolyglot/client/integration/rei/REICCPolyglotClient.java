// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.integration.rei;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers;
import dev.averagewebdev.ccpolyglot.shared.platform.RegistryEntry;
import dev.architectury.event.EventResult;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.entry.CollapsibleEntryRegistry;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.common.display.basic.BasicDisplay;
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes;
import me.shedaniel.rei.api.common.util.EntryStacks;
import me.shedaniel.rei.plugin.common.BuiltinPlugin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
<<<<<<< HEAD:projects/fabric/src/client/java/dev/averagewebdev/ccpolyglot/client/integration/rei/REICCPolyglot.java
 * REI integration for CC: Polyglot.
=======
 * Client-side REI integration for CCPolyglot.
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names):projects/fabric/src/client/java/dev/averagewebdev/ccpolyglot/client/integration/rei/REICCPolyglotClient.java
 * <p>
 * This is Fabric-only for now - getting the common jar working outside of architectury is awkward.
 */
public class REICCPolyglotClient implements REIClientPlugin {
    @Override
    public void registerEntries(EntryRegistry registry) {
        for (var stack : RecipeModHelpers.getExtraStacks(BasicDisplay.registryAccess())) {
            registry.addEntry(EntryStacks.of(stack));
        }
    }

    @Override
    public void registerCollapsibleEntries(CollapsibleEntryRegistry registry) {
        addCollapsableGroup(registry, ModRegistry.Items.TURTLE_NORMAL);
        addCollapsableGroup(registry, ModRegistry.Items.TURTLE_ADVANCED);
        addCollapsableGroup(registry, ModRegistry.Items.POCKET_COMPUTER_NORMAL);
        addCollapsableGroup(registry, ModRegistry.Items.POCKET_COMPUTER_ADVANCED);
    }

    private static void addCollapsableGroup(CollapsibleEntryRegistry registry, RegistryEntry<? extends Item> holder) {
        var item = holder.get();
        registry.group(holder.id(), new ItemStack(item).getDisplayName(), VanillaEntryTypes.ITEM, x -> x.getValue().is(item));
    }

    @Override
    public void registerDisplays(DisplayRegistry registry) {
        registry.registerDisplayGenerator(BuiltinPlugin.CRAFTING, new UpgradeDisplayGenerator());

        // Hide all upgrade recipes
        registry.registerVisibilityPredicate((category, display) ->
            display.getDisplayLocation().map(RecipeModHelpers::shouldRemoveRecipe).orElse(false)
                ? EventResult.interruptFalse() : EventResult.pass());
    }
}
