// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;

import java.util.Optional;

/**
 * Charging the turtle from an item equipped on it (a battery), and the item from the turtle. "Push" moves out of the
 * equipped item, "pull" moves into it. The turtle's energy is its fuel; the units are the same (FE on NeoForge, Tech
 * Reborn Energy on Fabric). The turtle never does this by itself.
 *
 * @cc.module turtle_equipment.energy_storage
 */
public final class EquipmentEnergyExtras {
    private final EquippedItem item;
    private final TurtleEquipmentCarrier carrier;

    EquipmentEnergyExtras(EquippedItem item, TurtleEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    /**
     * Charge the turtle from the equipped item, at most the turtle's {@code getMaxChargeRate()} in one call.
     *
     * @param limit The most energy to move. Defaults to as much as the turtle has room for and takes in a call.
     * @return The energy moved, {@code 0} if the item is empty or the turtle is full.
     * @throws ScriptException If the limit is not positive.
     */
    @ScriptFunction(mainThread = true)
    public int pushEnergyToTurtle(Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var turtle = carrier.turtle();
        var space = Math.min(turtle.getEnergyCapacity() - turtle.getEnergyLevel(), rates().getMaxChargeRate());
        if (space <= 0) return 0;

        var moved = item.energy().extractEnergy(Math.min(max, space), false);
        if (moved > 0) turtle.addEnergy(moved);
        return moved;
    }

    /**
     * Charge the equipped item from the turtle's energy, at most the turtle's {@code getMaxDischargeRate()} in one call.
     *
     * @param limit The most energy to move. Defaults to as much as the item has room for and the turtle gives out in a
     *              call.
     * @return The energy moved, {@code 0} if the item is full or the turtle is empty.
     * @throws ScriptException If the limit is not positive.
     */
    @ScriptFunction(mainThread = true)
    public int pullEnergyFromTurtle(Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var turtle = carrier.turtle();
        var available = Math.min(Math.min(max, turtle.getEnergyLevel()), rates().getMaxDischargeRate());
        if (available <= 0) return 0;

        var energy = item.energy();
        var accepted = energy.receiveEnergy(available, true);
        if (accepted <= 0 || !turtle.consumeEnergy(accepted)) return 0;
        return energy.receiveEnergy(accepted, false);
    }

    private TurtleAccessInternal rates() {
        return (TurtleAccessInternal) carrier.turtle();
    }

    private static int checkLimit(Optional<Integer> limit) throws ScriptException {
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");
        return actualLimit;
    }
}
