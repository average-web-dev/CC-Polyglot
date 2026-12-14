// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * A turtle's upgrades and modules, named after their items. The client has the modules in the turtle's description;
 * the upgrades are not sent to it, so they come from the server.
 */
enum TurtleUpgradesProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_upgrades");
    static final String UPGRADE = "gui.cc_polyglot.jade.upgrade";
    static final String MODULE = "gui.cc_polyglot.jade.module";
    private static final String TAG_UPGRADES = "cc_polyglot:upgrades";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof TurtleBlockEntity turtle)) return;

        var slots = ((TurtleAccessInternal) turtle.getAccess()).getUpgradeSlots();
        var registries = accessor.getLevel().registryAccess();
        var upgrades = new ListTag();
        for (var slot = 0; slot < slots.size(); slot++) {
            var item = slots.get(slot);
            if (!item.isEmpty()) upgrades.add(item.save(registries));
        }
        if (!upgrades.isEmpty()) data.put(TAG_UPGRADES, upgrades);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof TurtleBlockEntity turtle)) return;

        var registries = accessor.getLevel().registryAccess();
        for (var tag : accessor.getServerData().getList(TAG_UPGRADES, Tag.TAG_COMPOUND)) {
            var item = ItemStack.parseOptional(registries, (CompoundTag) tag);
            if (!item.isEmpty()) tooltip.add(Component.translatable(UPGRADE, item.getHoverName()));
        }

        var modules = ((TurtleAccessInternal) turtle.getAccess()).getModules();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var module = modules.get(slot);
            if (module != null) tooltip.add(Component.translatable(MODULE, module.item().getHoverName()));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
