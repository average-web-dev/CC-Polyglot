// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl.client;

import com.google.auto.service.AutoService;
import dev.averagewebdev.ccrhino.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.client.turtle.TurtleUpgradeModellers;

@AutoService(FabricCCRhinoAPIClientService.class)
public final class FabricCCRhinoAPIClientImpl implements FabricCCRhinoAPIClientService {
    @Override
    public <T extends ITurtleUpgrade> void registerTurtleUpgradeModeller(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller) {
        TurtleUpgradeModellers.register(type, modeller);
    }
}
