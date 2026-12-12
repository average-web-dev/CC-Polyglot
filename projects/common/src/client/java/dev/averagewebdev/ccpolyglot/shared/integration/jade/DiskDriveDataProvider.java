// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * The server half of {@link DiskDriveProvider}: the drive does not send its disk to the client, so the server sends
 * the disk's ID. Since Minecraft 1.21.6 Jade wants the server data and the tooltip in separate providers.
 */
enum DiskDriveDataProvider implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final String TAG_ID = "cc_polyglot:disk_id";

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof DiskDriveBlockEntity drive)) return;

        var id = drive.getItem(0).get(ModRegistry.DataComponents.DISK_ID.get());
        if (id != null) data.putInt(TAG_ID, id.id());
    }

    @Override
    public Identifier getUid() {
        return DiskDriveProvider.UID;
    }
}
