// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.pocket.apis;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Control the current pocket computer: plug its modules in and out, find out which way it faces and take its action
 * keys. The player carrying it, and what they look at, are the {@code player} module.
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
    /** The player carries no item that is a module. */
    public static final String NOT_MODULE = "ERR_POCKET_NOT_MODULE";
    /** Acting on the world needs the pocket computer in the player's main hand or offhand. */
    public static final String NOT_HELD = "ERR_POCKET_NOT_HELD";
    /** The receiving side (a tank) is full or holds another fluid. */
    public static final String NO_SPACE = "ERR_POCKET_NO_SPACE";
    /** The player may not change the block. */
    public static final String PROTECTED = "ERR_POCKET_PROTECTED";
    /** A fluid cannot be placed there. */
    public static final String OBSTRUCTED = "ERR_POCKET_OBSTRUCTED";
    /** The pocket computer has no crafting grid (the crafting upgrade). */
    public static final String NO_CRAFTING = "ERR_POCKET_NO_CRAFTING";
    /** No recipe matches the crafting grid. */
    public static final String NO_RECIPE = "ERR_POCKET_NO_RECIPE";

    private final IPocketAccess pocket;

    public PocketAPI(IPocketAccess pocket) {
        this.pocket = pocket;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/pocket" };
    }

    /**
     * Plug a module in: search the player's inventory for an item that is one (a modem, a speaker, a compass, or any
     * item that holds items, fluids or energy: a shulker box, a tank, a battery), starting from the selected slot, then
     * the offhand. One item of the stack goes; a module already in that slot comes out into the player's inventory
     * (dropped if it is full). The module's device is attached on no side: wrap it by the name this returns.
     *
     * @param slot The module slot, from 0; the first free one if left out.
     * @return The module's device name.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer,
     *                         {@code ERR_POCKET_NOT_MODULE} if the player carries no item that is a module (another
     *                         than the one in the slot), {@code ERR_POCKET_NO_SPACE} if the pocket computer has no such
     *                         slot or no free one.
     * @see #unequipModule(String)
     * @see #getModules()
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<String> equipModule(
        @Index @IntegerValued @Range(min = 0, max = PocketBrain.MAX_MODULES - 1) Optional<Integer> slot
    ) throws ScriptException {
        var brain = brain();
        if (!(brain.getEntity() instanceof Player player)) throw noPlayer();

        var size = brain.moduleSlots();
        int index;
        if (slot.isPresent()) {
            index = slot.get();
            if (index >= size) throw noSpace("The pocket computer has no module slot " + index);
        } else {
            index = brain.moduleContents().firstFree(size);
            if (index < 0) throw noSpace("The pocket computer has no free module slot");
        }

        var target = brain.slot(index);
        var inventory = player.getInventory();
        var previous = target.getUpgrade();
        var module = findModule(inventory.items, inventory.selected, previous);
        if (module == null) module = findModule(inventory.offhand, 0, previous);
        if (module == null) throw ScriptError.state(NOT_MODULE, "Cannot find a module").exception();

        if (previous != null) storeItem(player, previous.getUpgradeItem());
        target.setUpgrade(module);
        return Outcome.done(Objects.requireNonNullElse(target.deviceId(), ""));
    }

    /**
     * Take a module out, by its device name, into the player's inventory (dropped if it is full).
     *
     * @param name The module's device name.
     * @return {@code true} once it came out; {@code false} if the pocket computer has no module of that name.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer.
     * @see #equipModule(Optional)
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> unequipModule(String name) throws ScriptException {
        var brain = brain();
        if (!(brain.getEntity() instanceof Player player)) throw noPlayer();
        var slot = brain.findModule(name);
        if (slot == null) return Outcome.nothing(false, "No module " + name);
        return unequip(player, slot);
    }

    /**
     * Take the module in a module slot out into the player's inventory (dropped if it is full).
     *
     * @param slot The module slot, from 0.
     * @return {@code true} once it came out; {@code false} if the slot is empty.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player holds the pocket computer.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> unequipModule(
        @Index @IntegerValued @Range(min = 0, max = PocketBrain.MAX_MODULES - 1) int slot
    ) throws ScriptException {
        var brain = brain();
        if (!(brain.getEntity() instanceof Player player)) throw noPlayer();
        return unequip(player, brain.slot(slot));
    }

    private static Outcome<Boolean> unequip(Player player, PocketBrain.Slot slot) {
        var previous = slot.getUpgrade();
        if (previous == null) return Outcome.nothing(false, "Nothing to unequip");
        slot.setUpgrade(null);
        storeItem(player, previous.getUpgradeItem());
        return Outcome.done(true);
    }

    /**
     * A module of the pocket computer.
     *
     * @param slot The module slot.
     * @param name The module's device name; {@code null} for a module without a device.
     * @param item The module's item ([its details][`item_details`]).
     */
    public record PocketModuleInfo(@Index int slot, @Nullable String name, Detail<ItemDetail> item) {
    }

    /**
     * The pocket computer's modules, by slot; empty slots are left out.
     *
     * @return The modules.
     * @throws ScriptException If the pocket computer is not one of CC: Polyglot's.
     * @see #equipModule(Optional)
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final List<PocketModuleInfo> getModules() throws ScriptException {
        var result = new ArrayList<PocketModuleInfo>();
        for (var slot : brain().slots()) {
            var module = slot.getUpgrade();
            if (module != null) result.add(new PocketModuleInfo(slot.index(), slot.deviceId(), ItemDetails.details(module.getUpgradeItem())));
        }
        return result;
    }

    /**
     * Which way the pocket computer faces: the way its holder looks. The pocket computer needs a compass or a wireless
     * modem (which has a compass needle inside) among its modules to know this.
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
        var hasCompass = brain.slots().stream().filter(PocketBrain.Slot::isActive).map(PocketBrain.Slot::getUpgrade)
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

    private @Nullable UpgradeData<IPocketUpgrade> findModule(NonNullList<ItemStack> inv, int start, @Nullable UpgradeData<IPocketUpgrade> previous) {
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

    private static ScriptException noSpace(String message) {
        return ScriptError.state(NO_SPACE, message).exception();
    }

    private static ScriptException noPlayer() {
        return ScriptError.state(NO_PLAYER, "Cannot find player").exception();
    }
}
