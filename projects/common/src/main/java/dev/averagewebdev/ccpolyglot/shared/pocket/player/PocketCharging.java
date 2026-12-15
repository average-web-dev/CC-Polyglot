// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketUpgradeSlots;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeCarrier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The charger upgrade (#97): a pocket computer with it charges the carrying player's items from its batteries, by slot
 * ({@code player.chargeItem}) or the hands every tick while auto charging is on.
 */
public final class PocketCharging {
    private PocketCharging() {
    }

    /**
     * The charger's hook: charges the hands while auto charging is on.
     */
    public static final class Hook implements UpgradeHook {
        @Override
        public void update(UpgradeCarrier carrier, int slot, ItemStack item) {
            if (carrier instanceof PocketUpgradeSlots slots) autoCharge(slots.brain());
        }

        @Override
        public void detached(UpgradeCarrier carrier, int slot, ItemStack item) {
            if (carrier instanceof PocketUpgradeSlots slots && !hasCharger(slots.brain())) slots.brain().setAutoCharge(false);
        }
    }

    /**
     * Whether a pocket computer has the charger upgrade.
     *
     * @param brain The pocket computer.
     * @return Whether it has.
     */
    public static boolean hasCharger(PocketBrain brain) {
        return brain.upgrades().hasHook(ModRegistry.UpgradeHooks.CHARGER.get());
    }

    /**
     * Move energy between the pocket computer's batteries and an item of the carrying player.
     *
     * @param brain  The pocket computer.
     * @param player The player carrying it.
     * @param slot   The player's slot.
     * @param charge Whether to charge the item (else to take energy from it).
     * @param limit  The most energy to move.
     * @return The energy moved; {@code 0} for an empty slot, an item without energy, the pocket computer itself.
     */
    public static int move(PocketBrain brain, Player player, int slot, boolean charge, int limit) {
        var energy = energy(brain);
        var item = playerItem(brain, player, slot);
        if (energy == null || item == null) return 0;
        return charge ? EnergyHandle.move(energy, item, limit) : EnergyHandle.move(item, energy, limit);
    }

    /**
     * The pocket computer's energy: the sum of its batteries (#133).
     *
     * @param brain The pocket computer.
     * @return The batteries as one, or {@code null} if there is none.
     */
    public static @Nullable EnergyHandle energy(PocketBrain brain) {
        return PocketEnergy.of(brain);
    }

    private static void autoCharge(PocketBrain brain) {
        if (!brain.isAutoCharge() || Config.pocketPlayerAccess == PlayerAccessLevel.OFF) return;
        if (!(brain.getEntity() instanceof Player player)) return;
        var source = energy(brain);
        if (source == null) return;

        for (var slot : new int[]{ player.getInventory().selected, Inventory.SLOT_OFFHAND }) {
            var target = playerItem(brain, player, slot);
            if (target != null) EnergyHandle.move(source, target, Integer.MAX_VALUE);
        }
    }

    private static @Nullable EnergyHandle playerItem(PocketBrain brain, Player player, int slot) {
        var inventory = player.getInventory();
        var stack = inventory.getItem(slot);
        // The pocket computer is itself an energy item through its batteries: never charge it from itself.
        if (stack.isEmpty() || PocketComputerItem.isServerComputer(brain.computer(), stack)) return null;

        return PlatformHelper.get().getEnergyStorage(new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return inventory.getItem(slot);
            }

            @Override
            public void set(ItemStack stack) {
                inventory.setItem(slot, stack);
                inventory.setChanged();
            }
        });
    }
}
