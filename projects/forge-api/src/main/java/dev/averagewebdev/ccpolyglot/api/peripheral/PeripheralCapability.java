// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.peripheral;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.capabilities.BlockCapability;

/**
 * A {@linkplain BlockCapability block capability} for {@link IPeripheral}s. This should be used to register peripherals
 * for a block. It should <em>NOT</em> be used to query peripherals.
 */
public final class PeripheralCapability {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "peripheral");

    private static final BlockCapability<IPeripheral, Direction> capability = BlockCapability.create(ID, IPeripheral.class, Direction.class);

    private PeripheralCapability() {
    }

    public static BlockCapability<IPeripheral, Direction> get() {
        return capability;
    }
}
