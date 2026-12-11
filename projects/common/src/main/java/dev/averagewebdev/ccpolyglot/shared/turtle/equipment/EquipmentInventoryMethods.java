// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import org.jspecify.annotations.Nullable;

/**
 * The {@code inventory} methods of an item equipped on a turtle.
 */
public final class EquipmentInventoryMethods extends AbstractInventoryMethods<EquippedItem> {
    @Override
    protected ItemContainer getContainer(EquippedItem inventory) throws ScriptException {
        return inventory.items();
    }

    @Override
    protected @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        return PlatformHelper.get().getContainer(peripheral);
    }
}
