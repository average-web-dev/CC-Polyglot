// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * The tooltip of an item in its detailed information, as a player sees it with advanced tooltips (F3 + H): {@code
 * tooltip}, one string per line, without formatting. Items and mods write these lines, so this runs on the server
 * thread like every detail provider; an item whose tooltip fails (client-only code on a dedicated server) has none.
 */
public final class ItemTooltipDetails {
    private static final Logger LOG = LoggerFactory.getLogger(ItemTooltipDetails.class);

    private ItemTooltipDetails() {
    }

    /** The tooltip of an item, one string per line, or {@code null} if it cannot be built. */
    public static @Nullable List<String> read(HolderLookup.Provider registries, ItemStack stack) {
        // TODO(26.1): the server is no longer reachable from here, so the context has the registries but no level: a
        //  filled map's tooltip lacks the lines read from its map data.
        var context = Item.TooltipContext.of(registries);
        try {
            var lines = stack.getTooltipLines(context, null, TooltipFlag.ADVANCED);
            return lines.stream().map(Component::getString).toList();
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Cannot build the tooltip of {}", stack, e);
            return null;
        }
    }
}
