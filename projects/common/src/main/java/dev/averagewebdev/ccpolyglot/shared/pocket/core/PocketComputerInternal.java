// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.pocket.PocketComputer;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import org.jspecify.annotations.Nullable;

/**
 * An internal version of {@link PocketComputer}.
 * <p>
 * This exposes additional functionality we don't want in the public API, but where we don't want access to the full
 * {@link PocketBrain} interface.
 */
public interface PocketComputerInternal extends PocketComputer {
    @Nullable
    UpgradeData<IPocketUpgrade> getUpgrade(PocketSide side);

    void setUpgrade(PocketSide side, @Nullable UpgradeData<IPocketUpgrade> upgrade);

    /**
     * The access an upgrade on one side gets.
     *
     * @param side The side.
     * @return The upgrade access of this side.
     */
    IPocketAccess getAccess(PocketSide side);
}
