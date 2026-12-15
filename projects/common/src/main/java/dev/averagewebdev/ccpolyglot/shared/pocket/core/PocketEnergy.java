// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.GenericTurtleTool;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A pocket computer's energy (#133): the sum of its batteries, the items with an energy capability equipped in its
 * slots (not tools). It has no store of its own. Energy is shared out by capacity ({@link EnergyPool}), and while the
 * pocket computer ticks the batteries are evened out at their rates.
 * <p>
 * TODO(#97): the slots become module slots.
 */
public final class PocketEnergy {
    private PocketEnergy() {
    }

    /**
     * Whether an equipped item counts as a battery: it is no tool. The energy capability is the caller's to check.
     *
     * @param item The equipped item.
     * @return Whether it may be a battery.
     */
    public static boolean mayBeBattery(ItemStack item) {
        return !item.isEmpty() && !GenericTurtleTool.isTool(item);
    }

    /**
     * The batteries of a running pocket computer, by module slot.
     *
     * @param brain The pocket computer.
     * @return Their energy.
     */
    public static List<EnergyHandle> batteries(PocketBrain brain) {
        var batteries = new ArrayList<EnergyHandle>(2);
        for (var slot : brain.slots()) {
            var handle = slot.getUpgradeHandle();
            if (handle == null || !slot.isActive() || !(handle.getUpgrade() instanceof PocketEquipment)) continue;
            var reference = reference(handle);
            if (!mayBeBattery(reference.get())) continue;
            var energy = PlatformHelper.get().getEnergyStorage(reference);
            if (energy != null) batteries.add(energy);
        }
        return batteries;
    }

    /**
     * The batteries of a running pocket computer as one.
     *
     * @param brain The pocket computer.
     * @return Their energy, or {@code null} if it carries none.
     */
    public static @Nullable EnergyHandle of(PocketBrain brain) {
        var batteries = batteries(brain);
        return batteries.isEmpty() ? null : EnergyPool.handle(batteries);
    }

    /**
     * The batteries of a pocket computer's item as stores, by module slot: what a charger charges when the pocket computer
     * itself is charged. Changes are written into the stack. Not for use inside a transaction (Fabric): reading is.
     *
     * @param pocket The pocket computer's item, a stack of one.
     * @return The stores.
     */
    public static List<EnergyPool.Store> itemStores(ItemStack pocket) {
        var stores = new ArrayList<EnergyPool.Store>(2);
        for (var equipped : PocketEquipment.equippedAll(pocket, PocketEnergy::mayBeBattery)) {
            var reference = new PlatformHelper.ItemReference() {
                private ItemStack item = equipped.item();

                @Override
                public ItemStack get() {
                    return item;
                }

                @Override
                public void set(ItemStack item) {
                    this.item = item;
                    PocketEquipment.setEquippedItem(pocket, equipped.slot(), item);
                }
            };
            var energy = PlatformHelper.get().getEnergyStorage(reference);
            if (energy != null) stores.add(EnergyPool.of(energy));
        }
        return stores;
    }

    /**
     * Even out the fill ratios of the batteries, each at its rate. Called every tick on the server.
     *
     * @param brain The pocket computer.
     */
    public static void evenOut(PocketBrain brain) {
        var batteries = batteries(brain);
        var count = batteries.size();
        if (count < 2) return;

        var levels = new long[count];
        var capacities = new long[count];
        var inLimits = new long[count];
        var outLimits = new long[count];
        for (var i = 0; i < count; i++) {
            var battery = batteries.get(i);
            levels[i] = battery.getEnergyStored();
            capacities[i] = battery.getMaxEnergyStored();
            inLimits[i] = battery.receiveEnergy(Integer.MAX_VALUE, true);
            outLimits[i] = battery.extractEnergy(Integer.MAX_VALUE, true);
        }
        for (var move : EnergyPool.planEvenOut(levels, capacities, inLimits, outLimits)) {
            EnergyPool.move(EnergyPool.of(batteries.get(move.from())), EnergyPool.of(batteries.get(move.to())), move.amount());
        }
    }

    /**
     * A reference to an upgrade's item, read once: the platform changes it in place and hands it back.
     *
     * @param handle The upgrade.
     * @return The reference.
     */
    public static PlatformHelper.ItemReference reference(UpgradeHandle<?> handle) {
        return new PlatformHelper.ItemReference() {
            private ItemStack item = handle.getItem();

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
}
