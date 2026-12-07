// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.peripheral.modem.wireless;

import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.network.PacketNetwork;
import dev.averagewebdev.ccrhino.core.util.Nullability;
import dev.averagewebdev.ccrhino.shared.config.Config;
import dev.averagewebdev.ccrhino.shared.peripheral.modem.ModemPeripheral;
import dev.averagewebdev.ccrhino.shared.peripheral.modem.ModemState;

public abstract class WirelessModemPeripheral extends ModemPeripheral {
    public static final String NORMAL_ADJECTIVE = "upgrade.computercraft.wireless_modem_normal.adjective";
    public static final String ADVANCED_ADJECTIVE = "upgrade.computercraft.wireless_modem_advanced.adjective";

    private final boolean advanced;

    public WirelessModemPeripheral(ModemState state, boolean advanced) {
        super(state);
        this.advanced = advanced;
    }

    @Override
    public boolean isInterdimensional() {
        return advanced;
    }

    @Override
    public double getRange() {
        if (advanced) {
            return Integer.MAX_VALUE;
        } else {
            var world = getLevel();
            if (world != null) {
                var position = getPosition();
                double minRange = Config.modemRange;
                double maxRange = Config.modemHighAltitudeRange;
                if (world.isRaining() && world.isThundering()) {
                    minRange = Config.modemRangeDuringStorm;
                    maxRange = Config.modemHighAltitudeRangeDuringStorm;
                }
                if (position.y > 96.0 && maxRange > minRange) {
                    return minRange + (position.y - 96.0) * ((maxRange - minRange) / ((world.getMaxBuildHeight() - 1) - 96.0));
                }
                return minRange;
            }
            return 0.0;
        }
    }

    @Override
    protected PacketNetwork getNetwork() {
        return CCRhinoAPI.getWirelessNetwork(Nullability.assertNonNull(getLevel().getServer()));
    }
}
