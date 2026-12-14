// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.AbstractPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A charger on a pocket computer: it charges the items of the player carrying the pocket computer from the energy item
 * equipped in its other slot ({@link PocketChargerPeripheral}).
 * <p>
 * TODO(#97): own charger item. Its item is a lightning rod until then.
 */
public final class PocketCharger extends AbstractPocketUpgrade {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.charger.adjective";

    public PocketCharger(ItemStack item) {
        super(ADJECTIVE, item);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(IPocketAccess access) {
        return new PocketChargerPeripheral(access);
    }

    @Override
    public void update(IPocketAccess access, @Nullable IPeripheral peripheral) {
        if (peripheral instanceof PocketChargerPeripheral charger) charger.update();
    }

    @Override
    public UpgradeType<PocketCharger> getType() {
        return ModRegistry.PocketUpgradeTypes.CHARGER.get();
    }
}
