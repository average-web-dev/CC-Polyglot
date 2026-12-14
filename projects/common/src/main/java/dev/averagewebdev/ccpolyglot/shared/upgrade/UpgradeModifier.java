// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * A change an upgrade makes to an attribute of its carrier, with vanilla's operations (see
 * {@link CarrierAttributeValues} for the order they apply in).
 *
 * @param attribute The attribute changed.
 * @param operation How the amount applies.
 * @param amount    The amount.
 */
public record UpgradeModifier(Holder<CarrierAttribute> attribute, AttributeModifier.Operation operation, double amount) {
    public static final Codec<UpgradeModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
        CarrierAttribute.CODEC.fieldOf("attribute").forGetter(UpgradeModifier::attribute),
        AttributeModifier.Operation.CODEC.fieldOf("operation").forGetter(UpgradeModifier::operation),
        Codec.DOUBLE.fieldOf("amount").forGetter(UpgradeModifier::amount)
    ).apply(i, UpgradeModifier::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpgradeModifier> STREAM_CODEC = StreamCodec.composite(
        CarrierAttribute.STREAM_CODEC, UpgradeModifier::attribute,
        AttributeModifier.Operation.STREAM_CODEC, UpgradeModifier::operation,
        ByteBufCodecs.DOUBLE, UpgradeModifier::amount,
        UpgradeModifier::new
    );
}
