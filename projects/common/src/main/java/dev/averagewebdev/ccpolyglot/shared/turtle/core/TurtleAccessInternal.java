// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import dev.averagewebdev.ccpolyglot.shared.turtle.crafting.TurtleCrafting;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import net.minecraft.world.item.ItemStack;

/**
 * An internal version of {@link ITurtleAccess}.
 * <p>
 * This exposes additional functionality we don't want in the public API, but where we don't want access to the full
 * {@link TurtleBrain} interface.
 */
public interface TurtleAccessInternal extends ITurtleAccess {
    /**
     * Get an immutable snapshot of an item in the inventory. This is a thread-safe version of
     * {@code getInventory().getItem()}.
     *
     * @param slot The slot
     * @return The current item. This should NOT be modified.
     * @see net.minecraft.world.Container#getItem(int)
     */
    ItemStack getItemSnapshot(int slot);

    /**
     * The most Forge Energy this turtle takes in a tick, or in one call of a script; it caps every per-side charge
     * rate. The sum of the turtle's own rate (server config, per kind of turtle) and its batteries' (#133).
     *
     * @return The rate in FE/t.
     */
    int getMaxChargeRate();

    /**
     * The most Forge Energy this turtle gives out in a tick, or in one call of a script; it caps every per-side
     * discharge rate. The sum of the turtle's own rate (server config, per kind of turtle) and its batteries' (#133).
     *
     * @return The rate in FE/t.
     */
    int getMaxDischargeRate();

    /**
     * Put energy in through the turtle's sides: shared out over its own store and its batteries, each at most at its
     * rate. The per-side rate is the caller's to apply.
     *
     * @param amount   The most to put in.
     * @param simulate Only report what would go in.
     * @return What went in, or would.
     */
    int receiveEnergy(int amount, boolean simulate);

    /**
     * Take energy out through the turtle's sides: shared out over its own store and its batteries, each at most at its
     * rate. The per-side rate is the caller's to apply.
     *
     * @param amount   The most to take out.
     * @param simulate Only report what would come out.
     * @return What came out, or would.
     */
    int extractEnergy(int amount, boolean simulate);

    /**
     * The turtle's energy with its batteries, for a transaction to roll back.
     *
     * @return The turtle's energy.
     */
    TurtleEnergy getEnergy();

    /**
     * The turtle's upgrade slots (#97).
     *
     * @return Its slots.
     */
    TurtleUpgradeSlots getUpgradeSlots();

    /**
     * The turtle's module slots (#97).
     *
     * @return The module slots.
     */
    TurtleModules getModules();

    /**
     * The turtle's hands.
     *
     * @return Its hands.
     */
    TurtleHands getHands();

    /**
     * The turtle's crafting grid (#97 P3).
     *
     * @return Its crafting grid.
     */
    TurtleCrafting getCrafting();

    /**
     * The turtle's attribute values, with its upgrades (#97).
     *
     * @return Its values.
     */
    CarrierAttributeValues getAttributes();

    /**
     * Get the maximum Forge Energy a turtle-relative {@code side} will accept per tick (passive charging).
     *
     * @param side The turtle-relative side.
     * @return The charge rate in FE/t; {@code 0} means charging is disabled on that side.
     */
    int getChargeRate(ComputerSide side);

    /**
     * Set the maximum Forge Energy a turtle-relative {@code side} will accept per tick.
     *
     * @param side The turtle-relative side.
     * @param rate The charge rate in FE/t; {@code 0} disables charging on that side.
     */
    void setChargeRate(ComputerSide side, int rate);

    /**
     * Get the maximum Forge Energy a turtle-relative {@code side} will emit per tick (passive discharging).
     *
     * @param side The turtle-relative side.
     * @return The discharge rate in FE/t; {@code 0} means discharging is disabled on that side.
     */
    int getDischargeRate(ComputerSide side);

    /**
     * Set the maximum Forge Energy a turtle-relative {@code side} will emit per tick.
     *
     * @param side The turtle-relative side.
     * @param rate The discharge rate in FE/t; {@code 0} disables discharging on that side.
     */
    void setDischargeRate(ComputerSide side, int rate);

    /**
     * Get how much fluid a block next to a turtle-relative {@code side} may put into the module in slot
     * {@code tank} per operation.
     *
     * @param tank The module slot of the fluid item.
     * @param side The turtle-relative side.
     * @return The fill rate in mB/t; {@code 0} means that side cannot fill this tank.
     */
    int getFluidFillRate(int tank, ComputerSide side);

    /**
     * Set how much fluid a block next to a turtle-relative {@code side} may put into the module in slot
     * {@code tank} per operation. The rates of a module slot go back to the defaults whenever its module changes.
     *
     * @param tank The module slot of the fluid item.
     * @param side The turtle-relative side.
     * @param rate The fill rate in mB/t; {@code 0} closes that side.
     */
    void setFluidFillRate(int tank, ComputerSide side, int rate);

    /**
     * Get how much fluid a block next to a turtle-relative {@code side} may take out of the module in slot
     * {@code tank} per operation.
     *
     * @param tank The module slot of the fluid item.
     * @param side The turtle-relative side.
     * @return The drain rate in mB/t; {@code 0} means that side cannot drain this tank.
     */
    int getFluidDrainRate(int tank, ComputerSide side);

    /**
     * Set how much fluid a block next to a turtle-relative {@code side} may take out of the module in slot
     * {@code tank} per operation.
     *
     * @param tank The module slot of the fluid item.
     * @param side The turtle-relative side.
     * @param rate The drain rate in mB/t; {@code 0} closes that side.
     */
    void setFluidDrainRate(int tank, ComputerSide side, int rate);

    /**
     * The kind of turtle (normal or advanced): its colour and terminal.
     *
     * @return The turtle's family.
     */
    ComputerFamily getFamily();

    /**
     * The turtle's tier, which its upgrade slots, inventory and attributes start from.
     *
     * @return The turtle's tier.
     */
    CarrierTier getTier();

    /**
     * The turtle's burner: its energy slot and flame.
     *
     * @return The burner.
     */
    TurtleBurner getBurner();
}
