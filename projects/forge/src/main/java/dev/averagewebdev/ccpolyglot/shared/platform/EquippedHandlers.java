// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

/**
 * The fluids and energy of an equipped item as NeoForge handlers, for a block's device that names it: its target is
 * the carrier (the turtle), whose own capabilities are not the item's. Every change is written back to the upgrade
 * (through the item's {@link PlatformHelperImpl#itemAccess ItemAccess}, on the transaction's final commit).
 */
public final class EquippedHandlers {
    private EquippedHandlers() {
    }

    public static @Nullable ResourceHandler<FluidResource> fluids(EquipmentPeripheral equipment) {
        var item = reference(equipment);
        var access = item == null ? null : PlatformHelperImpl.itemAccess(item);
        return access == null ? null : access.getCapability(Capabilities.Fluid.ITEM);
    }

    public static @Nullable EnergyHandler energy(EquipmentPeripheral equipment) {
        var item = reference(equipment);
        var access = item == null ? null : PlatformHelperImpl.itemAccess(item);
        return access == null ? null : access.getCapability(Capabilities.Energy.ITEM);
    }

    private static PlatformHelper.@Nullable ItemReference reference(EquipmentPeripheral equipment) {
        try {
            return equipment.item().reference();
        } catch (ScriptException e) {
            return null;
        }
    }
}
