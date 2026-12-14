// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarrierAttributeValuesTest {
    private static final CarrierAttribute CAPACITY = new CarrierAttribute(
        (kind, family) -> family == ComputerFamily.ADVANCED ? 2000 : 400, 0, 10_000, true
    );
    private static final CarrierAttribute TICKS = new CarrierAttribute((kind, family) -> 8, 1, 100, true);
    private static final CarrierAttribute RATIO = new CarrierAttribute((kind, family) -> 1, 0, 10, false);

    private static UpgradeModifier modifier(CarrierAttribute attribute, Operation operation, double amount) {
        return new UpgradeModifier(Holder.direct(attribute), operation, amount);
    }

    private static CarrierAttributeValues values(UpgradeModifier... modifiers) {
        return new CarrierAttributeValues(CarrierKind.TURTLE, ComputerFamily.NORMAL, List.of(modifiers));
    }

    @Test
    void baseDependsOnTheTier() {
        assertEquals(400, CarrierAttributeValues.base(CarrierKind.TURTLE, ComputerFamily.NORMAL).get(CAPACITY));
        assertEquals(2000, CarrierAttributeValues.base(CarrierKind.TURTLE, ComputerFamily.ADVANCED).get(CAPACITY));
    }

    @Test
    void operationsApplyInVanillasOrder() {
        // (400 + 100) = 500; + 500 * 0.5 + 500 * 1 = 1250; * 1.2 = 1500.
        var values = values(
            modifier(CAPACITY, Operation.ADD_MULTIPLIED_TOTAL, 0.2),
            modifier(CAPACITY, Operation.ADD_MULTIPLIED_BASE, 0.5),
            modifier(CAPACITY, Operation.ADD_VALUE, 100),
            modifier(CAPACITY, Operation.ADD_MULTIPLIED_BASE, 1)
        );
        assertEquals(1500, values.get(CAPACITY));
    }

    @Test
    void theSameUpgradeTwiceCountsTwice() {
        var bigger = modifier(CAPACITY, Operation.ADD_MULTIPLIED_BASE, 1);
        assertEquals(800, values(bigger).get(CAPACITY));
        assertEquals(1200, values(bigger, bigger).get(CAPACITY));
    }

    @Test
    void otherAttributesAreLeftAlone() {
        assertEquals(8, values(modifier(CAPACITY, Operation.ADD_VALUE, 100)).get(TICKS));
    }

    @Test
    void integersRoundDownAndClamp() {
        assertEquals(4, values(modifier(TICKS, Operation.ADD_MULTIPLIED_TOTAL, -0.45)).get(TICKS), "8 * 0.55 = 4.4");
        assertEquals(1, values(modifier(TICKS, Operation.ADD_MULTIPLIED_TOTAL, -1)).get(TICKS), "at least the minimum");
        assertEquals(10_000, values(modifier(CAPACITY, Operation.ADD_MULTIPLIED_TOTAL, 100)).get(CAPACITY), "at most the maximum");
        assertEquals(0.5, values(modifier(RATIO, Operation.ADD_MULTIPLIED_TOTAL, -0.5)).get(RATIO), "fractions stay");
    }

    @Test
    void getIntSaturates() {
        var huge = new CarrierAttribute((kind, family) -> 1e12, 0, 1e15, true);
        assertEquals(Integer.MAX_VALUE, values().getInt(huge));
    }
}
