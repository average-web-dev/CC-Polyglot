// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.pocket.apis;

import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails.BlockDetail;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails.EntityDetail;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Control the current pocket computer: add or remove its upgrades, find out which way it faces and what its player
 * looks at, and take its action keys.
 * <p>
 * This module is only available on pocket computers: loading it elsewhere fails. As such, you may use it to determine
 * what kind of computer you are using:
 *
 * <pre>{@code
 * let onPocket = true;
 * try {
 *     require('pocket');
 * } catch {
 *     onPocket = false;
 * }
 * console.log(onPocket ? 'On a pocket computer' : 'On something else');
 * }</pre>
 * <p>
 * ## Recipes
 * <div class="recipe-container">
 *  <mc-recipe recipe="cc_polyglot:pocket_computer_normal"></mc-recipe>
 *  <mc-recipe recipe="cc_polyglot:pocket_computer_advanced"></mc-recipe>
 * </div>
 *
 * @cc.module internal/pocket
 */
public class PocketAPI implements IComputerAPI {
    /** The pocket computer is not held by a player. */
    public static final String NO_PLAYER = "ERR_POCKET_NO_PLAYER";
    /** The player carries no upgrade the pocket computer can equip. */
    public static final String UPGRADE = "ERR_POCKET_UPGRADE";
    /** Acting on the world needs the pocket computer in the player's main hand or offhand. */
    public static final String NOT_HELD = "ERR_POCKET_NOT_HELD";
    /** The receiving side (a tank) is full or holds another fluid. */
    public static final String NO_SPACE = "ERR_POCKET_NO_SPACE";
    /** The player may not change the block. */
    public static final String PROTECTED = "ERR_POCKET_PROTECTED";
    /** A fluid cannot be placed there. */
    public static final String OBSTRUCTED = "ERR_POCKET_OBSTRUCTED";

    private static final String BLOCK = "block";
    private static final String ENTITY = "entity";

    private final IPocketAccess pocket;

    public PocketAPI(IPocketAccess pocket) {
        this.pocket = pocket;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/pocket" };
    }

    /**
     * Search the player's inventory for another upgrade, replacing the one in a slot with that item if found.
     * <p>
     * This inventory search starts from the player's currently selected slot, allowing you to prioritise upgrades.
     * <p>
     * A pocket computer has two upgrade slots, {@code top} and {@code bottom}, each with its device on that side. The
     * bottom slot is temporary: upgrade slots will be reworked (#97).
     *
     * @param side The slot: {@code top} if left out.
     * @return {@code true} once the upgrade is equipped.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer,
     *                         {@code ERR_POCKET_UPGRADE} if the player carries no upgrade it can equip.
     */
    // TODO(#97): temporary second pocket slot.
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> equip(@OneOf({ "top", "bottom" }) Optional<String> side) throws ScriptException {
        var slot = slot(side);
        var entity = slot.getEntity();
        if (!(entity instanceof Player player)) throw noPlayer();
        var inventory = player.getInventory();
        var previousUpgrade = slot.getUpgrade();

        // Attempt to find the upgrade, starting in the main segment, and then looking in the opposite
        // one. We start from the position the item is currently in and loop round to the start.
        var newUpgrade = findUpgrade(inventory.items, inventory.selected, previousUpgrade);
        if (newUpgrade == null) {
            newUpgrade = findUpgrade(inventory.offhand, 0, previousUpgrade);
        }
        if (newUpgrade == null) throw ScriptError.state(UPGRADE, "Cannot find a valid upgrade").exception();

        // Remove the current upgrade
        if (previousUpgrade != null) storeItem(player, previousUpgrade.getUpgradeItem());

        // Set the new upgrade
        slot.setUpgrade(newUpgrade);

        return Outcome.done(true);
    }

    /**
     * Remove the upgrade in one of the pocket computer's slots.
     *
     * @param side The slot: {@code top} if left out.
     * @return Whether an upgrade was unequipped: {@code false} if there was none.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer.
     */
    // TODO(#97): temporary second pocket slot.
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> unequip(@OneOf({ "top", "bottom" }) Optional<String> side) throws ScriptException {
        var slot = slot(side);
        var entity = slot.getEntity();
        if (!(entity instanceof Player player)) throw noPlayer();
        var previousUpgrade = slot.getUpgrade();

        if (previousUpgrade == null) return Outcome.nothing(false, "Nothing to unequip");

        slot.setUpgrade(null);

        storeItem(player, previousUpgrade.getUpgradeItem());

        return Outcome.done(true);
    }

    private IPocketAccess slot(Optional<String> side) {
        var pocketSide = side.map(PocketSide::of).orElse(PocketSide.TOP);
        if (pocketSide == null) pocketSide = PocketSide.TOP;
        return pocket instanceof PocketBrain brain ? brain.slot(pocketSide).access() : pocket;
    }

