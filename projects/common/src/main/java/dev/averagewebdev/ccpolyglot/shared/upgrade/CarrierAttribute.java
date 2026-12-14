// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * A number a carrier has (#97), such as a turtle's energy capacity: a base value per kind of carrier and tier, changed
 * by the {@linkplain UpgradeModifier modifiers} of its upgrades. Attributes are registered in code, as something has to
 * act on them.
 */
public final class CarrierAttribute {
    /** The registry of attributes. */
    public static final ResourceKey<Registry<CarrierAttribute>> REGISTRY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "carrier_attribute"));

    /** An attribute named by its id. */
    public static final Codec<Holder<CarrierAttribute>> CODEC = RegistryFixedCodec.create(REGISTRY);

    /** The {@link StreamCodec} equivalent of {@link #CODEC}. */
    public static final StreamCodec<RegistryFriendlyByteBuf, Holder<CarrierAttribute>> STREAM_CODEC = ByteBufCodecs.holderRegistry(REGISTRY);

    /** The value an attribute starts from. */
    @FunctionalInterface
    public interface Base {
        /**
         * The base value for a carrier.
         *
         * @param kind   The kind of carrier.
         * @param family Its tier.
         * @return The value before any upgrade.
         */
        double get(CarrierKind kind, ComputerFamily family);
    }

    private final Base base;
    private final double min;
    private final double max;
    private final boolean integer;

    /**
     * Create an attribute.
     *
     * @param base    The base value per carrier, usually from the server config (read each time, so a reload applies).
     * @param min     The smallest value the modifiers may bring it to.
     * @param max     The largest value.
     * @param integer Whether the value is a whole number (rounded down after the modifiers).
     */
    public CarrierAttribute(Base base, double min, double max, boolean integer) {
        if (min > max) throw new IllegalArgumentException("min > max");
        this.base = base;
        this.min = min;
        this.max = max;
        this.integer = integer;
    }

    /**
     * The value of this attribute before any upgrade.
     *
     * @param kind   The kind of carrier.
     * @param family Its tier.
     * @return The base value.
     */
    public double base(CarrierKind kind, ComputerFamily family) {
        return base.get(kind, family);
    }

    /**
     * Round and clamp a computed value to what this attribute allows.
     *
     * @param value The value after the modifiers.
     * @return The value in range, rounded down for integer attributes.
     */
    public double limit(double value) {
        if (Double.isNaN(value)) value = min;
        if (integer) value = Math.floor(value);
        return Math.clamp(value, min, max);
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public boolean isInteger() {
        return integer;
    }
}
