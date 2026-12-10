// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;

public final class TurtleUpgrades {
    private static final UpgradeManager<ITurtleUpgrade> registry = new UpgradeManager<>(
        ITurtleUpgrade.typeRegistry(), ITurtleUpgrade.REGISTRY, ITurtleUpgrade::getType, new LegacyTurtleUpgrades()
    );

    private TurtleUpgrades() {
    }

    public static UpgradeManager<ITurtleUpgrade> instance() {
        return registry;
    }
}
