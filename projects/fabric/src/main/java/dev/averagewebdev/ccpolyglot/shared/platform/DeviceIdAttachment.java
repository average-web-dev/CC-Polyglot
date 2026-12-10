// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * The data attachment holding the device ids of a block entity ({@link DeviceIds}).
 */
public final class DeviceIdAttachment {
    static final AttachmentType<Map<String, DeviceIds.Stored>> DEVICE_IDS = AttachmentRegistry.createPersistent(
        ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "device_ids"), DeviceIds.CODEC
    );

    private DeviceIdAttachment() {
    }

    /** Register the attachment, which must happen while the mod initialises. */
    public static void register() {
    }
}
