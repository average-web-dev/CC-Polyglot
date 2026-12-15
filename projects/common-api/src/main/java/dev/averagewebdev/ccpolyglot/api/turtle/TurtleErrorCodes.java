// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.turtle;

/**
 * The codes of turtle actions that failed in the world (D9), for {@link TurtleCommandResult#failure(String, String)}.
 * A script gets an error with the code and the command's message; the codes group CC's messages.
 */
public final class TurtleErrorCodes {
    /** Something is in the way: "Movement obstructed", "Movement failed", a block where one is placed. */
    public static final String OBSTRUCTED = "ERR_TURTLE_OBSTRUCTED";
    /** The turtle has no fuel to move. */
    public static final String NO_FUEL = "ERR_TURTLE_NO_FUEL";
    /** The turtle would leave the world, the loaded world or the world border. */
    public static final String WORLD_LIMIT = "ERR_TURTLE_WORLD_LIMIT";
    /** The block or area is protected. */
    public static final String PROTECTED = "ERR_TURTLE_PROTECTED";
    /** The block cannot be broken (bedrock). */
    public static final String UNBREAKABLE = "ERR_TURTLE_UNBREAKABLE";
    /** The item in the hand cannot do the action (a block it does not harvest), or it cannot be used. */
    public static final String TOOL = "ERR_TURTLE_TOOL";
    /** No room for the items or fluid. */
    public static final String NO_SPACE = "ERR_TURTLE_NO_SPACE";
    /** No recipe matches the items. */
    public static final String NO_RECIPE = "ERR_TURTLE_NO_RECIPE";
    /** Nothing to burn, or the items are not fuel. */
    public static final String NOT_FUEL = "ERR_TURTLE_NOT_FUEL";
    /** The item is no module, or no item is selected to plug in. */
    public static final String NOT_MODULE = "ERR_TURTLE_NOT_MODULE";
    /** An upgrade cannot be taken out while the module slots it adds hold modules, or the hands or crafting grid it brings hold items. */
    public static final String SLOTS_IN_USE = "ERR_TURTLE_SLOTS_IN_USE";
    /** The turtle has no hands: it needs the mechanical hand upgrade. */
    public static final String NO_HANDS = "ERR_TURTLE_NO_HANDS";
    /** A hand cannot hold the item: it would have to aim (a bow, a crossbow, a trident), or it is in the item tag {@code cc_polyglot:turtle_hand_cannot_hold}. */
    public static final String CANNOT_HOLD = "ERR_TURTLE_CANNOT_HOLD";
    /** The turtle has no crafting grid: it needs the crafting upgrade. */
    public static final String NO_CRAFTING = "ERR_TURTLE_NO_CRAFTING";
    /** An action over several ticks stopped: the turtle moved, the block or the item changed. */
    public static final String INTERRUPTED = "ERR_TURTLE_INTERRUPTED";
    /** The turtle's command queue is full. */
    public static final String BUSY = "ERR_TURTLE_BUSY";

    private TurtleErrorCodes() {
    }
}
