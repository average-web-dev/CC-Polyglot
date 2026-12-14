// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.AbstractPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The player upgrade (#104 P5): it lets the pocket computer reach further into the player carrying it, through the
 * {@code player} module ({@link PlayerAccess}). It has no device of its own.
 * <p>
 * TODO(#97): own item. Its item is an armour stand until then.
 */
public final class PocketPlayerUpgrade extends AbstractPocketUpgrade {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.player.adjective";

    public PocketPlayerUpgrade(ItemStack item) {
        super(ADJECTIVE, item);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(IPocketAccess access) {
        return null;
    }

    @Override
    public UpgradeType<PocketPlayerUpgrade> getType() {
        return ModRegistry.PocketUpgradeTypes.PLAYER.get();
    }
}
