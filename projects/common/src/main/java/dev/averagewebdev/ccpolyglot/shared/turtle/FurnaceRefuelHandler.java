// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleRefuelHandler;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.world.item.ItemStack;

import java.util.OptionalInt;

public final class FurnaceRefuelHandler implements TurtleRefuelHandler {
    @Override
    public OptionalInt refuel(ITurtleAccess turtle, ItemStack currentStack, int slot, int limit) {
        var fuelPerItem = getFuelPerItem(currentStack);
        if (fuelPerItem <= 0) return OptionalInt.empty();
        if (limit == 0) return OptionalInt.of(0);

        var fuelSpaceLeft = turtle.getEnergyCapacity() - turtle.getEnergyLevel();
        var fuelItemLimit = (int) Math.ceil(fuelSpaceLeft / (double) fuelPerItem);
        if (limit > fuelItemLimit) limit = fuelItemLimit;

        var stack = turtle.getInventory().removeItem(slot, limit);
        var fuelToGive = fuelPerItem * stack.getCount();
        // Store the replacement item in the inventory
        var replacementStack = PlatformHelper.get().getCraftingRemainingItem(stack);
        if (!replacementStack.isEmpty()) TurtleUtil.storeItemOrDrop(turtle, replacementStack);

        turtle.getInventory().setChanged();

        return OptionalInt.of(fuelToGive);
    }

    private static int getFuelPerItem(ItemStack stack) {
        // FE = burnTime * factor (e.g. coal: 1600 * 30 = 48,000 FE).
        return PlatformHelper.get().getBurnTime(stack) * Config.turtleFuelToEnergyFactor;
    }
}
