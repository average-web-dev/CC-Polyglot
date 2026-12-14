// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentCarrier;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModule;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A turtle's module slot as the carrier of a module that holds items, fluids or energy, with the turtle's extras:
 * moving items and energy between the item and the turtle, pumping and pouring, the fluid exchange with the blocks
 * around.
 *
 * @param turtle The turtle.
 * @param slot   The module slot the item is in.
 */
public record TurtleEquipmentCarrier(TurtleAccessInternal turtle, int slot) implements EquipmentCarrier {
    /** The type of every module of a turtle. */
    public static final String TYPE = "turtle_module";

    /**
     * Create the device of a module that holds items, fluids or energy.
     *
     * @param module The module.
     * @return The device, or {@code null} if the item holds nothing.
     */
    public static @Nullable EquipmentPeripheral device(TurtleModule module) {
        return EquipmentPeripheral.create(new TurtleEquipmentCarrier(module.turtle(), module.slot()), module.handle(), false);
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
        return extras;
    }
}
