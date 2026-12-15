// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModule;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import net.minecraft.world.item.ItemStack;


public class TurtleCraftingTable extends AbstractTurtleUpgrade implements TurtleModuleUpgrade {
    public TurtleCraftingTable(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade.cc_polyglot.crafting_table.adjective", stack);
    }

    @Override
    public IPeripheral createDevice(TurtleModule module) {
        return new CraftingTablePeripheral(module.turtle());
    }

    @Override
    public UpgradeType<TurtleCraftingTable> getType() {
        return ModRegistry.TurtleUpgradeTypes.WORKBENCH.get();
    }
}
