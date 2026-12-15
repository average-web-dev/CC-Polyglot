// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails.BlockDetail;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails.EntityDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.BurnerMode;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModuleCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.*;
import dev.averagewebdev.ccpolyglot.shared.turtle.crafting.TurtleGridCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandAction;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandEquipCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCompass;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Optional;

/**
 * Turtles are a robotic device, which can break and place blocks, attack mobs, and move about the world. They have
 * an internal inventory, allowing them to store blocks they have broken or would like to place: 9 slots on a normal
 * turtle, 16 on an advanced one ({@link #getInventorySize}). A slot past the inventory's end fails as an argument out
 * of range, naming the turtle's real range.
 * <p>
 * ## Movement
 * Turtles are capable of moving through the world. As turtles are blocks themselves, they are confined to Minecraft's
 * grid, moving a single block at a time.
 * <p>
 * [`turtle.forward`] and [`turtle.back`] move the turtle in the direction it is facing, while [`turtle.up`] and
 * [`turtle.down`] move it up and down (as one might expect!). In order to move left or right, you first need
 * to turn the turtle using [`turtle.turnLeft`]/[`turtle.turnRight`] and then move forward or backwards.
 * <p>
 * > [!INFO]
 * > The name "turtle" comes from [Turtle graphics], which originated from the Logo programming language. Here you'd
 * > move a turtle with various commands like "move 10" and "turn left", much like CC: Polyglot's turtles!
 * <p>
 * Moving a turtle (though not turning it) consumes *energy*. If a turtle does not have any [energy][`turtle.getEnergy`],
 * it won't move, and the movement functions throw an error with the code {@code ERR_TURTLE_NO_FUEL}. If your turtle
 * isn't going anywhere, the first thing to check is its energy. Fuel burns in the turtle's *burner*
 * ([`turtle.fillBurner`], [`turtle.burn`]): its energy comes in over time.
 * <p>
 * > [Handling errors][!TIP]
 * > Turtle actions have three outcomes. When there is *nothing to do*, they return a value: {@code false} from
 * > {@code dig} when there is no block, {@code 0} from {@code suck} when there are no items, {@code null} from
 * > {@code inspect} when there is no block. When an action *fails in the world*, it throws an {@code Error} whose
 * > {@code code} says why (the message is CC's): {@code ERR_TURTLE_OBSTRUCTED}, {@code ERR_TURTLE_NO_FUEL},
 * > {@code ERR_TURTLE_WORLD_LIMIT}, {@code ERR_TURTLE_PROTECTED}, {@code ERR_TURTLE_UNBREAKABLE}, {@code ERR_TURTLE_TOOL},
 * > {@code ERR_TURTLE_NO_SPACE}, {@code ERR_TURTLE_NO_RECIPE}, {@code ERR_TURTLE_NO_CRAFTING}, {@code ERR_TURTLE_NOT_FUEL},
 * > {@code ERR_TURTLE_NOT_MODULE}, {@code ERR_TURTLE_INTERRUPTED} or {@code ERR_TURTLE_BUSY}. The promise forms reject
 * > with the same error. A program that does not catch it stops there, which is usually right; catch the codes it can
 * > handle (a mob in the way: {@code ERR_TURTLE_OBSTRUCTED}).
 * <p>
 * ## Modules
 * A turtle has module slots (two, more with upgrades), numbered from 0. A module is a device the turtle plugs in
 * itself: a [speaker][`speaker`], a [compass][`compass`], an Ender or Wireless [modem][`modem`], or an item that holds
 * items, fluids or energy (a shulker box, a tank, a battery). Plug one in with [`turtle.equipModule`]
 * or by crafting a turtle with it, take it out with [`turtle.unequipModule`]. Its device is on no side: wrap it by its
 * name ([`turtle.getModules`]). `"left"` and `"right"` are always the blocks beside the turtle. A compass or a wireless
 * modem also tells the turtle which way it faces ([`turtle.getFacing`]).
 * <p>
 * ## Crafting
 * The crafting upgrade (a crafting table in an upgrade slot) gives the turtle a 3 × 3 crafting grid of its own
 * ([`turtle.hasCrafting`]): move items in with [`turtle.toGrid`], out with [`turtle.fromGrid`] or [`turtle.clearGrid`],
 * and craft with [`turtle.craft`].
 * <p>
 * ## Recipes
 * <div class="recipe-container">
 *  <mc-recipe recipe="cc_polyglot:turtle_normal"></mc-recipe>
 *  <mc-recipe recipe="cc_polyglot:turtle_advanced"></mc-recipe>
 * </div>
 * <p>
 * [Turtle Graphics]: https://en.wikipedia.org/wiki/Turtle_graphics "Turtle graphics"
 * [datapacks]: https://datapacks.madefor.cc ""
 *
 * @cc.module internal/turtle
 * @cc.since 1.3
 */
public class TurtleAPI implements IComputerAPI {
    private final MetricsObserver metrics;
    private final TurtleAccessInternal turtle;

    private static final int SLOTS = CarrierTier.MAX_INVENTORY_SIZE;

    public TurtleAPI(MetricsObserver metrics, TurtleAccessInternal turtle) {
        this.metrics = metrics;
        this.turtle = turtle;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/turtle" };
    }

