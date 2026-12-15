// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The items equipped on a turtle as the blocks around it see them: the turtle's fluid storage on each loader is a view
 * over these, left before right. Which items hold fluids is for the loader to find out (through the item's fluid
 * capability); a tank that is not one is skipped there.
 */
public final class TurtleTanks {
    private TurtleTanks() {
    }

    /**
     * A module of the turtle that holds fluids, with the rates the asking side has for it.
     *
     * @param slot      The module slot.
     * @param item      A copy of the item; setting it stores the item in the turtle's upgrade.
     * @param fillRate  The most fluid (mB) one operation may put in, {@code 0} for none.
     * @param drainRate The most fluid (mB) one operation may take out, {@code 0} for none.
     */
    public record Tank(int slot, PlatformHelper.ItemReference item, int fillRate, int drainRate) {
    }

    /**
     * The modules, seen from a block next to the turtle.
     *
     * @param turtle The turtle.
     * @param side   The side of the turtle (in the world) the asking block is on, or {@code null} for a query without a
     *               side (it may fill up to the server's maximum, and never drain).
     * @return The modules, in slot order.
     */
    public static List<Tank> from(TurtleAccessInternal turtle, @Nullable Direction side) {
        return collect(turtle, side, false);
    }

    /**
     * The modules for a player's bucket: no rates apply.
     *
     * @param turtle The turtle.
     * @return The modules, in slot order.
     */
    public static List<Tank> forPlayer(TurtleAccessInternal turtle) {
        return collect(turtle, null, true);
    }

    /**
     * Whether a module of the turtle holds fluids. Also works on the client.
     *
     * @param turtle The turtle.
     * @return Whether one of the modules is a fluid container.
     */
    public static boolean hasTank(TurtleAccessInternal turtle) {
        var modules = turtle.getModules();
        for (var slot = 0; slot < modules.size(); slot++) {
            var module = modules.get(slot);
            if (module == null || !(module.upgrade() instanceof TurtleEquipment)) continue;
            var item = module.item();
            if (!item.isEmpty() && PlatformHelper.get().getFluidContainer(PlatformHelper.ItemReference.readOnly(item.copyWithCount(1))) != null) {
                return true;
            }
        }
        return false;
    }

    private static List<Tank> collect(TurtleAccessInternal turtle, @Nullable Direction side, boolean player) {
        var tanks = new ArrayList<Tank>(2);
        try {
            var modules = turtle.getModules();
            for (var slot = 0; slot < modules.size(); slot++) {
                var module = modules.get(slot);
                if (module == null || !(module.upgrade() instanceof TurtleEquipment)) continue;
                var handle = module.handle();
                var tankSlot = slot;

                var stack = handle.getItem();
                if (stack.isEmpty()) continue;
                var reference = new PlatformHelper.ItemReference() {
                    private ItemStack item = stack;

                    @Override
                    public ItemStack get() {
                        return item;
                    }

                    @Override
                    public void set(ItemStack stack) {
                        item = stack;
                        handle.setItem(stack);
                    }
                };

                int fill, drain;
                if (player) {
                    fill = drain = Integer.MAX_VALUE;
                } else if (side == null) {
                    fill = Config.turtleMaxFluidFillRate;
                    drain = 0;
                } else {
                    var local = DirectionUtil.toLocal(turtle.getDirection(), side);
                    fill = Math.min(turtle.getFluidFillRate(tankSlot, local), Config.turtleMaxFluidFillRate);
                    drain = Math.min(turtle.getFluidDrainRate(tankSlot, local), Config.turtleMaxFluidDrainRate);
                }
                tanks.add(new Tank(tankSlot, reference, fill, drain));
            }
        } catch (IllegalStateException e) {
            // Removed, or asked from another thread: no tanks then.
            return List.of();
        }
        return tanks;
    }
}
