// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * A charger on a pocket computer. It charges the items of the player carrying the pocket computer, or takes energy
 * from them, through the energy item equipped in the pocket computer's other slot: it stores no energy itself.
 * <p>
 * Slots are the player's inventory: 0–8 the hotbar, 9–35 the rest, 36–39 the armour (feet to head) and 40 the offhand
 * (from 1 in Lua). Only the player carrying the pocket computer, and only while the server's {@code pocket.player_access}
 * is not {@code off}.
 *
 * @cc.module charger
 */
public final class PocketChargerPeripheral implements IPeripheral {
    /** The type of the peripheral. */
    public static final String TYPE = "charger";

    /** The error code when the pocket computer carries no energy item to charge from. */
    public static final String NO_ENERGY = "ERR_NO_ENERGY";

    /** The last slot of a player's inventory, the offhand. */
    private static final int LAST_SLOT = Inventory.SLOT_OFFHAND;

    private final IPocketAccess pocket;
    private boolean autoCharge;

    PocketChargerPeripheral(IPocketAccess pocket) {
        this.pocket = pocket;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    /**
     * Charge an item of the carrying player from the pocket computer's energy item.
     *
     * @param slot  The player's slot.
     * @param limit The most energy to move. Defaults to as much as both items allow.
     * @return The energy moved, {@code 0} if nothing moved (an empty slot, an item that holds no energy or is full, an
     * empty energy item, the pocket computer itself).
     * @throws ScriptException {@code EPERM} if the server's {@code pocket.player_access} is {@code off},
     *                         {@code ERR_POCKET_NO_PLAYER} if no player carries the pocket computer,
     *                         {@code ERR_NO_ENERGY} if the pocket computer carries no energy item, or the limit is not
     *                         positive.
     */
    @ScriptFunction(mainThread = true)
    public int chargePlayerItem(@Index @IntegerValued @Range(min = 0, max = LAST_SLOT) int slot, Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var player = player();
        var source = energy();
        var target = playerItem(player, slot);
        return target == null ? 0 : EnergyHandle.move(source, target, max);
    }

    /**
     * Take energy from an item of the carrying player into the pocket computer's energy item.
     *
     * @param slot  The player's slot.
     * @param limit The most energy to move. Defaults to as much as both items allow.
     * @return The energy moved, {@code 0} if nothing moved (an empty slot, an item that holds no energy or is empty, a
     * full energy item, the pocket computer itself).
     * @throws ScriptException {@code EPERM} if the server's {@code pocket.player_access} is {@code off},
     *                         {@code ERR_POCKET_NO_PLAYER} if no player carries the pocket computer,
     *                         {@code ERR_NO_ENERGY} if the pocket computer carries no energy item, or the limit is not
     *                         positive.
     */
    @ScriptFunction(mainThread = true)
    public int dischargePlayerItem(@Index @IntegerValued @Range(min = 0, max = LAST_SLOT) int slot, Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var player = player();
        var target = energy();
        var source = playerItem(player, slot);
        return source == null ? 0 : EnergyHandle.move(source, target, max);
    }

    /**
     * Charge the items in the carrying player's hands every tick, as much as they and the pocket computer's energy item
     * allow. Off until switched on; off again when the charger is unequipped or the computer restarts.
     *
     * @param enabled Whether to charge.
     * @throws ScriptException {@code EPERM} if the server's {@code pocket.player_access} is {@code off}.
     */
    @ScriptFunction(mainThread = true)
    public void setAutoCharge(boolean enabled) throws ScriptException {
        if (enabled) checkAccess();
        autoCharge = enabled;
    }

    /**
     * Whether the items in the carrying player's hands are charged every tick.
     *
     * @return Whether auto charging is on.
     */
    @ScriptFunction(mainThread = true)
    public boolean isAutoCharge() {
        return autoCharge;
    }

    /**
     * Charge the items in the carrying player's hands, if auto charging is on. Called every tick.
     */
    void update() {
        if (!autoCharge || Config.pocketPlayerAccess == PlayerAccessLevel.OFF) return;
        if (!(pocket.getEntity() instanceof Player player)) return;
        var source = findEnergy();
        if (source == null) return;

        for (var slot : new int[]{ player.getInventory().selected, Inventory.SLOT_OFFHAND }) {
            var target = playerItem(player, slot);
            if (target != null) EnergyHandle.move(source, target, Integer.MAX_VALUE);
        }
    }

    private Player player() throws ScriptException {
        checkAccess();
        if (!(pocket.getEntity() instanceof Player player)) {
            throw ScriptError.state(PocketAPI.NO_PLAYER, "Cannot find player").exception();
        }
        return player;
    }

    private EnergyHandle energy() throws ScriptException {
        var energy = findEnergy();
        if (energy == null) {
            throw ScriptError.state(NO_ENERGY, "The pocket computer carries no energy item").exception();
        }
        return energy;
    }

    /**
     * The pocket computer's energy: the energy item equipped in another slot, top before bottom.
     * <p>
     * TODO(#97): temporary second pocket slot.
     *
     * @return The energy item, or {@code null} if there is none.
     */
    private @Nullable EnergyHandle findEnergy() {
        var brain = brain();
        if (brain == null) return null;
        for (var slot : brain.slots()) {
            if (slot.access() == pocket) continue;
            var handle = slot.getUpgradeHandle();
            if (handle == null || !(handle.getUpgrade() instanceof PocketEquipment)) continue;
            var energy = PlatformHelper.get().getEnergyStorage(reference(handle));
            if (energy != null) return energy;
        }
        return null;
    }

    private static PlatformHelper.ItemReference reference(UpgradeHandle<?> handle) {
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

    private @Nullable PocketBrain brain() {
        if (pocket instanceof PocketBrain brain) return brain;
        return pocket instanceof PocketBrain.Slot slot ? slot.brain() : null;
    }

    private @Nullable EnergyHandle playerItem(Player player, int slot) {
        var inventory = player.getInventory();
        var stack = inventory.getItem(slot);
        if (stack.isEmpty() || isPocket(stack)) return null;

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

    // The pocket computer is itself an energy item through its equipment: never charge it from itself.
    private boolean isPocket(ItemStack stack) {
        var brain = brain();
        return brain != null && PocketComputerItem.isServerComputer(brain.computer(), stack);
    }

    private static void checkAccess() throws ScriptException {
        if (Config.pocketPlayerAccess == PlayerAccessLevel.OFF) {
            throw ScriptError.of(
                ScriptError.Kind.PERMISSION, "EPERM",
                "EPERM: operation not permitted, the server does not let pocket computers reach into players"
            ).exception();
        }
    }

    private static int checkLimit(Optional<Integer> limit) throws ScriptException {
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");
        return actualLimit;
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof PocketChargerPeripheral charger && charger.pocket == pocket;
    }

    @Override
    public Object getTarget() {
        return pocket;
    }
}
