// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.world.item.ItemStack;

/**
 * An item equipped on one side of a turtle, as the target of the {@code inventory}, {@code fluid_storage} and
 * {@code energy_storage} methods of its device.
 * <p>
 * The object stays the same while the item is equipped. Every access looks at a copy of the item as it is now and
 * stores what the access made of it back into the turtle's upgrade, so the item's contents, fluid and energy are saved
 * with the turtle, and go with the item when it is unequipped.
 */
public final class EquippedItem {
    private final ITurtleAccess turtle;
    private final TurtleSide side;
    private final UpgradeHandle<ITurtleUpgrade> handle;

    EquippedItem(ITurtleAccess turtle, TurtleSide side, UpgradeHandle<ITurtleUpgrade> handle) {
        this.turtle = turtle;
        this.side = side;
        this.handle = handle;
    }

    public ITurtleAccess turtle() {
        return turtle;
    }

    public TurtleSide side() {
        return side;
    }

    UpgradeHandle<ITurtleUpgrade> handle() {
        return handle;
    }

    /**
     * A reference to a copy of the item. Setting it stores the item in the turtle's upgrade.
     *
     * @return The reference.
     * @throws ScriptException If the item is no longer equipped.
     */
    public PlatformHelper.ItemReference reference() throws ScriptException {
        ItemStack stack;
        try {
            stack = handle.getItem();
        } catch (IllegalStateException e) {
            throw notEquipped();
        }

        return new PlatformHelper.ItemReference() {
            private ItemStack item = stack;

            @Override
            public ItemStack get() {
                return item;
            }

            @Override
            public void set(ItemStack stack) {
                item = stack;
                handle.setItem(stack);
            }
        };
    }

    /**
     * The items of the equipped item.
     *
     * @return The items.
     * @throws ScriptException If the item is no longer equipped.
     */
    public ItemContainer items() throws ScriptException {
        var container = PlatformHelper.get().getContainer(reference());
        if (container == null) throw new ScriptException("Equipped item holds no items");
        return container;
    }

    /**
     * The fluids of the equipped item.
     *
     * @return The fluids.
     * @throws ScriptException If the item is no longer equipped.
     */
    public FluidContainer fluids() throws ScriptException {
        var container = PlatformHelper.get().getFluidContainer(reference());
        if (container == null) throw new ScriptException("Equipped item holds no fluids");
        return container;
    }

    /**
     * The energy of the equipped item.
     *
     * @return The energy storage.
     * @throws ScriptException If the item is no longer equipped.
     */
    public EnergyHandle energy() throws ScriptException {
        var storage = PlatformHelper.get().getEnergyStorage(reference());
        if (storage == null) throw new ScriptException("Equipped item holds no energy");
        return storage;
    }

    static ScriptException notEquipped() {
        return new ScriptException("Item is no longer equipped");
    }
}
