// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * The ID of the disk in a disk drive (Jade lists the disk itself). The drive does not send its disk to the client, so
 * the ID comes from the server.
 */
enum DiskDriveProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "disk_drive");
    private static final String DISK_ID = "gui.cc_polyglot.tooltip.disk_id";
    private static final String TAG_ID = "cc_polyglot:disk_id";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof DiskDriveBlockEntity drive)) return;

        var id = drive.getItem(0).get(ModRegistry.DataComponents.DISK_ID.get());
        if (id != null) data.putInt(TAG_ID, id.id());
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var data = accessor.getServerData();
        if (data.contains(TAG_ID)) tooltip.add(Component.translatable(DISK_ID, data.getInt(TAG_ID)));
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}
