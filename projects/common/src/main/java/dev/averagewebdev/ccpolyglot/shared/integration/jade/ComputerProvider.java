// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.AbstractComputerBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** The ID of a computer or turtle, already known to the client (its label is the tooltip's title). */
enum ComputerProvider implements IBlockComponentProvider {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "computer");
    private static final String COMPUTER_ID = "gui.cc_polyglot.tooltip.computer_id";

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof AbstractComputerBlockEntity computer)) return;

        // A computer gets its ID when it first starts.
        var id = computer.getComputerID();
        if (id >= 0) tooltip.add(Component.translatable(COMPUTER_ID, id));
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
