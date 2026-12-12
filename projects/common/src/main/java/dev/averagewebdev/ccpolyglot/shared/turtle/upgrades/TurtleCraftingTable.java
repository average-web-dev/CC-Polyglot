// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.world.item.ItemStackTemplate;


public class TurtleCraftingTable extends AbstractTurtleUpgrade {
<<<<<<< HEAD
    public TurtleCraftingTable(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade.cc_polyglot.crafting_table.adjective", stack);
=======
    public TurtleCraftingTable(ItemStackTemplate stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade.minecraft.crafting_table.adjective", stack);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    public IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return new CraftingTablePeripheral(turtle);
    }

    @Override
    public UpgradeType<TurtleCraftingTable> getType() {
        return ModRegistry.TurtleUpgradeTypes.WORKBENCH.get();
    }
}
