// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * How far a carrier is upgraded (#97 P3): what its upgrade slots, inventory and attributes start from. It stands beside
 * the {@linkplain ComputerFamily family}, which says only what kind of computer it is (colour, its terminal).
 */
public enum CarrierTier implements StringRepresentable {
    BASIC(1, 3),
    ADVANCED(4, 4),
    /** Above advanced, made by smithing; only turtles and pocket computers have it, its family stays advanced. */
    NETHERITE(8, 5);

    public static final Codec<CarrierTier> CODEC = StringRepresentable.fromEnum(CarrierTier::values);

    /** The largest inventory any tier has. */
    public static final int MAX_INVENTORY_SIZE = 25;

    private final int upgradeSlots;
    private final int inventoryWidth;

    CarrierTier(int upgradeSlots, int inventoryWidth) {
        this.upgradeSlots = upgradeSlots;
        this.inventoryWidth = inventoryWidth;
    }

    /**
     * The tier of a carrier of a family that has no tier of its own (no netherite).
     *
     * @param family The family.
     * @return Its tier.
     */
    public static CarrierTier of(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? ADVANCED : BASIC;
    }

    /**
     * The upgrade slots this tier has.
     *
     * @return The number of slots.
     */
    public int upgradeSlots() {
        return upgradeSlots;
    }

    /**
     * The width of a turtle's inventory of this tier, a square: 3 × 3, 4 × 4 or 5 × 5.
     *
     * @return The slots per row.
     */
    public int inventoryWidth() {
        return inventoryWidth;
    }

    /**
     * The slots of a turtle's inventory of this tier.
     *
     * @return The number of slots.
     */
    public int inventorySize() {
        return inventoryWidth * inventoryWidth;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
