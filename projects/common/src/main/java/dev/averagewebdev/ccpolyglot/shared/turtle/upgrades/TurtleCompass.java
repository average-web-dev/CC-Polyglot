// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModule;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A compass as a turtle's module: the {@link CompassPeripheral}, and the turtle knows which way it faces.
 */
public class TurtleCompass extends AbstractTurtleUpgrade implements TurtleModuleUpgrade {
    public TurtleCompass(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, "upgrade.cc_polyglot.compass.adjective", stack);
    }

    @Override
    public IPeripheral createDevice(TurtleModule module) {
        return new Peripheral(module);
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
        private final TurtleModule module;
        private final ITurtleAccess turtle;

        Peripheral(TurtleModule module) {
            this.module = module;
            turtle = module.turtle();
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
            return getUpgradeItem(module.data());
        }

        @Override
        protected void setCompassData(DataComponentPatch data) {
            module.updateData(data);
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return other instanceof Peripheral compass && compass.turtle == turtle && compass.module.slot() == module.slot();
        }

        @Override
        public Object getTarget() {
            return turtle;
        }
    }
}
