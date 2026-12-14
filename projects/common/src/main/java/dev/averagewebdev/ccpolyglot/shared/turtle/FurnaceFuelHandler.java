// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleFuelHandler;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.world.item.ItemStack;

/**
 * Burns items as a furnace does: the burn time is asked once per item that is lit (it may change between items, or
 * have a cost), times the server's {@code fuel_to_energy_factor} (#99).
 */
public final class FurnaceFuelHandler implements TurtleFuelHandler {
    @Override
    public boolean isFuel(ITurtleAccess turtle, ItemStack stack) {
        return PlatformHelper.get().getBurnTime(stack) > 0;
    }

    @Override
    public long burn(ITurtleAccess turtle, ItemStack item) {
        return energyOf(item);
    }

    /**
     * The energy an item gives when it burns in a turtle: coal with the default factor gives 1600 * 5 = 8,000 FE.
     *
     * @param item The item.
     * @return Its energy in FE, 0 if it is no fuel.
     */
    public static long energyOf(ItemStack item) {
        return (long) PlatformHelper.get().getBurnTime(item) * Config.turtleFuelToEnergyFactor;
    }
}
