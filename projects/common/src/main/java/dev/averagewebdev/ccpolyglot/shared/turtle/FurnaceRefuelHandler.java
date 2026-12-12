// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleRefuelHandler;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.OptionalInt;

/**
 * Burns items as a furnace does: the burn time is asked once per item that is burnt (it may change between items, or
 * have a cost), and what an item leaves behind (an empty bucket, or the item itself for a reusable fuel) goes back
 * into the slot it came from once that slot is empty, else elsewhere into the inventory.
 */
public final class FurnaceRefuelHandler implements TurtleRefuelHandler {
    @Override
    public OptionalInt refuel(ITurtleAccess turtle, ItemStack currentStack, int slot, int limit) {
<<<<<<< HEAD
        if (limit == 0) return getFuelPerItem(currentStack) > 0 ? OptionalInt.of(0) : OptionalInt.empty();
=======
        var fuelPerItem = getFuelPerItem(((ServerLevel) turtle.getLevel()).getServer(), currentStack);
        if (fuelPerItem <= 0) return OptionalInt.empty();
        if (limit == 0) return OptionalInt.of(0);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        var inventory = turtle.getInventory();
        var space = (long) turtle.getEnergyCapacity() - turtle.getEnergyLevel();
        var energy = 0L;
        for (var burnt = 0; burnt < limit; burnt++) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty()) break;

<<<<<<< HEAD
            var fuel = getFuelPerItem(stack);
            if (fuel <= 0) {
                if (burnt == 0) return OptionalInt.empty();
                break;
            }
            // Stop once the turtle is full, without burning another item.
            if (energy >= space) break;
=======
        var stack = turtle.getInventory().removeItem(slot, limit);
        var fuelToGive = fuelPerItem * stack.getCount();
        // Store the replacement item in the inventory
        var replacementStack = PlatformHelper.get().getCraftingRemainingItem(stack);
        if (replacementStack != null) TurtleUtil.storeItemOrDrop(turtle, replacementStack.create());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

            var item = stack.split(1);
            var remainder = PlatformHelper.get().getCraftingRemainingItem(item);
            if (!remainder.isEmpty()) {
                if (inventory.getItem(slot).isEmpty()) {
                    inventory.setItem(slot, remainder);
                } else {
                    TurtleUtil.storeItemOrDrop(turtle, remainder);
                }
            }
            energy += fuel;
        }

        inventory.setChanged();
        return OptionalInt.of((int) Math.min(Integer.MAX_VALUE, energy));
    }

<<<<<<< HEAD
    private static int getFuelPerItem(ItemStack stack) {
        // FE = burnTime * factor (coal with the default factor: 1600 * 5 = 8,000 FE).
        return PlatformHelper.get().getBurnTime(stack) * Config.turtleFuelToEnergyFactor;
=======
    private static int getFuelPerItem(MinecraftServer server, ItemStack stack) {
        return (PlatformHelper.get().getBurnTime(server, stack) * 5) / 100;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }
}
