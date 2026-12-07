// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.media.items;

import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.filesystem.Mount;
import dev.averagewebdev.ccrhino.api.media.IMedia;
import dev.averagewebdev.ccrhino.core.filesystem.SubMount;
import dev.averagewebdev.ccrhino.shared.ModRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.io.IOException;

/**
 * An {@link IMedia} instance for {@linkplain ModRegistry.Items#TREASURE_DISK treasure disks}.
 */
public final class TreasureDiskMedia implements IMedia {
    public static final IMedia INSTANCE = new TreasureDiskMedia();

    private TreasureDiskMedia() {
    }

    @Override
    public String getLabel(HolderLookup.Provider registries, ItemStack stack) {
        return TreasureDisk.getTitle(stack);
    }

    @Override
    public @Nullable Mount createDataMount(ItemStack stack, ServerLevel level) {
        var rootTreasure = CCRhinoAPI.createResourceMount(level.getServer(), "computercraft", "lua/treasure");
        if (rootTreasure == null) return null;

        var treasureDisk = stack.get(ModRegistry.DataComponents.TREASURE_DISK.get());
        if (treasureDisk == null) return null;

        var subPath = treasureDisk.path();
        try {
            if (rootTreasure.exists(subPath)) {
                return new SubMount(rootTreasure, subPath);
            } else if (rootTreasure.exists("deprecated/" + subPath)) {
                return new SubMount(rootTreasure, "deprecated/" + subPath);
            } else {
                return null;
            }
        } catch (IOException e) {
            return null;
        }
    }
}
