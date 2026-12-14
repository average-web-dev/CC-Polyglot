// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.config.Config;

/**
 * The energy limits of a kind of turtle, from the server config: what it holds and how fast it is charged and
 * discharged, placed or as an item.
 */
public final class TurtleEnergyLimits {
    private TurtleEnergyLimits() {
    }

    /**
     * The energy a turtle of this kind holds at most.
     *
     * @param family The kind of turtle.
     * @return Its capacity in FE.
     */
    public static int capacity(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? Config.advancedTurtleEnergyCapacity : Config.turtleEnergyCapacity;
    }

    /**
     * The energy a burning item gives a turtle of this kind per tick.
     *
     * @param family The kind of turtle.
     * @return The rate in FE/t.
     */
    public static int burnRate(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? Config.advancedTurtleBurnRate : Config.turtleBurnRate;
    }

    /**
     * The most energy a turtle of this kind takes in a tick, or in one call of a script.
     *
     * @param family The kind of turtle.
     * @return The rate in FE/t.
     */
    public static int maxChargeRate(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? Config.advancedTurtleMaxChargeRate : Config.turtleMaxChargeRate;
    }

    /**
     * The most energy a turtle of this kind gives out in a tick, or in one call of a script.
     *
     * @param family The kind of turtle.
     * @return The rate in FE/t.
     */
    public static int maxDischargeRate(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? Config.advancedTurtleMaxDischargeRate : Config.turtleMaxDischargeRate;
    }
}
