// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;

/**
 * How far a carrier is upgraded (#97 P3): what its upgrade slots, inventory and attributes start from. It stands beside
 * the {@linkplain ComputerFamily family}, which says only what kind of computer it is (colour, its terminal).
 */
public enum CarrierTier {
    BASIC(1, 3),
    ADVANCED(4, 4);

    /** The largest inventory any tier has. */
    public static final int MAX_INVENTORY_SIZE = 16;

    private final int upgradeSlots;
    private final int inventoryWidth;

    CarrierTier(int upgradeSlots, int inventoryWidth) {
        this.upgradeSlots = upgradeSlots;
        this.inventoryWidth = inventoryWidth;
    }

    /**
     * The tier of a carrier of a family, while no tier has a family of its own.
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
     * The width of a turtle's inventory of this tier, a square: 3 × 3 or 4 × 4.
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
}