    private MethodResult trackCommand(TurtleCommand command) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return turtle.executeCommand(command);
    }

    /** detect/compare/compareTo: success = yes, failure = no — the boolean IS the result. */
    private static boolean toBool(TurtleCommandResult r) {
        return r.isSuccess();
    }

    /** A command run directly (not queued) as its outcome; a failure throws. */
    @SuppressWarnings("unchecked")
    private static <T> Outcome<T> toOutcome(TurtleCommandResult r) throws ScriptException {
        if (r.isFailure()) throw TurtleBrain.toError(r).exception();
        return (Outcome<T>) TurtleBrain.toOutcome(r);
    }

    /**
     * Move the turtle forward one block.
     *
     * @return {@code true} once the turtle moved.
     * @throws ScriptException With code {@code ERR_TURTLE_OBSTRUCTED}, {@code ERR_TURTLE_NO_FUEL}, {@code ERR_TURTLE_WORLD_LIMIT}
     *                         or {@code ERR_TURTLE_PROTECTED} if the turtle cannot move there.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult forward() throws ScriptException {
        return trackCommand(new TurtleMoveCommand(MoveDirection.FORWARD));
    }

    /**
     * Move the turtle backwards one block.
     *
     * @return {@code true} once the turtle moved.
     * @throws ScriptException With code {@code ERR_TURTLE_OBSTRUCTED}, {@code ERR_TURTLE_NO_FUEL}, {@code ERR_TURTLE_WORLD_LIMIT}
     *                         or {@code ERR_TURTLE_PROTECTED} if the turtle cannot move there.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult back() throws ScriptException {
        return trackCommand(new TurtleMoveCommand(MoveDirection.BACK));
    }

    /**
     * Move the turtle up one block.
     *
     * @return {@code true} once the turtle moved.
     * @throws ScriptException With code {@code ERR_TURTLE_OBSTRUCTED}, {@code ERR_TURTLE_NO_FUEL}, {@code ERR_TURTLE_WORLD_LIMIT}
     *                         or {@code ERR_TURTLE_PROTECTED} if the turtle cannot move there.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult up() throws ScriptException {
        return trackCommand(new TurtleMoveCommand(MoveDirection.UP));
    }

    /**
     * Move the turtle down one block.
     *
     * @return {@code true} once the turtle moved.
     * @throws ScriptException With code {@code ERR_TURTLE_OBSTRUCTED}, {@code ERR_TURTLE_NO_FUEL}, {@code ERR_TURTLE_WORLD_LIMIT}
     *                         or {@code ERR_TURTLE_PROTECTED} if the turtle cannot move there.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult down() throws ScriptException {
        return trackCommand(new TurtleMoveCommand(MoveDirection.DOWN));
    }

    /**
     * Rotate the turtle 90 degrees to the left.
     *
     * @return {@code true} once the turtle turned.
     * @throws ScriptException If the turtle's command queue is full ({@code ERR_TURTLE_BUSY}).
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult turnLeft() throws ScriptException {
        return trackCommand(new TurtleTurnCommand(TurnDirection.LEFT));
    }

    /**
     * Rotate the turtle 90 degrees to the right.
     *
     * @return {@code true} once the turtle turned.
     * @throws ScriptException If the turtle's command queue is full ({@code ERR_TURTLE_BUSY}).
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult turnRight() throws ScriptException {
        return trackCommand(new TurtleTurnCommand(TurnDirection.RIGHT));
    }

    /**
     * The direction the turtle faces in the world: north, south, east or west, as a vector ({@code { x: 0, y: 0, z: -1 }}
     * is north). GPS tells a turtle where it is, this which way it looks; {@code Vector.from(turtle.getFacing())} makes
     * it a {@code geometry} Vector.
     * <p>
     * The turtle needs a compass or a wireless modem (which has a compass needle inside) as a module to know this.
     *
     * @return The direction the turtle faces.
     * @throws ScriptException With code {@code ERR_NO_COMPASS} if neither a compass nor a wireless modem is a module.
     */
    @ScriptFunction(mainThread = true)
    public final DirectionVector getFacing() throws ScriptException {
        if (!hasCompass()) throw CompassPeripheral.noCompass("turtle");
        return CompassPeripheral.toVector(turtle.getDirection());
    }

    private boolean hasCompass() {
        var modules = turtle.getModules();
        for (var slot = 0; slot < modules.size(); slot++) {
            var module = modules.get(slot);
            if (module != null && (module.upgrade() instanceof TurtleCompass || module.upgrade() instanceof TurtleModem)) return true;
        }
        return false;
    }

    /**
     * Options for {@link #dig}, {@link #digUp} and {@link #digDown}.
     *
     * @param force Break whatever a player could break by hand, as a player does, even with an item that does not
     *              harvest the block (its drops are then lost, as for a player). Defaults to {@code false}.
     * @cc-r.interface
     * @cc-r.options
     */
    public record DigOptions(@Nullable Boolean force) {
    }

    private MethodResult dig(InteractDirection direction, Optional<TurtleSide> hand, Optional<DigOptions> options) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        var force = options.map(DigOptions::force).orElse(null);
        return trackCommand(HandCommand.dig(direction, hand.orElse(null), new HandAction.Options(false, null, force != null && force, null, null)));
    }

    /**
     * Break the block in front of the turtle with the item in a hand, as a player's left click does.
     * <p>
     * The item breaks only a block it harvests (dirt with an empty hand, stone with a pickaxe), and it acts as in a
     * player's hand: enchantments apply (Fortune, Silk Touch, Mending), it wears as the server's
     * {@code tool_durability} says, and an item that holds energy is charged from the turtle. With {@code force} it
     * breaks any block a player could break by hand, without the drops when the item does not harvest it.
     * <p>
     * Breaking takes time, as for a player with the same item, and a turtle digs 4/3 as fast (in 3/4 of a player's
     * time): a diamond pickaxe breaks stone in 5 ticks, deepslate in 9 and obsidian in 141. Efficiency makes it
     * faster. Players see the block crack meanwhile. The call returns once the block is broken; it fails when the
     * block or the hand's item changes in between. A server may change the pace with {@code dig_speed}.
     * <p>
     * Without a hand given, the right hand digs, or the left when only the left's item harvests the block.
     *
     * @param hand    The hand to dig with, {@code "left"} or {@code "right"}.
     * @param options Whether to break by force (see {@link DigOptions}).
     * @return {@code true} if a block was broken, {@code false} if there is none (or only a fluid).
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS}, {@code ERR_TURTLE_TOOL} (the item does not
     *                         harvest the block), {@code ERR_TURTLE_UNBREAKABLE}, {@code ERR_TURTLE_PROTECTED} or
     *                         {@code ERR_TURTLE_INTERRUPTED} (the turtle moved, or the block or the item changed while
     *                         breaking it).
     * @cc-r.return boolean
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult dig(Optional<TurtleSide> hand, Optional<DigOptions> options) throws ScriptException {
        return dig(InteractDirection.FORWARD, hand, options);
    }

    /**
     * Attempt to break the block above the turtle. See {@link #dig} for full details.
     *
     * @param hand    The hand to dig with, {@code "left"} or {@code "right"}.
     * @param options Whether to break by force (see {@link DigOptions}).
     * @return {@code true} if a block was broken, {@code false} if there is none (or only a fluid).
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS}, {@code ERR_TURTLE_TOOL} (the item does not
     *                         harvest the block), {@code ERR_TURTLE_UNBREAKABLE}, {@code ERR_TURTLE_PROTECTED} or
     *                         {@code ERR_TURTLE_INTERRUPTED} (the turtle moved, or the block or the item changed while
     *                         breaking it).
     * @cc-r.return boolean
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult digUp(Optional<TurtleSide> hand, Optional<DigOptions> options) throws ScriptException {
        return dig(InteractDirection.UP, hand, options);
    }

    /**
     * Attempt to break the block below the turtle. See {@link #dig} for full details.
     *
     * @param hand    The hand to dig with, {@code "left"} or {@code "right"}.
     * @param options Whether to break by force (see {@link DigOptions}).
     * @return {@code true} if a block was broken, {@code false} if there is none (or only a fluid).
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS}, {@code ERR_TURTLE_TOOL} (the item does not
     *                         harvest the block), {@code ERR_TURTLE_UNBREAKABLE}, {@code ERR_TURTLE_PROTECTED} or
     *                         {@code ERR_TURTLE_INTERRUPTED} (the turtle moved, or the block or the item changed while
     *                         breaking it).
     * @cc-r.return boolean
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult digDown(Optional<TurtleSide> hand, Optional<DigOptions> options) throws ScriptException {
        return dig(InteractDirection.DOWN, hand, options);
    }

    /**
     * Options for {@link #use}, {@link #useUp} and {@link #useDown}.
     *
     * @param sneak Click while sneaking: the block's own interaction is skipped, so the item is used on it instead
     *              (place a block against a chest rather than open it). Defaults to {@code false}.
     * @param ticks How long to hold the item in use, from 1 to 200 ticks. Defaults to what the item needs: a brush
     *              brushes until the block is done, a shield, spyglass or goat horn is held for 1 tick, anything else
     *              for its use time. The call returns when the turtle lets go.
     * @param text  When the use places a sign, write this on its front, as a player would: lines split at {@code \n},
     *              at most four of 15 characters; one or two lines are centred.
     * @param look  Use the item as if the turtle looked this way, like a player looking in that direction: any vector
     *              but the zero vector (e.g. {@code Vector.EAST}, or {@code { x: 1, y: 0, z: -1 }} for north-east). The
     *              block decides what that means, as for a player: a furnace faces back at the turtle, stairs face
     *              away, a standing sign turns in 16 steps. The block clicked stays the one in front (or above,
     *              below). Defaults to where the turtle looks (forwards, or up / down).
     * @cc-r.interface
     * @cc-r.options
     */
    public record UseOptions(
        @Nullable Boolean sneak, @IntegerValued @Range(min = 1, max = HandAction.MAX_USE_TICKS) @Nullable Integer ticks,
        @Nullable String text, @Nullable DirectionVector look
    ) {
    }

    private MethodResult use(InteractDirection direction, Optional<TurtleSide> hand, Optional<UseOptions> options) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        var sneak = options.map(UseOptions::sneak).orElse(null);
        var ticks = options.map(UseOptions::ticks).orElse(null);
        var text = options.map(UseOptions::text).orElse(null);
        var look = options.map(UseOptions::look).orElse(null);
        Vec3 lookVector = null;
        if (look != null) {
            lookVector = new Vec3(look.x(), look.y(), look.z());
            if (!Double.isFinite(lookVector.lengthSqr()) || lookVector.lengthSqr() == 0) {
                throw new ScriptException("look must be a finite, non-zero vector");
            }
        }
        var handOptions = new HandAction.Options(sneak != null && sneak, ticks, false, text, lookVector);
        return trackCommand(HandCommand.use(direction, hand.orElse(null), handOptions));
    }

    /**
     * Right-click in front of the turtle with the item in a hand, as a player does.
     * <p>
     * The item is used on an entity in front first (shear a sheep, milk a cow, put a saddle on a pig), then on the
     * block in front, or the one behind it when the space in front is empty (place a block, press a button, flip a
     * lever, open a door, fill a bucket, till dirt with a hoe, strip a log with an axe, brush a suspicious block), then
     * in the air. An empty hand uses the block itself. Where a player could not place (an empty space in front with
     * nothing behind it), a turtle places against the block below that space, or against itself (a bridge over a
     * gap). The other hand's item is held in the offhand meanwhile, as for a player. What the item leaves (an empty bucket, a filled one) stays in the hand, else goes into the inventory.
     * An item used over time (a brush, a shield) is held over real ticks. Food and drink are refused, beds and respawn
     * anchors are not used, and a block that opens a screen does nothing.
     * <p>
     * Without a hand given, the right hand's item is used, and the left's when the right did nothing.
     *
     * @param hand    The hand to use, {@code "left"} or {@code "right"}.
     * @param options Sneaking, how long to hold the item in use, a sign's text and where to look (see
     *                {@link UseOptions}).
     * @return {@code true} if something was used, {@code false} if there was nothing to use or nothing happened.
     * @throws ScriptException If {@code look} is the zero vector; with code {@code ERR_TURTLE_NO_HANDS},
     *                         {@code ERR_TURTLE_TOOL} (food or drink) or {@code ERR_TURTLE_PROTECTED}.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult use(Optional<TurtleSide> hand, Optional<UseOptions> options) throws ScriptException {
        return use(InteractDirection.FORWARD, hand, options);
    }

    /**
     * Right-click the block above the turtle. See {@link #use} for full details.
     *
     * @param hand    The hand to use, {@code "left"} or {@code "right"}.
     * @param options Sneaking, how long to hold the item in use, a sign's text and where to look (see
     *                {@link UseOptions}).
     * @return {@code true} if something was used, {@code false} if there was nothing to use or nothing happened.
     * @throws ScriptException If {@code look} is the zero vector; with code {@code ERR_TURTLE_NO_HANDS},
     *                         {@code ERR_TURTLE_TOOL} (food or drink) or {@code ERR_TURTLE_PROTECTED}.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult useUp(Optional<TurtleSide> hand, Optional<UseOptions> options) throws ScriptException {
        return use(InteractDirection.UP, hand, options);
    }

    /**
     * Right-click the block below the turtle. See {@link #use} for full details.
     *
     * @param hand    The hand to use, {@code "left"} or {@code "right"}.
     * @param options Sneaking, how long to hold the item in use, a sign's text and where to look (see
     *                {@link UseOptions}).
     * @return {@code true} if something was used, {@code false} if there was nothing to use or nothing happened.
     * @throws ScriptException If {@code look} is the zero vector; with code {@code ERR_TURTLE_NO_HANDS},
     *                         {@code ERR_TURTLE_TOOL} (food or drink) or {@code ERR_TURTLE_PROTECTED}.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult useDown(Optional<TurtleSide> hand, Optional<UseOptions> options) throws ScriptException {
        return use(InteractDirection.DOWN, hand, options);
    }

    /**
     * A direction in the world as a vector, as {@code geometry}'s {@code Vector} has it: east is +x, up +y, south +z
     * (north is -z).
     *
     * @param x East (+) or west (-).
     * @param y Up (+) or down (-).
     * @param z South (+) or north (-).
     * @cc-r.interface
     */
    public record DirectionVector(double x, double y, double z) {
    }

    /**
     * Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if
     * there is no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The number of items dropped, {@code 0} if the selected slot is empty.
     * @throws ScriptException If dropping an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the
     *                         inventory there is full.
     * @cc-r.return number
     * @cc.since 1.31
     * @see #select
     */
    @ScriptFunction
    public final MethodResult drop(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleDropCommand(InteractDirection.FORWARD, count.orElse(64)));
    }

    /**
     * Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is
     * no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The number of items dropped, {@code 0} if the selected slot is empty.
     * @throws ScriptException If dropping an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the
     *                         inventory there is full.
     * @cc-r.return number
     * @cc.since 1.4
     * @see #select
     */
    @ScriptFunction
    public final MethodResult dropUp(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleDropCommand(InteractDirection.UP, count.orElse(64)));
    }

    /**
     * Drop the currently selected stack into the inventory below the turtle, or as an item into the world if
     * there is no inventory.
     *
     * @param count The number of items to drop. If not given, the entire stack will be dropped.
     * @return The number of items dropped, {@code 0} if the selected slot is empty.
     * @throws ScriptException If dropping an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the
     *                         inventory there is full.
     * @cc-r.return number
     * @cc.since 1.4
     * @see #select
     */
    @ScriptFunction
    public final MethodResult dropDown(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleDropCommand(InteractDirection.DOWN, count.orElse(64)));
    }

    /**
     * Change the currently selected slot.
     * <p>
     * The selected slot is determines what slot actions like {@link #drop} or {@link #getItemCount} act on.
     *
     * @param slot The slot to select.
     * @see #getSelectedSlot
     */
    @ScriptFunction(mainThread = true)
    public final void select(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) int slot) throws ScriptException {
        turtle.setSelectedSlot(checkSlot(0, slot));
    }

    /**
     * The number of slots in the turtle's inventory: 9 on a normal turtle, 16 on an advanced one. Slots count from 0
     * to one less.
     *
     * @return The number of slots.
     */
    @ScriptFunction
    public final int getInventorySize() {
        return turtle.getInventory().getContainerSize();
    }

    /** A slot given by a script, checked against the inventory's real size (the declaration allows every tier's). */
    private int checkSlot(int argument, int slot) throws ScriptException {
        var size = turtle.getInventory().getContainerSize();
        if (slot >= size) throw ArgumentError.indexRange(ArgumentError.Position.of(argument, "slot"), 0, size - 1);
        return slot;
    }

    private int checkSlot(int argument, Optional<Integer> slot) throws ScriptException {
        return slot.isPresent() ? checkSlot(argument, slot.get()) : turtle.getSelectedSlot();
    }

    /**
     * Get the number of items in the given slot.
     *
     * @param slot The slot we wish to check. Defaults to the {@link #select selected slot}.
     * @return The number of items in this slot.
     */
    @ScriptFunction
    public final int getItemCount(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) Optional<Integer> slot) throws ScriptException {
        int actualSlot = checkSlot(0, slot);
        return turtle.getInventory().getItem(actualSlot).getCount();
    }

    /**
     * Get the remaining number of items which may be stored in this stack.
     * <p>
     * For instance, if a slot contains 13 blocks of dirt, it has room for another 51.
     *
     * @param slot The slot we wish to check. Defaults to the {@link #select selected slot}.
     * @return The space left in this slot.
     */
    @ScriptFunction
    public final int getItemSpace(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) Optional<Integer> slot) throws ScriptException {
        int actualSlot = checkSlot(0, slot);
        var stack = turtle.getInventory().getItem(actualSlot);
        return stack.isEmpty() ? 64 : Math.min(stack.getMaxStackSize(), 64) - stack.getCount();
    }

    /**
     * Check if there is a solid block in front of the turtle. In this case, solid refers to any non-air or liquid
     * block.
     *
     * @return The turtle command result.
     */
    @ScriptFunction(mainThread = true)
    public final boolean detect() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleDetectCommand(InteractDirection.FORWARD).execute(turtle));
    }

    /**
     * Check if there is a solid block above the turtle. In this case, solid refers to any non-air or liquid block.
     *
     * @return The turtle command result.
     */
    @ScriptFunction(mainThread = true)
    public final boolean detectUp() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleDetectCommand(InteractDirection.UP).execute(turtle));
    }

    /**
     * Check if there is a solid block below the turtle. In this case, solid refers to any non-air or liquid block.
     *
     * @return The turtle command result.
     */
    @ScriptFunction(mainThread = true)
    public final boolean detectDown() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleDetectCommand(InteractDirection.DOWN).execute(turtle));
    }

    /**
     * Check if the block in front of the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.since 1.31
     */
    @ScriptFunction(mainThread = true)
    public final boolean compare() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleCompareCommand(InteractDirection.FORWARD).execute(turtle));
    }

    /**
     * Check if the block above the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.since 1.31
     */
    @ScriptFunction(mainThread = true)
    public final boolean compareUp() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleCompareCommand(InteractDirection.UP).execute(turtle));
    }

    /**
     * Check if the block below the turtle is equal to the item in the currently selected slot.
     *
     * @return If the block and item are equal.
     * @cc.since 1.31
     */
    @ScriptFunction(mainThread = true)
    public final boolean compareDown() {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleCompareCommand(InteractDirection.DOWN).execute(turtle));
    }

    /**
     * Attack the entity in front of the turtle with the item in a hand, as a player's left click does: with the item's
     * attack damage and enchantments (Sharpness, Fire Aspect, Looting), and the item wears as the server's
     * {@code tool_durability} says. An empty hand punches.
     * <p>
     * Without a hand given, the right hand attacks, or the left when the right is empty and the left is not.
     *
     * @param hand The hand to attack with, {@code "left"} or {@code "right"}.
     * @return {@code true} if an entity was attacked, {@code false} if there is none.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands.
     * @cc-r.return boolean
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult attack(Optional<TurtleSide> hand) throws ScriptException {
        return trackCommand(HandCommand.attack(InteractDirection.FORWARD, hand.orElse(null)));
    }

    /**
     * Attack the entity above the turtle.
     *
     * @param hand The hand to attack with, {@code "left"} or {@code "right"}.
     * @return {@code true} if an entity was attacked, {@code false} if there is none.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands.
     * @cc-r.return boolean
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult attackUp(Optional<TurtleSide> hand) throws ScriptException {
        return trackCommand(HandCommand.attack(InteractDirection.UP, hand.orElse(null)));
    }

    /**
     * Attack the entity below the turtle.
     *
     * @param hand The hand to attack with, {@code "left"} or {@code "right"}.
     * @return {@code true} if an entity was attacked, {@code false} if there is none.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands.
     * @cc-r.return boolean
     * @cc.since 1.4
     * @cc.changed 1.6 Added optional side argument.
     */
    @ScriptFunction
    public final MethodResult attackDown(Optional<TurtleSide> hand) throws ScriptException {
        return trackCommand(HandCommand.attack(InteractDirection.DOWN, hand.orElse(null)));
    }

    /**
     * Suck an item from the inventory in front of the turtle, or from an item floating in the world.
     * <p>
     * This will pull items into the first acceptable slot, starting at the {@link #select currently selected} one.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The number of items taken, {@code 0} if there are none.
     * @throws ScriptException If given an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the turtle
     *                         has no room for them.
     * @cc-r.return number
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @ScriptFunction
    public final MethodResult suck(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.FORWARD, count.orElse(64)));
    }

    /**
     * Suck an item from the inventory above the turtle, or from an item floating in the world.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The number of items taken, {@code 0} if there are none.
     * @throws ScriptException If given an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the turtle
     *                         has no room for them.
     * @cc-r.return number
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @ScriptFunction
    public final MethodResult suckUp(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.UP, count.orElse(64)));
    }

    /**
     * Suck an item from the inventory below the turtle, or from an item floating in the world.
     *
     * @param count The number of items to suck. If not given, up to a stack of items will be picked up.
     * @return The number of items taken, {@code 0} if there are none.
     * @throws ScriptException If given an invalid number of items; with code {@code ERR_TURTLE_NO_SPACE} if the turtle
     *                         has no room for them.
     * @cc-r.return number
     * @cc.since 1.4
     * @cc.changed 1.6 Added an optional limit argument.
     */
    @ScriptFunction
    public final MethodResult suckDown(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(new TurtleSuckCommand(InteractDirection.DOWN, count.orElse(64)));
    }

    /**
     * Get the amount of energy (Forge Energy) this turtle currently holds.
     *
     * @return The stored energy.
     * @cc.since 1.4
     * @see #getEnergyCapacity()
     * @see #isEnergyNeeded()
     * @see #burn()
     */
    @ScriptFunction
    public final int getEnergy() {
        return turtle.getEnergyLevel();
    }

    /**
     * Determine whether this turtle consumes energy to move.
     * <p>
     * When this is {@code false} (the server's {@code need_fuel} option is off) only movement is free. The turtle still
     * stores energy and uses it for everything else: it burns fuel, charges its tools, and exchanges energy with
     * neighbouring blocks and equipped items ({@link #transferEnergy}, {@link #absorbEnergy}, the charge and discharge
     * rates), and energy which leaves the turtle is taken from what it stores. {@link #getEnergy()} is always a number.
     *
     * @return Whether this turtle needs energy to move.
     * @see #getEnergy()
     */
    @ScriptFunction
    public final boolean isEnergyNeeded() {
        return turtle.isEnergyNeeded();
    }

    /**
     * Light one item in the turtle's burner.
     * <p>
     * Moving consumes energy. The turtle's burner turns fuel (coal, lava buckets, other mods' fuels: what a furnace
     * burns) into energy: put fuel into it ({@link #fillBurner}, or a player in the turtle's screen) and light it.
     * Nothing burns by itself. The energy does not come at once but over time, at the turtle's burn rate (by default
     * 50 FE per tick for a normal turtle, 100 for an advanced one: a coal gives 8,000 FE in 160 or 80 ticks). The flame
     * pauses while the turtle is full. Meanwhile the turtle and the computer go on: wait for the
     * {@code turtle_burnt} event, or watch {@link #getEnergy()}.
     * <p>
     * What the item leaves (the empty bucket of a lava bucket) stays in the burner.
     *
     * @return The energy (FE) the item gives over its burn.
     * @throws ScriptException With code {@code ERR_TURTLE_BUSY} if a flame burns already or a tank feeds the burner;
     *                         {@code ERR_TURTLE_NOT_FUEL} if the burner is empty or holds no fuel.
     * @cc.usage Burn a coal from the selected slot and wait until its energy is in.
     * <pre>{@code
     * turtle.fillBurner(1);
     * turtle.burn();
     * system.once('turtle_burnt', () => console.log(`Energy: ${turtle.getEnergy()}`));
     * }</pre>
     * @cc.since 1.4
     * @see #getBurner()
     * @see #fillBurner(Optional)
     */
    @ScriptFunction(mainThread = true)
    public final long burn() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        try {
            var energy = turtle.getBurner().light();
            turtle.playAnimation(TurtleAnimation.SHORT_WAIT);
            return energy;
        } catch (TurtleBurner.BurnerException e) {
            throw e.toScript();
        }
    }

    /**
     * Move items from the selected slot into the turtle's burner. The burner takes fuel and items that hold energy
     * (batteries, see {@link #setBurnerMode}), one kind of item at a time.
     *
     * @param count The most items to move, all of the slot by default. {@code 0} only checks whether the burner
     *              takes them.
     * @return The number of items moved, {@code 0} if the selected slot is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NOT_FUEL} if the items are no fuel and hold no energy;
     *                         {@code ERR_TURTLE_NO_SPACE} if the burner holds another item or is full.
     * @cc.usage Check whether the selected item is fuel.
     * <pre>{@code
     * try {
     *     turtle.fillBurner(0);
     *     console.log('It burns');
     * } catch (e) {
     *     if (e.code !== 'ERR_TURTLE_NOT_FUEL') throw e;
     * }
     * }</pre>
     * @see #burn()
     * @see #emptyBurner(Optional)
     */
    @ScriptFunction(mainThread = true)
    public final int fillBurner(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        var slot = turtle.getSelectedSlot();
        var stack = turtle.getInventory().getItem(slot).copy();
        try {
            var moved = turtle.getBurner().fill(stack, count.orElse(64));
            if (moved > 0) {
                turtle.getInventory().setItem(slot, stack);
                turtle.getInventory().setChanged();
            }
            return moved;
        } catch (TurtleBurner.BurnerException e) {
            throw e.toScript();
        }
    }

    /**
     * Move items from the turtle's burner into the selected slot: an empty bucket that a lava bucket left, a charged
     * battery, fuel that is not needed.
     *
     * @param count The most items to move, all of them by default.
     * @return The number of items moved, {@code 0} if the burner is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_SPACE} if the selected slot holds another item or is full.
     * @see #fillBurner(Optional)
     */
    @ScriptFunction(mainThread = true)
    public final int emptyBurner(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        var burner = turtle.getBurner();
        var item = burner.getItem();
        if (item.isEmpty()) return 0;

        var slot = turtle.getSelectedSlot();
        var inventory = turtle.getInventory();
        var into = inventory.getItem(slot);
        int room;
        if (into.isEmpty()) {
            room = item.getMaxStackSize();
        } else if (ItemStack.isSameItemSameComponents(into, item)) {
            room = into.getMaxStackSize() - into.getCount();
        } else {
            throw ScriptError.state(TurtleErrorCodes.NO_SPACE, "The selected slot holds another item").exception();
        }
        var wanted = Math.min(count.orElse(64), room);
        if (wanted <= 0) {
            if (count.orElse(64) == 0) return 0;
            throw ScriptError.state(TurtleErrorCodes.NO_SPACE, "The selected slot is full").exception();
        }

        var taken = burner.take(wanted);
        inventory.setItem(slot, into.isEmpty() ? taken : into.copyWithCount(into.getCount() + taken.getCount()));
        inventory.setChanged();
        return taken.getCount();
    }

    /**
     * What the turtle's burner holds and does.
     *
     * @param item       The item in the burner's slot (its basic details), {@code null} if it is empty.
     * @param burning    Whether a flame burns. It pauses while the turtle is full.
     * @param fuel       What burns: an item's or a fluid's id; {@code null} if no flame burns.
     * @param ticksLeft  The ticks until the flame goes out, at the burn rate (more while the turtle is full).
     * @param energyLeft The energy (FE) still to come from the flame. {@link #getEnergy()} does not count it.
     * @param rate       The burn rate, in FE per tick.
     * @param mode       What the burner does with an item that holds energy (see {@link #setBurnerMode}).
     * @param source     Where the flame's fuel comes from: {@code "burner"} (its slot) or the device name of the tank
     *                   module; {@code null} if no flame burns.
     * @param feeding    Whether a tank module feeds the flame.
     * @cc-r.param mode "charge" | "discharge" | "off"
     */
    public record BurnerState(
        @Nullable ItemDetail item, boolean burning, @Nullable String fuel, long ticksLeft, long energyLeft, int rate,
        String mode, @Nullable String source, boolean feeding
    ) {
        /**
         * The state of a turtle's burner.
         *
         * @param burner The burner.
         * @return Its state.
         */
        public static BurnerState of(TurtleBurner burner) {
            var item = burner.getItem();
            var flame = burner.getFlame();
            var rate = burner.getRate();
            var energyLeft = flame == null ? 0 : flame.energyLeft();
            return new BurnerState(
                item.isEmpty() ? null : ItemDetails.of(item, false),
                flame != null,
                flame == null ? null : flame.fuel().toString(),
                (energyLeft + rate - 1) / rate,
                energyLeft,
                rate,
                burner.getMode().getSerializedName(),
                flame != null ? flame.source() : burner.getFeeder() != null ? burner.sourceOf(burner.getFeeder()) : null,
                burner.getFeeder() != null
            );
        }
    }

    /**
     * Get what the turtle's burner holds and does: the item in its slot, the flame, the mode for energy items.
     *
     * @return The burner's state.
     * @cc.usage Print how much energy the flame still gives.
     * <pre>{@code
     * const burner = turtle.getBurner();
     * if (burner.burning) console.log(`${burner.fuel}: ${burner.energyLeft} FE in ${burner.ticksLeft} ticks`);
     * }</pre>
     * @see #burn()
     */
    @ScriptFunction(mainThread = true)
    public final BurnerState getBurner() {
        return BurnerState.of(turtle.getBurner());
    }

    /**
     * Set what the burner does with an item that holds energy (a battery) in its slot: {@code "charge"} charges it from
     * the turtle (at most the turtle's discharge rate per tick), {@code "discharge"} empties it into the turtle (at most
     * the turtle's charge rate), {@code "off"} (the default) leaves it alone.
     *
     * @param mode The mode.
     * @cc.usage Empty a battery from the selected slot into the turtle.
     * <pre>{@code
     * turtle.fillBurner(1);
     * turtle.setBurnerMode('discharge');
     * }</pre>
     * @see #getBurner()
     */
    @ScriptFunction(mainThread = true)
    public final void setBurnerMode(@OneOf({ "charge", "discharge", "off" }) String mode) {
        turtle.getBurner().setMode(Objects.requireNonNull(BurnerMode.byName(mode)));
    }

    /**
     * Compare the item in the currently selected slot to the item in another slot.
     *
     * @param slot The slot to compare to.
     * @return If the items are the same.
     * @cc.since 1.4
     */
    @ScriptFunction(mainThread = true)
    public final boolean compareTo(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) int slot) throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toBool(new TurtleCompareToCommand(checkSlot(0, slot)).execute(turtle));
    }

    /**
     * Move an item from the selected slot to another one.
     *
     * @param slotArg  The slot to move this item to.
     * @param countArg The maximum number of items to move.
     * @return The number of items moved, {@code 0} if the selected slot is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_SPACE} if the other slot has no room for them.
     * @cc.since 1.45
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> transferTo(
        @Index @IntegerValued @Range(min = 0, max = SLOTS - 1) int slotArg, @IntegerValued @Range(min = 0, max = 64) Optional<Integer> countArg
    ) throws ScriptException {
        return toOutcome(new TurtleTransferToCommand(checkSlot(0, slotArg), countArg.orElse(64)).execute(turtle));
    }

    /**
     * Get the currently selected slot.
     *
     * @return The current slot.
     * @cc.since 1.6
     * @see #select
     */
    @ScriptFunction
    public final @Index int getSelectedSlot() {
        return turtle.getSelectedSlot();
    }

    /**
     * Get the maximum amount of energy (Forge Energy) this turtle can hold.
     * <p>
     * By default, normal turtles store 400,000 FE and advanced turtles 2,000,000 FE (the server options
     * {@code normal_energy_capacity} and {@code advanced_energy_capacity}); the turtle's upgrades may change it, and
     * its equipped batteries add theirs.
     *
     * @return The capacity.
     * @cc.since 1.6
     * @see #getEnergy()
     * @see #burn()
     */
    @ScriptFunction
    public final int getEnergyCapacity() {
        return turtle.getEnergyCapacity();
    }

    /**
     * Get the amount of fuel (Forge Energy) a single movement consumes.
     * <p>
     * Fuel levels are measured in FE; divide a fuel level by this to get the number of moves it affords. By default a
     * move costs 20 FE (the server options {@code normal_energy_per_move} and {@code advanced_energy_per_move}); the
     * turtle's upgrades may change it.
     *
     * @return The FE cost of one movement.
     * @see #getEnergy()
     * @see #getEnergyCapacity()
     */
    @ScriptFunction
    public final int getEnergyPerMovement() {
        return turtle.getAttributes().getInt(ModRegistry.CarrierAttributes.ENERGY_PER_MOVE.get());
    }

    /**
     * Set how much Forge Energy (FE/t) this turtle accepts from the given side when charged by an adjacent block.
     *
     * @param side The turtle-relative side ("front", "back", "left", "right", "top", "bottom").
     * @param rate The charge rate in FE/t; {@code 0} disables charging on that side.
     */
    // Main thread: storing the rate marks the block entity changed, which touches the level.
    @ScriptFunction(mainThread = true)
    public final void setChargeRate(ComputerSide side, int rate) {
        turtle.setChargeRate(side, rate);
    }

    /**
     * Get how much Forge Energy (FE/t) this turtle accepts from the given side.
     *
     * @param side The turtle-relative side.
     * @return The charge rate in FE/t ({@code 0} if charging is disabled there).
     */
    @ScriptFunction
    public final int getChargeRate(ComputerSide side) {
        return turtle.getChargeRate(side);
    }

    /**
     * Set how much Forge Energy (FE/t) this turtle emits to the given side when discharged by an adjacent block.
     *
     * @param side The turtle-relative side.
     * @param rate The discharge rate in FE/t; {@code 0} disables discharging on that side.
     */
    // Main thread: storing the rate marks the block entity changed, which touches the level.
    @ScriptFunction(mainThread = true)
    public final void setDischargeRate(ComputerSide side, int rate) {
        turtle.setDischargeRate(side, rate);
    }

    /**
     * Get how much Forge Energy (FE/t) this turtle emits to the given side.
     *
     * @param side The turtle-relative side.
     * @return The discharge rate in FE/t ({@code 0} if discharging is disabled there).
     */
    @ScriptFunction
    public final int getDischargeRate(ComputerSide side) {
        return turtle.getDischargeRate(side);
    }

    /**
     * Get this turtle's maximum charge rate (FE/t), from the server config for its kind (normal or advanced) and its
     * upgrades. A
     * per-side {@link #setChargeRate charge rate} above this is capped to it, so this is the fastest it can actually
     * be charged.
     *
     * @return The maximum charge rate in FE/t.
     * @see #setChargeRate(ComputerSide, int)
     */
    @ScriptFunction
    public final int getMaxChargeRate() {
        return turtle.getMaxChargeRate();
    }

    /**
     * Get this turtle's maximum discharge rate (FE/t), from the server config for its kind (normal or advanced) and
     * its upgrades. A
     * per-side {@link #setDischargeRate discharge rate} above this is capped to it, so this is the fastest it can
     * actually be discharged.
     *
     * @return The maximum discharge rate in FE/t.
     * @see #setDischargeRate(ComputerSide, int)
     */
    @ScriptFunction
    public final int getMaxDischargeRate() {
        return turtle.getMaxDischargeRate();
    }

    /**
     * Push energy out of this turtle into the energy store of the block on the given side.
     * <p>
     * This is a one-shot transfer: it moves at most {@code amount} FE, further capped by the turtle's stored energy
     * and the turtle's {@link #getMaxDischargeRate() maximum discharge rate}, and by however much the neighbour
     * accepts. Every FE delivered is taken from the turtle's energy.
     * <p>
     * The per-side {@link #setDischargeRate discharge rate} is <em>not</em> applied: it only governs energy which
     * adjacent blocks pull from (or the turtle automatically pushes into) that side.
     * <p>
     * @param side   The turtle-relative side to push to.
     * @param amount The maximum FE to transfer.
     * @return The amount of FE actually transferred.
     * @see #absorbEnergy(ComputerSide, int)
     * @see #getMaxDischargeRate()
     */
    @ScriptFunction(mainThread = true)
    public final int transferEnergy(ComputerSide side, int amount) {
        var available = Math.min(Math.min(amount, turtle.getMaxDischargeRate()), turtle.getEnergyLevel());
        if (available <= 0) return 0;
        var handle = neighbourEnergy(side);
        if (handle == null) return 0;
        // Never report (or charge for) more than we offered, even if the neighbour misbehaves.
        var moved = Math.min(handle.receiveEnergy(available, false), available);
        if (moved <= 0) return 0;
        // moved <= available <= our energy level, so this always succeeds and drains exactly what was delivered.
        turtle.consumeEnergy(moved);
        return moved;
    }

    /**
     * Pull energy from the energy store of the block on the given side into this turtle.
     * <p>
     * This is a one-shot transfer: it moves at most {@code amount} FE, further capped by the turtle's free capacity
     * and the turtle's {@link #getMaxChargeRate() maximum charge rate}, and by however much the neighbour supplies.
     * <p>
     * The per-side {@link #setChargeRate charge rate} is <em>not</em> applied: it only governs energy which adjacent
     * blocks push into that side.
     * <p>
     * @param side   The turtle-relative side to pull from.
     * @param amount The maximum FE to absorb.
     * @return The amount of FE actually absorbed.
     * @see #transferEnergy(ComputerSide, int)
     * @see #getMaxChargeRate()
     */
    @ScriptFunction(mainThread = true)
    public final int absorbEnergy(ComputerSide side, int amount) {
        var space = Math.min(Math.min(amount, turtle.getMaxChargeRate()), turtle.getEnergyCapacity() - turtle.getEnergyLevel());
        if (space <= 0) return 0;
        var handle = neighbourEnergy(side);
        if (handle == null) return 0;
        var moved = Math.min(handle.extractEnergy(space, false), space);
        if (moved <= 0) return 0;
        turtle.addEnergy(moved);
        return moved;
    }

    /** The energy store of the block adjacent to {@code side}, or {@code null} if there is none. */
    private @Nullable EnergyHandle neighbourEnergy(ComputerSide side) {
        var dir = DirectionUtil.toWorld(turtle.getDirection(), side);
        return PlatformHelper.get().getEnergyStorage(turtle.getLevel(), turtle.getPosition().relative(dir), dir.getOpposite());
    }

    /**
     * Plug the item in the selected slot in as a module: a modem, a speaker, a compass, a crafting table, or any item
     * that holds items, fluids or energy (a shulker box, a tank, a battery; a tool that holds something is only its
     * store there). One item of the stack goes; a module already in that slot comes out into the inventory. The
     * module's device is attached on no side: wrap it by the name this returns.
     *
     * @param slot The module slot, from 0; the first free one if left out.
     * @return The module's device name.
     * @throws ScriptException With code {@code ERR_TURTLE_NOT_MODULE} if no item is selected or it is no module,
     *                         {@code ERR_TURTLE_NO_SPACE} if the turtle has no such slot or no free one.
     * @cc-r.return string
     * @see #unequipModule(String)
     * @see #getModules()
     */
    @ScriptFunction
    public final MethodResult equipModule(
        @Index @IntegerValued @Range(min = 0, max = TurtleModules.MAX_SLOTS - 1) Optional<Integer> slot
    ) throws ScriptException {
        return trackCommand(TurtleModuleCommand.equip(slot.orElse(null)));
    }

    /**
     * Take a module out, by its device name, into the selected slot (or the next one with room; dropped if the
     * inventory is full).
     *
     * @param name The module's device name.
     * @return {@code true} once it came out; {@code false} if the turtle has no module of that name.
     * @throws ScriptException Never: the declaration of a queued command.
     * @cc-r.return boolean
     * @see #equipModule(Optional)
     */
    @ScriptFunction
    public final MethodResult unequipModule(String name) throws ScriptException {
        return trackCommand(TurtleModuleCommand.unequip(name));
    }

    /**
     * Take the module in a module slot out into the selected slot (or the next one with room; dropped if the inventory
     * is full).
     *
     * @param slot The module slot, from 0.
     * @return {@code true} once it came out; {@code false} if the slot is empty.
     * @throws ScriptException Never: the declaration of a queued command.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult unequipModule(
        @Index @IntegerValued @Range(min = 0, max = TurtleModules.MAX_SLOTS - 1) int slot
    ) throws ScriptException {
        return trackCommand(TurtleModuleCommand.unequip(slot));
    }

    /**
     * A module of the turtle.
     *
     * @param slot The module slot.
     * @param name The module's device name; {@code null} for a module without a device.
     * @param item The module's item ([its details][`item_details`]).
     */
    public record ModuleInfo(@Index int slot, @Nullable String name, Detail<ItemDetail> item) {
    }

    /**
     * The turtle's modules, by slot; empty slots are left out.
     *
     * @return The modules.
     * @see #equipModule(Optional)
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final List<ModuleInfo> getModules() {
        var modules = turtle.getModules();
        var result = new ArrayList<ModuleInfo>();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var module = modules.get(slot);
            if (module != null) result.add(new ModuleInfo(slot, module.deviceId(), ItemDetails.details(module.item())));
        }
        return result;
    }

    /**
     * Put an item from the inventory into a hand: the selected (or given) slot and the hand swap their items, whole
     * stacks, as a player swaps with their hand. An empty slot takes the hand's item out.
     *
     * @param hand The hand, {@code "left"} or {@code "right"}.
     * @param slot The inventory slot; the selected one if left out.
     * @return [The details][`item_details`] of the item now in the hand, or {@code null} if it is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands (it needs the mechanical
     *                         hand upgrade), {@code ERR_TURTLE_CANNOT_HOLD} for an item a hand cannot hold (a bow, a
     *                         crossbow, a trident, anything one aims with).
     * @cc-r.return ItemDetail | null
     * @see #unequip(TurtleSide)
     * @see #getHand(TurtleSide)
     * @cc.see item_details
     */
    @ScriptFunction
    public final MethodResult equip(
        TurtleSide hand, @Index @IntegerValued @Range(min = 0, max = SLOTS - 1) Optional<Integer> slot
    ) throws ScriptException {
        return trackCommand(HandEquipCommand.equip(hand, checkSlot(1, slot)));
    }

    /**
     * Take the item out of a hand into the selected slot (or the next one with room; dropped if the inventory is full).
     *
     * @param hand The hand, {@code "left"} or {@code "right"}.
     * @return {@code true} once it came out; {@code false} if the hand is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands.
     * @cc-r.return boolean
     * @see #equip(TurtleSide, Optional)
     */
    @ScriptFunction
    public final MethodResult unequip(TurtleSide hand) throws ScriptException {
        return trackCommand(HandEquipCommand.unequip(hand));
    }

    /**
     * [The details][`item_details`] of the item in a hand, with its wear for a tool.
     *
     * @param hand The hand, {@code "left"} or {@code "right"}.
     * @return The item's details, or {@code null} for an empty hand or a turtle without hands.
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Detail<ItemDetail> getHand(TurtleSide hand) {
        var hands = turtle.getHands();
        if (!hands.present()) return null;
        var item = hands.get(hand);
        return item.isEmpty() ? null : ItemDetails.details(item);
    }

    /**
     * Whether the turtle has hands: whether one of its upgrades is the mechanical hand. Without hands it cannot
     * {@link #dig}, {@link #attack} or {@link #use}.
     *
     * @return Whether it has hands.
     */
    @ScriptFunction(mainThread = true)
    public final boolean hasHands() {
        return turtle.getHands().present();
    }

    /**
     * Whether the turtle has a crafting grid: whether one of its upgrades is the crafting upgrade (a crafting table).
     * Without it the turtle cannot {@link #craft}.
     *
     * @return Whether it has a crafting grid.
     * @see #getGrid()
     */
    @ScriptFunction(mainThread = true)
    public final boolean hasCrafting() {
        return turtle.getCrafting().present();
    }

    /**
     * What the crafting grid holds. Its nine slots count row by row: 0 to 2 are the top row, 6 to 8 the bottom one.
     *
     * @return The items by grid slot (empty slots are left out), or {@code null} if the turtle has no crafting grid.
     * @see #toGrid(int, Optional)
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Map<@Index Integer, Detail<ItemBasicDetail>> getGrid() {
        var crafting = turtle.getCrafting();
        if (!crafting.present()) return null;
        Map<Integer, Detail<ItemBasicDetail>> items = new LinkedHashMap<>();
        var grid = crafting.grid();
        for (var slot = 0; slot < grid.getContainerSize(); slot++) {
            var stack = grid.getItem(slot);
            if (!stack.isEmpty()) items.put(slot, ItemDetails.basicDetails(stack));
        }
        return items;
    }

    /**
     * Move items from the selected slot into a slot of the crafting grid, where they stack with the same item.
     *
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param count    The most items to move, else all of them.
     * @return The number of items moved, {@code 0} if the selected slot is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid,
     *                         {@code ERR_TURTLE_NO_SPACE} if the grid slot holds another item or is full.
     * @cc-r.return number
     * @see #fromGrid(int, Optional)
     * @see #craft(Optional)
     */
    @ScriptFunction
    public final MethodResult toGrid(
        @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot, @IntegerValued @Range(min = 0, max = 64) Optional<Integer> count
    ) throws ScriptException {
        return trackCommand(TurtleGridCommand.put(gridSlot, count.orElse(64)));
    }

    /**
     * Move items from a slot of the crafting grid into the selected slot, or the next ones with room.
     *
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param count    The most items to move, else all of them.
     * @return The number of items moved, {@code 0} if the grid slot is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid,
     *                         {@code ERR_TURTLE_NO_SPACE} if the inventory has no room.
     * @cc-r.return number
     * @see #toGrid(int, Optional)
     */
    @ScriptFunction
    public final MethodResult fromGrid(
        @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot, @IntegerValued @Range(min = 0, max = 64) Optional<Integer> count
    ) throws ScriptException {
        return trackCommand(TurtleGridCommand.take(gridSlot, count.orElse(64)));
    }

    /**
     * Move everything in the crafting grid into the inventory, from the selected slot on.
     *
     * @return The number of items moved, {@code 0} if the grid is empty.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid,
     *                         {@code ERR_TURTLE_NO_SPACE} if items stay in the grid because the inventory is full.
     * @cc-r.return number
     */
    @ScriptFunction
    public final MethodResult clearGrid() throws ScriptException {
        return trackCommand(TurtleGridCommand.clear());
    }

    /**
     * Craft with the items in the crafting grid, as a crafting table does with the same pattern. Each craft uses one item
     * of every filled grid slot; what a recipe leaves (an empty bucket) stays in the grid. The results go into the
     * selected slot, else the next ones with room, and are dropped if the inventory is full.
     *
     * @param count The most crafts, else 64; {@code 0} only checks that a recipe matches.
     * @return {@code true} once crafted.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid,
     *                         {@code ERR_TURTLE_NO_RECIPE} if no recipe matches the grid.
     * @cc-r.return boolean
     * @see #toGrid(int, Optional)
     */
    @ScriptFunction
    public final MethodResult craft(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return trackCommand(TurtleGridCommand.craft(count.orElse(64)));
    }

    /**
     * Whether the item in a hand digs what a pickaxe digs: a pickaxe ({@code minecraft:pickaxes}), a mining tool
     * ({@code c:tools/mining_tool}), or another tool that harvests stone (another mod's drill). Programs that dig
     * (`excavate`, `stripmine`) look for their tool with this.
     *
     * @param hand The hand, {@code "left"} or {@code "right"}.
     * @return Whether the hand holds a mining tool; {@code false} for an empty hand or a turtle without hands.
     */
    @ScriptFunction(mainThread = true)
    public final boolean isMiningTool(TurtleSide hand) {
        return turtle.getHands().present() && TurtleHands.isMiningTool(turtle.getHands().get(hand));
    }

    /**
     * Whether the item in an inventory slot is a mining tool, as {@code isMiningTool(hand)} would say once it is in a
     * hand.
     *
     * @param slot The inventory slot.
     * @return Whether the item there is a mining tool; {@code false} for an empty slot.
     */
    @ScriptFunction(mainThread = true)
    public final boolean isMiningTool(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) int slot) throws ScriptException {
        return TurtleHands.isMiningTool(turtle.getInventory().getItem(checkSlot(0, slot)));
    }

    /**
     * Whether the item in a hand is a tool (a pickaxe, a sword, shears, another mod's drill). A tool that holds energy
     * charges itself from the turtle, so `refuel` leaves it alone unless asked (`--battery`).
     *
     * @param hand The hand, {@code "left"} or {@code "right"}.
     * @return Whether the hand holds a tool; {@code false} for a turtle without hands.
     */
    @ScriptFunction(mainThread = true)
    public final boolean isTool(TurtleSide hand) {
        return turtle.getHands().present() && TurtleHands.isTool(turtle.getHands().get(hand));
    }

    /**
     * Whether the item in an inventory slot is a tool, as {@code isTool(hand)} would say once it is in a hand.
     *
     * @param slot The inventory slot.
     * @return Whether the item there is a tool; {@code false} for an empty slot.
     */
    @ScriptFunction(mainThread = true)
    public final boolean isTool(@Index @IntegerValued @Range(min = 0, max = SLOTS - 1) int slot) throws ScriptException {
        return TurtleHands.isTool(turtle.getInventory().getItem(checkSlot(0, slot)));
    }

    /**
     * Get [information about the block][`block_details`] in front of the turtle. {@link #inspectEntity} reports an
     * entity there.
     *
     * @return The block's details, or {@code null} if there is no block.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return BlockDetail | null
     * @cc.since 1.64
     * @cc.changed 1.76 Added block state to return value.
     * @cc.see block_details
     * @cc.usage <pre>{@code
     * const block = turtle.inspect();
     * if (block) {
     *     console.log(block);
     *     // { name: 'minecraft:oak_log', state: { axis: 'x' }, tags: { 'minecraft:logs': true, … } }
     * } else {
     *     console.log('No block in front of the turtle');
     * }
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<BlockDetail>> inspect() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectCommand(InteractDirection.FORWARD).execute(turtle));
    }

    /**
     * Get [information about the block][`block_details`] above the turtle.
     *
     * @return The block's details, or {@code null} if there is no block.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return BlockDetail | null
     * @cc.since 1.64
     * @cc.see block_details
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<BlockDetail>> inspectUp() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectCommand(InteractDirection.UP).execute(turtle));
    }

    /**
     * Get [information about the block][`block_details`] below the turtle.
     *
     * @return The block's details, or {@code null} if there is no block.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return BlockDetail | null
     * @cc.since 1.64
     * @cc.see block_details
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<BlockDetail>> inspectDown() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectCommand(InteractDirection.DOWN).execute(turtle));
    }

    /**
     * Get information about the entity in front of the turtle: the one {@link #attack} would hit. Players are passed
     * over. {@link #inspect} reports the block there.
     *
     * @return The entity's details, or {@code null} if there is none.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return EntityDetail | null
     * @cc.usage <pre>{@code
     * const entity = turtle.inspectEntity();
     * if (entity?.name === 'minecraft:sheep') turtle.attack();
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<EntityDetail>> inspectEntity() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectEntityCommand(InteractDirection.FORWARD).execute(turtle));
    }

    /**
     * Get information about the entity above the turtle.
     *
     * @return The entity's details, or {@code null} if there is none.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return EntityDetail | null
     * @see #inspectEntity()
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<EntityDetail>> inspectEntityUp() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectEntityCommand(InteractDirection.UP).execute(turtle));
    }

    /**
     * Get information about the entity below the turtle.
     *
     * @return The entity's details, or {@code null} if there is none.
     * @throws ScriptException Never in practice: inspecting cannot fail.
     * @cc-r.return EntityDetail | null
     * @see #inspectEntity()
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Detail<EntityDetail>> inspectEntityDown() throws ScriptException {
        metrics.observe(Metrics.TURTLE_OPS);
        return toOutcome(new TurtleInspectEntityCommand(InteractDirection.DOWN).execute(turtle));
    }

    /**
     * Get [information about the items][`item_details`] in the given slot.
     *
     * @param context  The script context
     * @param slot     The slot to get information about. Defaults to the {@link #select selected slot}.
     * @param detailed Whether to add the item's components, its tooltip as with advanced tooltips (F3 + H) and the
     *                 fields other mods add. Without it the call returns at once; with it, it waits for the next
     *                 server tick.
     * @return Information about the item, or {@code null} if the slot is empty.
     * @throws ScriptException If the slot is out of range.
     * @cc-r.return ItemDetail | null
     * @cc.since 1.64
     * @cc.changed 1.90.0 Added detailed parameter.
     * @cc.usage Print the name of the item in the selected slot, assuming it holds dirt.
     *
     * <pre>{@code
     * console.log(turtle.getItemDetail()?.displayName);
     * // Dirt
     * }</pre>
     * @cc.see item_details
     */
    @ScriptFunction
    public final MethodResult getItemDetail(
        IContext context, @Index @IntegerValued @Range(min = 0, max = SLOTS - 1) Optional<Integer> slot, Optional<Boolean> detailed
    ) throws ScriptException {
        int actualSlot = checkSlot(0, slot);
        if (detailed.orElse(false)) {
            return context.executeMainThreadTask(() -> {
                var stack = turtle.getInventory().getItem(actualSlot);
                return stack.isEmpty() ? null : ItemDetails.details(stack);
            });
        } else {
            // A copy of the slot: our own fields are safe to read here, other mods' providers are not.
            var stack = turtle.getItemSnapshot(actualSlot);
            if (stack.isEmpty()) return MethodResult.of((Object) null);
            return MethodResult.of(new Detail<>(ItemDetails.of(stack, false)));
        }
    }
}
