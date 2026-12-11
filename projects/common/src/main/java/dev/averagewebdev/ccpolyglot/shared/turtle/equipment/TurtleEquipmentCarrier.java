// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentCarrier;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One side of a turtle as the carrier of an equipped item, with the turtle's extras: moving items and energy between
 * the item and the turtle, pumping and pouring, the fluid exchange with the blocks around.
 *
 * @param turtle The turtle.
 * @param side   The side the item is on.
 */
public record TurtleEquipmentCarrier(ITurtleAccess turtle, TurtleSide side) implements EquipmentCarrier {
    /** The type of every item equipped on a turtle. */
    public static final String TYPE = "turtle_equipment";

    /**
     * Create the device of the item equipped on one side of a turtle.
     *
     * @param turtle The turtle.
     * @param side   The side the item is on.
     * @return The device, or {@code null} if nothing is equipped there.
     */
    public static @Nullable EquipmentPeripheral device(ITurtleAccess turtle, TurtleSide side) {
        return EquipmentPeripheral.create(new TurtleEquipmentCarrier(turtle, side), turtle.getUpgradeHandle(side), false);
    }

    /**
     * Create the device of an item equipped for something else (a tool), if it holds items, fluids or energy.
     *
     * @param turtle The turtle.
     * @param side   The side the item is on.
     * @return The device, or {@code null} if nothing is equipped there or the item holds nothing.
     */
    public static @Nullable EquipmentPeripheral holdingDevice(ITurtleAccess turtle, TurtleSide side) {
        return EquipmentPeripheral.create(new TurtleEquipmentCarrier(turtle, side), turtle.getUpgradeHandle(side), true);
    }

    @Override
    public String deviceType() {
        return TYPE;
    }

    @Override
    public Object target() {
        return turtle;
    }

    @Override
    public @Nullable MinecraftServer server() {
        return turtle.getLevel().getServer();
    }

    @Override
    public List<Object> extras(EquippedItem item, Set<String> types) {
        var extras = new ArrayList<>();
        if (types.contains(EquipmentPeripheral.INVENTORY)) extras.add(new EquipmentInventoryExtras(item, this));
        if (types.contains(EquipmentPeripheral.FLUID_STORAGE)) {
            extras.add(new EquipmentTankExtras(item, this));
            extras.add(new EquipmentFluidExchange(item, this));
        }
        if (types.contains(EquipmentPeripheral.ENERGY_STORAGE)) extras.add(new EquipmentEnergyExtras(item, this));
        return extras;
    }
}
