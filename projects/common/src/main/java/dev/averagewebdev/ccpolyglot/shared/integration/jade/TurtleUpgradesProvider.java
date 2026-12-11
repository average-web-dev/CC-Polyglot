// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** A turtle's upgrades, named after their items. The client has them for drawing the turtle. */
enum TurtleUpgradesProvider implements IBlockComponentProvider {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_upgrades");
    static final String LEFT = "gui.cc_polyglot.jade.upgrade.left";
    static final String RIGHT = "gui.cc_polyglot.jade.upgrade.right";

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof TurtleBlockEntity turtle)) return;

        for (var side : TurtleSide.values()) {
            var upgrade = turtle.getAccess().getUpgradeWithData(side);
            if (upgrade == null) continue;
            var name = upgrade.getUpgradeItem().getHoverName();
            tooltip.add(Component.translatable(side == TurtleSide.LEFT ? LEFT : RIGHT, name));
        }
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
