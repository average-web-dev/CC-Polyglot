// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.world.item.ItemStack;

/**
 * An item equipped on a turtle or pocket computer ({@link EquipmentCarrier}), as the target of the {@code inventory},
 * {@code fluid_storage} and {@code energy_storage} methods of its device.
 * <p>
 * The object stays the same while the item is equipped. Every access looks at a copy of the item as it is now and
 * stores what the access made of it back into the carrier's upgrade, so the item's contents, fluid and energy are saved
 * with the carrier, and go with the item when it is unequipped.
 */
public final class EquippedItem {
    private final EquipmentCarrier carrier;
    private final UpgradeHandle<?> handle;

    EquippedItem(EquipmentCarrier carrier, UpgradeHandle<?> handle) {
        this.carrier = carrier;
        this.handle = handle;
    }

    public EquipmentCarrier carrier() {
        return carrier;
    }

    UpgradeHandle<?> handle() {
        return handle;
    }

    /**
     * Whether a device is this item. Every access reads and writes its own copy of the item, so a move from the item
     * into itself must go through one container, or one copy overwrites the other and what was moved is lost (#124).
     *
     * @param device The other device of a move.
     * @return Whether it is this item's device.
     */
    public boolean isDevice(IPeripheral device) {
        return device instanceof EquipmentPeripheral equipment && equipment.item().handle == handle;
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

    public static ScriptException notEquipped() {
        return new ScriptException("Item is no longer equipped");
    }
}
