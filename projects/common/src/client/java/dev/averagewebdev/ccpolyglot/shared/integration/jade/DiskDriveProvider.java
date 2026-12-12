// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * The ID of the disk in a disk drive (Jade lists the disk itself). The drive does not send its disk to the client, so
 * the ID comes from the server ({@link DiskDriveDataProvider}).
 */
enum DiskDriveProvider implements IBlockComponentProvider {
    INSTANCE;

    static final Identifier UID = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "disk_drive");
    private static final String DISK_ID = "gui.cc_polyglot.tooltip.disk_id";

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var data = accessor.getServerData();
        data.getInt(DiskDriveDataProvider.TAG_ID).ifPresent(id -> tooltip.add(Component.translatable(DISK_ID, id)));
    }

    @Override
    public Identifier getUid() {
        return UID;
    }
}
