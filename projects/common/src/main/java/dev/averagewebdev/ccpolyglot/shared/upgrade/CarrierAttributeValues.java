// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;

import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

import java.util.List;

/**
 * The attribute values of one carrier: its kind and tier and the modifiers of its fitted upgrades, once per copy of an
 * upgrade. Values are computed on each call, so a config reload changes the base values at once.
 * <p>
 * The order is vanilla's: the base plus every {@code add_value}, then that plus the sum of it times every
 * {@code add_multiplied_base}, then times {@code 1 + amount} for every {@code add_multiplied_total}; finally rounded and
 * clamped by the attribute ({@link CarrierAttribute#limit}).
 *
 * @param kind      The kind of carrier.
 * @param family    Its tier.
 * @param modifiers The modifiers of its upgrades.
 */
public record CarrierAttributeValues(CarrierKind kind, ComputerFamily family, List<UpgradeModifier> modifiers) {
    public CarrierAttributeValues {
        modifiers = List.copyOf(modifiers);
    }

    /**
     * A carrier without upgrades.
     *
     * @param kind   The kind of carrier.
     * @param family Its tier.
     * @return Its values, the base values.
     */
    public static CarrierAttributeValues base(CarrierKind kind, ComputerFamily family) {
        return new CarrierAttributeValues(kind, family, List.of());
    }

    /**
     * The value of an attribute.
     *
     * @param attribute The attribute.
     * @return Its value for this carrier.
     */
    public double get(CarrierAttribute attribute) {
        return compute(attribute, attribute.base(kind, family), modifiers);
    }

    /**
     * The value of an integer attribute.
     *
     * @param attribute The attribute.
     * @return Its value for this carrier, saturated to an {@code int}.
     */
    public int getInt(CarrierAttribute attribute) {
        return (int) Math.clamp((long) get(attribute), Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    static double compute(CarrierAttribute attribute, double base, List<UpgradeModifier> modifiers) {
        var value = base;
        for (var modifier : modifiers) {
            if (modifier.attribute().value() == attribute && modifier.operation() == Operation.ADD_VALUE) {
                value += modifier.amount();
            }
        }

        var result = value;
        for (var modifier : modifiers) {
            if (modifier.attribute().value() == attribute && modifier.operation() == Operation.ADD_MULTIPLIED_BASE) {
                result += value * modifier.amount();
            }
        }

        for (var modifier : modifiers) {
            if (modifier.attribute().value() == attribute && modifier.operation() == Operation.ADD_MULTIPLIED_TOTAL) {
                result *= 1 + modifier.amount();
            }
        }

        return attribute.limit(result);
    }
}
