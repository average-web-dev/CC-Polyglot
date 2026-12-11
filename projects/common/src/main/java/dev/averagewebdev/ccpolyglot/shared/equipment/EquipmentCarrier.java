// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * What an item is equipped on (a turtle's side, a pocket computer's back): what its {@link EquipmentPeripheral} needs
 * beyond the item itself.
 */
public interface EquipmentCarrier {
    /**
     * The device type every item equipped on this carrier has besides its own id ({@code turtle_equipment}), which
     * programs look for and which names the carrier's extra methods.
     *
     * @return The type.
     */
    String deviceType();

    /**
     * The device's target ({@link dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral#getTarget()}).
     *
     * @return The carrier itself (the turtle, the pocket computer).
     */
    Object target();

    /**
     * The server the carrier is on.
     *
     * @return The server, or {@code null} on the client.
     */
    @Nullable MinecraftServer server();

    /**
     * The objects holding the carrier's extra methods for an equipped item.
     *
     * @param item  The equipped item.
     * @param types What the item holds ({@link EquipmentPeripheral#INVENTORY} and the others).
     * @return The objects, whose methods are added to the item's device.
     */
    List<Object> extras(EquippedItem item, Set<String> types);
}
