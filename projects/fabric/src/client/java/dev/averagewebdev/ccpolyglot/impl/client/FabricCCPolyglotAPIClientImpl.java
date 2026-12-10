// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.client;

import com.google.auto.service.AutoService;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleUpgradeModellers;

@AutoService(FabricCCPolyglotAPIClientService.class)
public final class FabricCCPolyglotAPIClientImpl implements FabricCCPolyglotAPIClientService {
    @Override
    public <T extends ITurtleUpgrade> void registerTurtleUpgradeModeller(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller) {
        TurtleUpgradeModellers.register(type, modeller);
    }
}
