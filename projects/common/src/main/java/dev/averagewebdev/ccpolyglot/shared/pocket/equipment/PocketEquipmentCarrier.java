// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.equipment;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentCarrier;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A pocket computer carrying an item on its back ({@link dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment}).
 *
 * @param pocket The pocket computer.
 */
public record PocketEquipmentCarrier(IPocketAccess pocket) implements EquipmentCarrier {
    /** The type of every item that holds something, plugged into a pocket computer as a module. */
    public static final String TYPE = "pocket_module";

    /**
     * Create the device of the item equipped on a pocket computer.
     *
     * @param pocket The pocket computer.
     * @return The device, or {@code null} if nothing is equipped.
     */
    public static @Nullable EquipmentPeripheral device(IPocketAccess pocket) {
        return EquipmentPeripheral.create(new PocketEquipmentCarrier(pocket), pocket.getUpgradeHandle(), false);
    }

    @Override
    public String deviceType() {
        return TYPE;
    }

    @Override
    public Object target() {
        return pocket;
    }

    @Override
    public @Nullable MinecraftServer server() {
        return pocket.getLevel().getServer();
    }

    @Override
    public List<Object> extras(EquippedItem item, Set<String> types) {
        var extras = new ArrayList<Object>(2);
        if (types.contains(EquipmentPeripheral.INVENTORY)) extras.add(new PocketInventoryExtras(item, this));
        if (types.contains(EquipmentPeripheral.FLUID_STORAGE)) extras.add(new PocketTankExtras(item, this));
        return extras;
    }
}
