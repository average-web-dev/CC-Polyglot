// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.turtle.upgrades;

import dev.averagewebdev.ccrhino.api.peripheral.IPeripheral;
import dev.averagewebdev.ccrhino.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccrhino.api.turtle.TurtleSide;
import dev.averagewebdev.ccrhino.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.shared.ModRegistry;
import dev.averagewebdev.ccrhino.shared.peripheral.compass.CompassPeripheral;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A compass on a side of a turtle: the {@link CompassPeripheral}, and the turtle knows which way it faces.
 */
public class TurtleCompass extends AbstractTurtleUpgrade {
    public TurtleCompass(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade.cc_rhino.compass.adjective", stack);
    }

    @Override
    public IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return new Peripheral(turtle, side);
    }

    // Any compass may be equipped (a lodestone compass, a renamed one); its components come back when unequipped.
    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return true;
    }

    @Override
    public DataComponentPatch getUpgradeData(ItemStack stack) {
        return stack.getComponentsPatch();
    }

    @Override
    public ItemStack getUpgradeItem(DataComponentPatch upgradeData) {
        var item = getCraftingItem().copy();
        item.applyComponents(upgradeData);
        return item;
    }

    @Override
    public UpgradeType<TurtleCompass> getType() {
        return ModRegistry.TurtleUpgradeTypes.COMPASS.get();
    }

    private final class Peripheral extends CompassPeripheral {
        private final ITurtleAccess turtle;
        private final TurtleSide side;

        Peripheral(ITurtleAccess turtle, TurtleSide side) {
            this.turtle = turtle;
            this.side = side;
        }

        @Override
        protected ServerLevel level() {
            return (ServerLevel) turtle.getLevel();
        }

        @Override
        protected Vec3 position() {
            return Vec3.atCenterOf(turtle.getPosition());
        }

        @Override
        protected ItemStack compass() {
            return getUpgradeItem(turtle.getUpgradeData(side));
        }

        @Override
        protected void setCompassData(DataComponentPatch data) {
            turtle.setUpgradeData(side, data);
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return other instanceof Peripheral compass && compass.turtle == turtle && compass.side == side;
        }

        @Override
        public Object getTarget() {
            return turtle;
        }
    }
}