    /**
     * Which way the pocket computer faces: the way its holder looks. The pocket computer needs a compass or a wireless
     * modem (which has a compass needle inside) in one of its slots to know this.
     * <p>
     * {@code x}, {@code y} and {@code z} are the nearest of north, south, east and west as a vector, like
     * {@code turtle.getFacing()} ({@code { x: 0, y: 0, z: -1 }} is north). {@code yaw} and {@code pitch} are the exact
     * angles in degrees, as Minecraft's debug screen shows them: yaw 0 is south, 90 west, -90 east and -180 north;
     * pitch -90 is straight up, 90 straight down. On a lectern it is the way someone reading it looks.
     *
     * @return The facing.
     * @throws ScriptException With code {@code ERR_NO_COMPASS} if neither a compass nor a wireless modem is equipped.
     */
    @ScriptFunction(mainThread = true)
    public final PocketFacing getFacing() throws ScriptException {
        if (!(pocket instanceof PocketBrain brain)) throw new ScriptException("Cannot find the pocket computer's holder");
        var hasCompass = brain.slots().stream().map(PocketBrain.Slot::getUpgrade)
            .anyMatch(upgrade -> upgrade != null && (upgrade.upgrade() instanceof PocketCompass || upgrade.upgrade() instanceof PocketModem));
        if (!hasCompass) throw CompassPeripheral.noCompass("pocket computer");

        var rotation = brain.getRotation();
        var yaw = Mth.wrapDegrees(rotation.x);
        var direction = Direction.fromYRot(yaw);
        return new PocketFacing(direction.getStepX(), 0, direction.getStepZ(), yaw, rotation.y);
    }

    /**
     * Which way a pocket computer faces.
     *
     * @param x     East (+1) or west (-1), if that is the nearest direction.
     * @param y     Always 0.
     * @param z     South (+1) or north (-1), if that is the nearest direction.
     * @param yaw   The exact horizontal angle in degrees: 0 south, 90 west, -90 east, -180 north.
     * @param pitch The exact vertical angle in degrees: -90 up, 90 down.
     * @cc-r.interface
     */
    public record PocketFacing(double x, double y, double z, double yaw, double pitch) {
    }

    /**
     * What the player carrying the pocket computer looks at: the block or entity under their crosshair, within their
     * reach, as they see it. Other players are looked through. The pocket computer may be anywhere in the player's
     * inventory.
     * <p>
     * The target has no coordinates: {@code face} is the side of the block looked at, {@code distance} how far it is
     * from the player's eyes, in blocks (with {@link #getFacing} and a GPS position a program can work out where it is).
     *
     * <pre>{@code
     * const target = pocket.inspect();
     * if (target?.kind === 'block') console.log(`${target.block!.name}, ${target.face} side`);
     * else if (target?.kind === 'entity') console.log(`a ${target.entity!.name}`);
     * else console.log('Nothing in reach');
     * }</pre>
     *
     * @return The target, or {@code null} if nothing is in reach.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player carries the pocket computer (on a lectern,
     *                         dropped).
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable PocketTargetDetail inspect() throws ScriptException {
        var player = PocketTarget.holder(pocket).entity();
        var eye = player.getEyePosition();
        return switch (PocketTarget.crosshair(player)) {
            case BlockHitResult hit when hit.getType() == HitResult.Type.BLOCK -> new PocketTargetDetail(
                BLOCK, hit.getLocation().distanceTo(eye), hit.getDirection().getSerializedName(),
                BlockDetails.details(new BlockReference(player.level(), hit.getBlockPos())), null
            );
            case EntityHitResult hit -> new PocketTargetDetail(
                ENTITY, hit.getLocation().distanceTo(eye), null, null, EntityDetails.details(hit.getEntity())
            );
            default -> null;
        };
    }

    /**
     * What a pocket computer's player looks at.
     *
     * @param kind     {@code "block"} or {@code "entity"}.
     * @param distance How far the point looked at is from the player's eyes, in blocks.
     * @param face     The side of the block looked at ({@code "north"}, {@code "up"}, …); only for a block.
     * @param block    The block's details; only for a block.
     * @param entity   The entity's details; only for an entity.
     * @cc-r.interface
     */
    public record PocketTargetDetail(
        @OneOf({ BLOCK, ENTITY }) String kind, double distance, @Nullable String face,
        @Nullable Detail<BlockDetail> block, @Nullable Detail<EntityDetail> entity
    ) {
    }

