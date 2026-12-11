// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.config;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolDurability;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorRenderer;

/**
 * CC: Polyglot's global config.
 *
 * @see ConfigSpec The definition of our config values.
 */
public final class Config {
    public static int uploadMaxSize = 512 * 1024; // 512 KB
    public static boolean commandRequireCreative = true;

    /** Whether every computer writes a log for debugging (see {@code /ccpolyglot log}). */
    public static boolean logComputers = false;

    /**
     * Whether the detailed information of an item shows its components ({@code components}, {@code componentsOmitted}).
     */
    public static boolean itemComponents = true;

    public static boolean enableCommandBlock = false;
    public static int modemRange = 64;
    public static int modemHighAltitudeRange = 384;
    public static int modemRangeDuringStorm = 64;
    public static int modemHighAltitudeRangeDuringStorm = 384;
    public static int maxNotesPerTick = 8;
    public static MonitorRenderer monitorRenderer = MonitorRenderer.BEST;
    public static int monitorDistance = 65;
    public static long monitorBandwidth = 1_000_000;

    public static boolean turtlesNeedFuel = true;
    // Turtle power is measured in Forge Energy (FE); these are the FE storage capacities.
    public static int turtleEnergieLimit = 1_200_000;
    public static int advancedTurtleEnergieLimit = 6_000_000;
    // FE drained per movement, and the FE produced per tick of an item's burn time when refuelling
    // (FE = burnTime * factor). Independent: coal (1600 burn) -> 1600 * 30 = 48,000 FE, which at
    // 600 FE/move buys 80 moves.
    public static int turtleEnergyPerMovement = 600;
    public static int turtleFuelToEnergyFactor = 30;
    // Server caps (FE/t) on a turtle's passive charge and discharge, regardless of the per-side rate a script
    // requests. Default unlimited; lower to throttle how fast turtles draw from / feed energy networks.
    public static int turtleMaxChargeRate = Integer.MAX_VALUE;
    public static int turtleMaxDischargeRate = Integer.MAX_VALUE;
    public static boolean turtlesCanPush = true;
    // Default for tool upgrades whose definition does not set consumeDurability itself.
    public static TurtleToolDurability turtleToolDurability = TurtleToolDurability.WHEN_ENCHANTED;

    /** How fast turtles dig, in percent of their normal speed (4/3 of a player's); 0 digs at once. */
    public static int turtleDigSpeed = 100;

    /** Up to how much energy (FE) a turtle charges an equipped energy tool from its own; 0 never charges. */
    public static int turtleToolCharge = 10_000;

    public static final int DEFAULT_COMPUTER_TERM_WIDTH = 51;
    public static final int DEFAULT_COMPUTER_TERM_HEIGHT = 19;

    public static final int TURTLE_TERM_WIDTH = 39;
    public static final int TURTLE_TERM_HEIGHT = 13;

    public static final int DEFAULT_POCKET_TERM_WIDTH = 26;
    public static final int DEFAULT_POCKET_TERM_HEIGHT = 20;

    public static int monitorWidth = 8;
    public static int monitorHeight = 6;

    public static int uploadNagDelay = 5;
    public static MacOptionAsAlt macosOptionAsAlt = MacOptionAsAlt.NONE;

    private Config() {
    }
}
