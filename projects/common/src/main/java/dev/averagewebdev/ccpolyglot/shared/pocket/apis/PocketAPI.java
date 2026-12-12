// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.pocket.apis;

<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
=======
import dev.averagewebdev.ccpolyglot.api.lua.ILuaAPI;
import dev.averagewebdev.ccpolyglot.api.lua.LuaFunction;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.util.Mth;
=======
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketComputerInternal;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Control the current pocket computer: add or remove its upgrade, and find out which way it faces.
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
<<<<<<< HEAD
public class PocketAPI implements IComputerAPI {
    /** The pocket computer is not held by a player. */
    public static final String NO_PLAYER = "ERR_POCKET_NO_PLAYER";
    /** The player carries no upgrade the pocket computer can equip. */
    public static final String UPGRADE = "ERR_POCKET_UPGRADE";

    private final IPocketAccess pocket;
=======
public class PocketAPI implements ILuaAPI {
    private final PocketComputerInternal pocket;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

    public PocketAPI(PocketComputerInternal pocket) {
        this.pocket = pocket;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/pocket" };
    }

    /**
     * Search the player's inventory for another upgrade, replacing the existing back upgrade with that item if found.
     * <p>
     * This inventory search starts from the player's currently selected slot, allowing you to prioritise upgrades.
     *
     * @return {@code true} once the upgrade is equipped.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer,
     *                         {@code ERR_POCKET_UPGRADE} if the player carries no upgrade it can equip.
     */
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> equipBack() throws ScriptException {
        var entity = pocket.getEntity();
        if (!(entity instanceof Player player)) throw noPlayer();
=======
    @LuaFunction(mainThread = true)
    public final Object[] equipBack() {
        return equip(PocketSide.BACK);
    }

    /**
     * Search the player's inventory for another upgrade, replacing the existing bottom upgrade with that item if found.
     * <p>
     * This inventory search starts from the player's currently selected slot, allowing you to prioritise upgrades.
     *
     * @return The result of equipping.
     * @cc.treturn boolean If an item was equipped.
     * @cc.treturn string|nil The reason an item was not equipped.
     * @since 1.116.0
     */
    @LuaFunction(mainThread = true)
    public final Object[] equipBottom() {
        return equip(PocketSide.BOTTOM);
    }

    private Object[] equip(PocketSide side) {
        var entity = pocket.getEntity();
        if (!(entity instanceof Player player)) return new Object[]{ false, "Cannot find player" };

>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        var inventory = player.getInventory();
        var previousUpgrade = pocket.getUpgrade(side);

        // Attempt to find the upgrade, starting in the main segment, and then looking in the opposite
        // one. We start from the position the item is currently in and loop round to the start.
        UpgradeData<IPocketUpgrade> newUpgrade = null;
        for (var i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            newUpgrade = findUpgrade(inventory, (i + inventory.getSelectedSlot()) % Inventory.INVENTORY_SIZE, previousUpgrade);
            if (newUpgrade != null) break;
        }
<<<<<<< HEAD
        if (newUpgrade == null) throw ScriptError.state(UPGRADE, "Cannot find a valid upgrade").exception();
=======
        if (newUpgrade == null) newUpgrade = findUpgrade(inventory, Inventory.SLOT_OFFHAND, previousUpgrade);
        if (newUpgrade == null) return new Object[]{ false, "Cannot find a valid upgrade" };
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        // Remove the current upgrade
        if (previousUpgrade != null) storeItem(player, previousUpgrade.getUpgradeItem().create());

        // Set the new upgrade
        pocket.setUpgrade(side, newUpgrade);

        return Outcome.done(true);
    }

    /**
     * Remove the pocket computer's back upgrade.
     *
     * @return Whether an upgrade was unequipped: {@code false} if there was none.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer.
     */
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> unequipBack() throws ScriptException {
        var entity = pocket.getEntity();
        if (!(entity instanceof Player player)) throw noPlayer();
        var previousUpgrade = pocket.getUpgrade();

        if (previousUpgrade == null) return Outcome.nothing(false, "Nothing to unequip");
=======
    @LuaFunction(mainThread = true)
    public final Object[] unequipBack() {
        return unequip(PocketSide.BACK);
    }

    /**
     * Remove the pocket computer's bottom upgrade.
     *
     * @return The result of unequipping.
     * @cc.treturn boolean If the upgrade was unequipped.
     * @cc.treturn string|nil The reason an upgrade was not unequipped.
     * @since 1.116.0
     */
    @LuaFunction(mainThread = true)
    public final Object[] unequipBottom() {
        return unequip(PocketSide.BOTTOM);
    }

    private Object[] unequip(PocketSide side) {
        var entity = pocket.getEntity();
        if (!(entity instanceof Player player)) return new Object[]{ false, "Cannot find player" };

        var previousUpgrade = pocket.getUpgrade(side);
        if (previousUpgrade == null) return new Object[]{ false, "Nothing to unequip" };
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        pocket.setUpgrade(side, null);

        storeItem(player, previousUpgrade.getUpgradeItem().create());

        return Outcome.done(true);
    }

    /**
     * Which way the pocket computer faces: the way its holder looks. The pocket computer needs a compass or a wireless
     * modem (which has a compass needle inside) on its back to know this.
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
        var upgrade = pocket.getUpgrade();
        if (upgrade == null || !(upgrade.upgrade() instanceof PocketCompass || upgrade.upgrade() instanceof PocketModem)) {
            throw CompassPeripheral.noCompass("pocket computer");
        }
        if (!(pocket instanceof PocketBrain brain)) throw new ScriptException("Cannot find the pocket computer's holder");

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

    private static void storeItem(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            var drop = player.drop(stack, false);
            if (drop != null) drop.setNoPickUpDelay();
        }
    }

    private @Nullable UpgradeData<IPocketUpgrade> findUpgrade(Container inv, int slot, @Nullable UpgradeData<IPocketUpgrade> previous) {
        var invStack = inv.getItem(slot);
        if (invStack.isEmpty()) return null;

        var newUpgrade = PocketUpgrades.instance().get(pocket.getLevel().registryAccess(), invStack);
        if (newUpgrade != null && !Objects.equals(newUpgrade, previous)) {
            // Consume an item from this stack and exit the loop
            invStack = invStack.copy();
            invStack.shrink(1);
            inv.setItem(slot, invStack.isEmpty() ? ItemStack.EMPTY : invStack);

            return newUpgrade;
        }

        return null;
    }

    private static ScriptException noPlayer() {
        return ScriptError.state(NO_PLAYER, "Cannot find player").exception();
    }
}