    /**
     * Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the
     * calling process. When the player holding the pocket computer presses the key, the computer gets a
     * {@code pocket_action} event with the action and the label.
     * <p>
     * The process holds the action until it gives it up ({@link #unregisterAction}) or ends, or the computer reboots.
     * Registering again changes the label or the kind of the registration. A process may hold an action as a
     * fallback: it then gives way to a normal registration of another process, and has the action again once that
     * one is gone.
     *
     * <pre>{@code
     * pocket.registerAction(1, 'Toggle the lights');
     * system.on('pocket_action', (action) => {
     *     if (action === 1) toggleLights();
     * });
     * }</pre>
     *
     * @param action  The action key, from 1 to 4.
     * @param label   What the action does, for the player.
     * @param options Whether the registration is a fallback (see {@link PocketActionOptions}).
     * @throws ScriptException {@code EBUSY} if another process holds the action the same way (normal or fallback).
     */
    @ScriptFunction
    public final void registerAction(
        @IntegerValued @Range(min = 1, max = PocketActions.COUNT) int action, String label, Optional<PocketActionOptions> options
    ) throws ScriptException {
        var fallback = options.map(PocketActionOptions::fallback).orElse(null);
        var computer = computer();
        computer.actions().register(caller(computer), action, label, fallback != null && fallback);
    }

    /**
     * Options for {@link #registerAction}.
     *
     * @param fallback Give way to a normal registration of another process, and have the action again once it is
     *                 gone. Defaults to {@code false}.
     * @cc-r.interface
     * @cc-r.options
     */
    public record PocketActionOptions(@Nullable Boolean fallback) {
    }

    /**
     * Give up an action key the calling process holds, as a normal registration or a fallback.
     *
     * @param action The action key, from 1 to 4.
     * @return Whether the process held it: {@code false} if nobody did.
     * @throws ScriptException {@code EPERM} if another process holds it.
     */
    @ScriptFunction
    public final boolean unregisterAction(@IntegerValued @Range(min = 1, max = PocketActions.COUNT) int action) throws ScriptException {
        var computer = computer();
        return computer.actions().unregister(caller(computer), action);
    }

    /**
     * The registered action keys, by action: for each, the normal registration and the fallback, if there are any.
     * A key press goes to the {@code active} one.
     *
     * @return The registrations.
     * @throws ScriptException If the pocket computer is not one of CC: Polyglot's.
     */
    @ScriptFunction
    public final List<PocketActions.PocketActionRegistration> getActions() throws ScriptException {
        return computer().actions().list();
    }

    /**
     * The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots
     * (energy tools do not count). It has no store of its own.
     *
     * @return The energy in FE, {@code 0} without a battery.
     * @throws ScriptException If the pocket computer is not one of CC: Polyglot's.
     * @see #getEnergyCapacity()
     */
    @ScriptFunction(mainThread = true)
    public final int getEnergy() throws ScriptException {
        var energy = PocketEnergy.of(brain());
        return energy == null ? 0 : EnergyPool.clamp(energy.getEnergyStored());
    }

    /**
     * The most energy the pocket computer can carry: the summed capacity of its batteries.
     *
     * @return The capacity in FE, {@code 0} without a battery.
     * @throws ScriptException If the pocket computer is not one of CC: Polyglot's.
     * @see #getEnergy()
     */
    @ScriptFunction(mainThread = true)
    public final int getEnergyCapacity() throws ScriptException {
        var energy = PocketEnergy.of(brain());
        return energy == null ? 0 : EnergyPool.clamp(energy.getMaxEnergyStored());
    }

    private PocketBrain brain() throws ScriptException {
        if (!(pocket instanceof PocketBrain brain)) throw new ScriptException("Cannot find the pocket computer");
        return brain;
    }

    private PocketServerComputer computer() throws ScriptException {
        return PocketTarget.brain(pocket).computer();
    }

    private static int caller(PocketServerComputer computer) throws ScriptException {
        var kernel = computer.kernel();
        if (kernel == null) throw new ScriptException("The pocket computer is not running");
        computer.actions().watch(kernel);
        return kernel.caller();
    }

    private static void storeItem(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            var drop = player.drop(stack, false);
            if (drop != null) drop.setNoPickUpDelay();
        }
    }

    private @Nullable UpgradeData<IPocketUpgrade> findUpgrade(NonNullList<ItemStack> inv, int start, @Nullable UpgradeData<IPocketUpgrade> previous) {
        for (var i = 0; i < inv.size(); i++) {
            var invStack = inv.get((i + start) % inv.size());
            if (!invStack.isEmpty()) {
                var newUpgrade = PocketUpgrades.instance().get(pocket.getLevel().registryAccess(), invStack);

                if (newUpgrade != null && !Objects.equals(newUpgrade, previous)) {
                    // Consume an item from this stack and exit the loop
                    invStack = invStack.copy();
                    invStack.shrink(1);
                    inv.set((i + start) % inv.size(), invStack.isEmpty() ? ItemStack.EMPTY : invStack);

                    return newUpgrade;
                }
            }
        }

        return null;
    }

    private static ScriptException noPlayer() {
        return ScriptError.state(NO_PLAYER, "Cannot find player").exception();
    }
}
