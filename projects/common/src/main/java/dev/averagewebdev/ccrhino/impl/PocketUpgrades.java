// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import dev.averagewebdev.ccrhino.api.pocket.IPocketUpgrade;

public final class PocketUpgrades {
    private static final UpgradeManager<IPocketUpgrade> registry = new UpgradeManager<>(
        IPocketUpgrade.typeRegistry(), IPocketUpgrade.REGISTRY, IPocketUpgrade::getType
    );

    private PocketUpgrades() {
    }

    public static UpgradeManager<IPocketUpgrade> instance() {
        return registry;
    }
}
