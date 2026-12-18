// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.config;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolDurability;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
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
    // Turtle power is measured in Forge Energy (FE). The defaults (#118) put a turtle next to other mods' machines: the
    // normal turtle holds an AE2 energy cell (400,000 FE), the advanced one a Flux Storage or Create C&A accumulator
    // (2,000,000 FE). A move costs 20 FE, so the turtles keep CC: Tweaked's 20,000 / 100,000 moves.
    public static int turtleEnergyCapacity = 400_000;
    public static int advancedTurtleEnergyCapacity = 2_000_000;
    // The netherite turtle's defaults are provisional (#97 P3): to be reviewed before the first release.
    public static int netheriteTurtleEnergyCapacity = 10_000_000;
    public static int turtleEnergyPerMove = 20;
    public static int advancedTurtleEnergyPerMove = 20;
    public static int netheriteTurtleEnergyPerMove = 20;
    // How long a move, a turn and any other action (a swing, a wait) takes, in ticks (#97: the base values of the
    // move_ticks / turn_ticks / action_ticks attributes, which upgrades change). Equal on both tiers for now.
    public static int turtleMoveTicks = 8;
    public static int advancedTurtleMoveTicks = 8;
    public static int netheriteTurtleMoveTicks = 8;
    public static int turtleTurnTicks = 8;
    public static int advancedTurtleTurnTicks = 8;
    public static int netheriteTurtleTurnTicks = 8;
    public static int turtleActionTicks = 8;
    public static int advancedTurtleActionTicks = 8;
    public static int netheriteTurtleActionTicks = 8;
    // Burning fuel in the turtle is the emergency generator for the road: a third of what a generator makes of it
    // (Thermal's Stirling Dynamo: 24,000 FE per coal), so coal (1600 burn ticks * 5) gives 8,000 FE = 400 moves.
    public static int turtleFuelToEnergyFactor = 5;
    // Fuel burns in the turtle's burner over time, not at once: 10x a furnace's speed for a normal turtle, 20x for an
    // advanced one (coal in 160 / 80 ticks). Burning without pause, a turtle is as fast as a Stirling Dynamo
    // (40-80 FE/t) at a third of its yield.
    public static int turtleBurnRate = 50;
    public static int advancedTurtleBurnRate = 100;
    public static int netheriteTurtleBurnRate = 200;
    // Server caps (FE/t) per kind of turtle on its own store's charge and discharge: from and to its neighbours, each
    // absorbEnergy / transferEnergy call and the turtle as an item (in a charger); equipped batteries add their rates
    // (#133). Both kinds fill in about 10 seconds: 2,000 FE/t (a Mekanism energy cube's or an
    // AE2 energy acceptor's rate) for a normal turtle, 10,000 FE/t for an advanced one.
    public static int turtleMaxChargeRate = 2_000;
    public static int turtleMaxDischargeRate = 2_000;
    public static int advancedTurtleMaxChargeRate = 10_000;
    public static int netheriteTurtleMaxChargeRate = 50_000;
    public static int advancedTurtleMaxDischargeRate = 10_000;
    public static int netheriteTurtleMaxDischargeRate = 50_000;
    // The per-side rates a new turtle starts with (scripts change them with setChargeRate / setDischargeRate):
    // charging as fast as the cap allows, discharging off.
    public static int turtleDefaultChargeRate = Integer.MAX_VALUE;
    public static int turtleDefaultDischargeRate = 0;
    // Fluids (mB/t) between an equipped tank and the blocks around the turtle: caps, and the per-side rates a tank
    // starts with when it is equipped (taking in as fast as the cap allows, giving out nothing).
    public static int turtleMaxFluidFillRate = 1_000;
    public static int turtleMaxFluidDrainRate = 1_000;
    public static int turtleDefaultFluidFillRate = Integer.MAX_VALUE;
    public static int turtleDefaultFluidDrainRate = 0;
    public static boolean turtlesCanPush = true;
    // Default for tool upgrades whose definition does not set consumeDurability itself.
    public static TurtleToolDurability turtleToolDurability = TurtleToolDurability.WHEN_ENCHANTED;

    /** How fast turtles dig, in percent of their normal speed (4/3 of a player's); 0 digs at once. */
    public static int turtleDigSpeed = 100;

    /** Up to how much energy (FE) a turtle charges an equipped energy tool from its own; 0 never charges. */
    public static int turtleToolCharge = 10_000;

    public static PlayerAccessLevel pocketPlayerAccess = PlayerAccessLevel.FULL;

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
