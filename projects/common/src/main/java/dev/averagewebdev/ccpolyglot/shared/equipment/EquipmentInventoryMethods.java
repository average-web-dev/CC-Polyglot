// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/**
 * The {@code inventory} methods of an equipped item ({@link EquippedItem}), on any carrier.
 */
public final class EquipmentInventoryMethods extends AbstractInventoryMethods<EquippedItem> {
    public EquipmentInventoryMethods(MinecraftServer server) {
        this(server.registryAccess());
    }

    public EquipmentInventoryMethods(HolderLookup.Provider registries) {
        super(registries);
    }

    @Override
    protected ItemContainer getContainer(EquippedItem inventory) throws ScriptException {
        return inventory.items();
    }

    @Override
    protected boolean isSelf(EquippedItem inventory, IPeripheral peripheral) {
        return inventory.isDevice(peripheral);
    }

    @Override
    protected @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        return PlatformHelper.get().getContainer(peripheral);
    }
}
