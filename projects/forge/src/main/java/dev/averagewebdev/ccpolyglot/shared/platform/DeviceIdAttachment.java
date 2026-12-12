// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Map;

/**
 * The data attachment holding the device ids of a block entity ({@link DeviceIds}).
 */
public final class DeviceIdAttachment {
    private static final DeferredRegister<AttachmentType<?>> REGISTRY = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CCPolyglotAPI.MOD_ID);

    static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<String, DeviceIds.Stored>>> DEVICE_IDS = REGISTRY.register(
        "device_ids", () -> AttachmentType.<Map<String, DeviceIds.Stored>>builder(() -> Map.of()).serialize(MapCodec.assumeMapUnsafe(DeviceIds.CODEC)).build()
    );

    private DeviceIdAttachment() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
