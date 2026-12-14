// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** A turtle's modules, named after their items. The client has them in the turtle's description. */
enum TurtleUpgradesProvider implements IBlockComponentProvider {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_upgrades");
    static final String MODULE = "gui.cc_polyglot.jade.module";

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof TurtleBlockEntity turtle)) return;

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
