// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Code an upgrade runs for what no attribute covers (#97), registered by id and named by an
 * {@link UpgradeDefinition}'s {@code hook}. Called on the server only.
 */
public interface UpgradeHook {
    /** The registry of hooks. */
    ResourceKey<Registry<UpgradeHook>> REGISTRY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "upgrade_hook"));

    /** A hook named by its id. */
    Codec<Holder<UpgradeHook>> CODEC = RegistryFixedCodec.create(REGISTRY);

    /** The {@link StreamCodec} equivalent of {@link #CODEC}. */
    StreamCodec<RegistryFriendlyByteBuf, Holder<UpgradeHook>> STREAM_CODEC = ByteBufCodecs.holderRegistry(REGISTRY);

    /**
     * The upgrade was fitted, or its carrier was loaded with it.
     *
     * @param carrier The carrier.
     * @param slot    The upgrade slot.
     * @param item    The upgrade's item.
     */
    default void attached(UpgradeCarrier carrier, int slot, ItemStack item) {
    }

    /**
     * The upgrade was removed, or its carrier unloaded.
     *
     * @param carrier The carrier.
     * @param slot    The upgrade slot.
     * @param item    The upgrade's item.
     */
    default void detached(UpgradeCarrier carrier, int slot, ItemStack item) {
    }

    /**
     * Called every tick while the upgrade is fitted.
     *
     * @param carrier The carrier.
     * @param slot    The upgrade slot.
     * @param item    The upgrade's item.
     */
    default void update(UpgradeCarrier carrier, int slot, ItemStack item) {
    }
}
