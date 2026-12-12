// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.AbstractPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A compass (or recovery compass) on the back of a pocket computer: the {@link CompassPeripheral}, and the pocket
 * computer knows which way its holder faces.
 */
public class PocketCompass extends AbstractPocketUpgrade {
    public PocketCompass(ItemStackTemplate stack) {
        super(stack.is(Items.RECOVERY_COMPASS) ? "upgrade.cc_polyglot.recovery_compass.adjective" : "upgrade.cc_polyglot.compass.adjective", stack);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(IPocketAccess access) {
        return new Peripheral(access);
    }

    // Any compass may be equipped (a lodestone compass, a renamed one); its components come back when unequipped.
    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return true;
    }

    @Override
    public DataComponentPatch getUpgradeData(ItemStackTemplate stack) {
        return stack.components();
    }

    @Override
    public ItemStackTemplate getUpgradeItem(DataComponentPatch upgradeData) {
        return ItemStackTemplate.fromNonEmptyStack(getCraftingItem().apply(upgradeData));
    }

    @Override
    public UpgradeType<PocketCompass> getType() {
        return ModRegistry.PocketUpgradeTypes.COMPASS.get();
    }

    private final class Peripheral extends CompassPeripheral {
        private final IPocketAccess pocket;

        Peripheral(IPocketAccess pocket) {
            this.pocket = pocket;
        }

        @Override
        protected ServerLevel level() {
            return pocket.getLevel();
        }

        @Override
        protected Vec3 position() {
            return pocket.getPosition();
        }

        @Override
        protected ItemStack compass() {
            return getUpgradeItem(pocket.getUpgradeData()).create();
        }

        @Override
        protected void setCompassData(DataComponentPatch data) {
            pocket.setUpgradeData(data);
        }

        @Override
        protected @Nullable Player player() {
            return pocket.getEntity() instanceof Player player ? player : null;
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return other instanceof Peripheral compass && compass.pocket == pocket;
        }
    }
}
