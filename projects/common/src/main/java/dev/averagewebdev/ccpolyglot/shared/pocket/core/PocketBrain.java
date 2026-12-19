// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.impl.AbstractUpgradeHolder;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.network.client.PocketComputerDataMessage;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworking;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerWatcher;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Holds additional state for a pocket computer: its module and upgrade slots (#97), the
 * {@linkplain IPocketAccess#getLight() light colour} and the {@linkplain IPocketAccess#getColour() colour}.
 * <p>
 * This state is read when the brain is created, and written back to the holding item stack when the holding entity is
 * ticked (see {@link #updateItem(ItemStack)}).
 * <p>
 * A module is a pocket upgrade ({@link IPocketUpgrade}) in a module slot, its device attached to the computer on none
 * of its sides, under its device id. Each module slot is the {@link IPocketAccess} its module sees; the brain itself is
 * the first one's, as {@link dev.averagewebdev.ccpolyglot.api.component.ComputerComponents#POCKET} hands it out.
 */
public final class PocketBrain implements IPocketAccess {
    /** The most module slots a pocket computer can have (the attribute's maximum). */
    public static final int MAX_MODULES = 32;

    private final PocketServerComputer computer;

    private PocketHolder holder;
    private Vec3 position;

    private boolean dirty = false;
    private final Slot[] modules = new Slot[MAX_MODULES];
    private final PocketUpgradeSlots upgrades;
    private final PocketCrafting crafting = new PocketCrafting(this);
    private final CarrierTier tier;
    private int colour = -1;
    private int lightColour = -1;
    private final PlayerWatcher playerWatcher = new PlayerWatcher();
    private boolean autoCharge;

    public PocketBrain(
        PocketHolder holder, CarrierTier tier, PocketModuleContents modules, ItemContainerContents upgrades,
        ItemContainerContents crafting, int colour, ServerComputer.Properties properties
    ) {
        this.tier = tier;
        this.computer = new PocketServerComputer(this, holder, properties);
        this.holder = holder;
        this.position = holder.pos();
        for (var slot = 0; slot < MAX_MODULES; slot++) this.modules[slot] = new Slot(slot, modules.get(slot));
        this.upgrades = new PocketUpgradeSlots(this);
        this.upgrades.load(upgrades);
        this.crafting.grid().load(crafting);
        this.colour = colour;
    }

    /**
     * The pocket computer's tier, which its item gives.
     *
     * @return The tier.
     */
    public CarrierTier tier() {
        return tier;
    }

    /**
     * A module slot.
     *
     * @param slot The slot, from 0.
     * @return The slot.
     * @throws IndexOutOfBoundsException If the slot is not below {@link #MAX_MODULES}.
     */
    public Slot slot(int slot) {
        return modules[slot];
    }

    /**
     * Every module slot up to {@link #MAX_MODULES}, also those the pocket computer has no longer.
     *
     * @return The slots, by number.
     */
    public List<Slot> slots() {
        return Arrays.asList(modules);
    }

    /**
     * The module slots the pocket computer has now.
     *
     * @return The number of slots.
     */
    public int moduleSlots() {
        return Math.min(MAX_MODULES, upgrades.attributes().getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get()));
    }

    /**
     * The highest filled module slot plus one: the slots a lower {@link #moduleSlots()} would leave filled.
     *
     * @return The number of slots in use.
     */
    public int usedModuleSlots() {
        for (var slot = MAX_MODULES; slot > 0; slot--) {
            if (modules[slot - 1].upgrade != null) return slot;
        }
        return 0;
    }

    /**
     * The module slot whose device has this id.
     *
     * @param deviceId The device's id.
     * @return The slot, or {@code null}.
     */
    public @Nullable Slot findModule(String deviceId) {
        for (var slot : modules) {
            if (deviceId.equals(slot.deviceId)) return slot;
        }
        return null;
    }

    /**
     * The modules, as the pocket computer's item keeps them.
     *
     * @return The contents.
     */
    public PocketModuleContents moduleContents() {
        var contents = PocketModuleContents.EMPTY;
        for (var slot : modules) {
            var upgrade = slot.getUpgrade();
            if (upgrade != null) contents = contents.with(slot.index, upgrade);
        }
        return contents;
    }

    /**
     * The pocket computer's upgrade slots.
     *
     * @return The upgrades.
     */
    public PocketUpgradeSlots upgrades() {
        return upgrades;
    }

    /**
     * The crafting grid, which the crafting upgrade brings.
     *
     * @return The grid.
     */
    public PocketCrafting crafting() {
        return crafting;
    }

    /**
     * Whether the charger upgrade charges the items in the player's hands every tick. Not saved: off again when the
     * computer restarts or the charger is removed.
     *
     * @return Whether it does.
     */
    public boolean isAutoCharge() {
        return autoCharge;
    }

    public void setAutoCharge(boolean autoCharge) {
        this.autoCharge = autoCharge;
    }

    /**
     * Get the corresponding pocket computer for this brain.
     *
     * @return The pocket computer.
     */
    public PocketServerComputer computer() {
        return computer;
    }

    /**
     * What this pocket computer last saw of the player carrying it, for the player events (#104 P6).
     *
     * @return The watcher.
     */
    public PlayerWatcher playerWatcher() {
        return playerWatcher;
    }

    /**
     * Who holds the pocket computer now.
     *
     * @return The holder.
     */
    public PocketHolder holder() {
        return holder;
    }

    /**
     * Update the position and holder for this computer.
     *
     * @param newHolder The new holder
     */
    public void updateHolder(PocketHolder newHolder) {
        position = newHolder.pos();
        computer.setPosition(newHolder.level(), newHolder.blockPos());

        var oldHolder = this.holder;
        if (holder.equals(newHolder)) return;
        holder = newHolder;

        // If a new player has picked it up then rebroadcast the terminal to them
        var oldPlayer = oldHolder instanceof PocketHolder.PlayerHolder p ? p.entity() : null;
        if (newHolder instanceof PocketHolder.PlayerHolder player && player.entity() != oldPlayer) {
            ServerNetworking.sendToPlayer(new PocketComputerDataMessage(computer, true), player.entity());
        }
    }

    /**
     * Write back properties of the pocket brain to the item.
     *
     * @param stack The pocket computer stack to update.
     * @return Whether the item was changed.
     */
    public boolean updateItem(ItemStack stack) {
        if (!dirty) return false;
        this.dirty = false;

        stack.set(DataComponents.DYED_COLOR, colour == -1 ? null : new DyedItemColor(colour, false));
        var modules = moduleContents();
        stack.set(ModRegistry.DataComponents.POCKET_MODULES.get(), modules.isEmpty() ? null : modules);
        var upgrades = this.upgrades.contents();
        stack.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), upgrades.equals(ItemContainerContents.EMPTY) ? null : upgrades);
        var grid = crafting.grid().contents();
        stack.set(ModRegistry.DataComponents.POCKET_CRAFTING.get(), grid.equals(ItemContainerContents.EMPTY) ? null : grid);
        return true;
    }

    /**
     * Take over a change made to the item of an equipment module from outside, while the computer was not looking (an
     * energy item in a module, charged through the pocket computer's item by a charger).
     *
     * @param stack The pocket computer's item.
     */
    public void updateFromItem(ItemStack stack) {
        if (dirty) return;

        var stored = PocketModuleContents.of(stack);
        var changed = false;
        for (var slot : modules) changed |= slot.updateFromItem(stored.get(slot.index));
        // The items are the same as the stack's again, so there is nothing to write back.
        if (changed) dirty = false;
    }

    /**
     * Take the modules, upgrades and crafting grid of the item, after it was crafted with new ones.
     *
     * @param stack The pocket computer's item.
     */
    public void loadFromItem(ItemStack stack) {
        var stored = PocketModuleContents.of(stack);
        upgrades.load(stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY));
        crafting.grid().load(stack.getOrDefault(ModRegistry.DataComponents.POCKET_CRAFTING.get(), ItemContainerContents.EMPTY));
        for (var slot : modules) slot.setUpgrade(stored.get(slot.index));
        refreshDevices();
    }

    /**
     * Create the devices of the modules again.
     */
    public void invalidatePeripherals() {
        for (var slot : modules) slot.invalidatePeripheral();
    }

    /**
     * Called every server tick while the pocket computer is held: the upgrades' hooks, the devices of the module slots
     * that came or went, the modules' own updates.
     */
    public void tick() {
        upgrades.tick();
        refreshDevices();
        var size = moduleSlots();
        for (var slot = 0; slot < size; slot++) {
            var module = modules[slot];
            var upgrade = module.getUpgrade();
            if (upgrade != null) upgrade.upgrade().update(module.access(), module.device);
        }
    }

    /** The pocket computer was removed: tell the upgrades' hooks. */
    public void unload() {
        upgrades.unload();
    }

    void upgradesChanged() {
        dirty = true;
        refreshDevices();
    }

    void craftingChanged() {
        dirty = true;
    }

    /** Attach the modules in slots the pocket computer has, detach those in slots it lost. */
    private void refreshDevices() {
        var size = moduleSlots();
        for (var slot : modules) {
            var wanted = slot.upgrade != null && slot.index < size;
            if (wanted != slot.plugged) slot.invalidatePeripheral();
        }
    }

    @Override
    public ServerLevel getLevel() {
        return computer.getLevel();
    }

    @Override
    public Vec3 getPosition() {
        // This method can be called from off-thread, and so we must use the cached position rather than rereading
        // from the holder.
        return position;
    }

    /**
     * The yaw and pitch of the pocket computer's holder, in degrees. Must be called on the server thread.
     *
     * @return The yaw and the pitch.
     */
    public Vec2 getRotation() {
        return new Vec2(holder.yaw(), holder.pitch());
    }

    @Override
    public @Nullable Entity getEntity() {
        return holder instanceof PocketHolder.EntityHolder entity && holder.isValid(computer) ? entity.entity() : null;
    }

    @Override
    public int getColour() {
        return colour;
    }

    @Override
    public void setColour(int colour) {
        if (this.colour == colour) return;
        dirty = true;
        this.colour = colour;
    }

    @Override
    public int getLight() {
        return lightColour;
    }

    @Override
    public void setLight(int colour) {
        if (colour < 0 || colour > 0xFFFFFF) colour = -1;
        lightColour = colour;
    }

    @Override
    public DataComponentPatch getUpgradeData() {
        return modules[0].getUpgradeData();
    }

    @Override
    public void setUpgradeData(DataComponentPatch data) {
        modules[0].setUpgradeData(data);
    }

    @Override
    public void invalidatePeripheral() {
        modules[0].invalidatePeripheral();
    }

    @Override
    public @Nullable UpgradeData<IPocketUpgrade> getUpgrade() {
        return modules[0].getUpgrade();
    }

    @Override
    public @Nullable UpgradeHandle<IPocketUpgrade> getUpgradeHandle() {
        return modules[0].getUpgradeHandle();
    }

    /**
     * Set the module in the first module slot, also updating the item stack.
     * <p>
     * Note this method is not thread safe - it must be called from the server thread.
     *
     * @param upgrade The new module, may be {@code null}.
     */
    @Override
    public void setUpgrade(@Nullable UpgradeData<IPocketUpgrade> upgrade) {
        modules[0].setUpgrade(upgrade);
    }

    /**
     * A module slot of the pocket computer, as the {@link IPocketAccess} its module sees. Everything but the module is
     * the pocket computer's.
     */
    public final class Slot implements IPocketAccess {
        private final int index;
        private @Nullable UpgradeHolder upgrade;
        private boolean plugged;
        private @Nullable IPeripheral device;
        private @Nullable String deviceId;

        private Slot(int index, @Nullable UpgradeData<IPocketUpgrade> upgrade) {
            this.index = index;
            this.upgrade = upgrade == null ? null : new UpgradeHolder(this, upgrade);
        }

        /**
         * The slot's number.
         *
         * @return The slot, from 0.
         */
        public int index() {
            return index;
        }

        public PocketBrain brain() {
            return PocketBrain.this;
        }

        /**
         * The access the slot's module sees: the brain itself for the first slot.
         *
         * @return The access.
         */
        public IPocketAccess access() {
            return index == 0 ? PocketBrain.this : this;
        }

        /**
         * The module's device, while it is attached.
         *
         * @return The device, or {@code null}.
         */
        public @Nullable IPeripheral device() {
            return device;
        }

        /**
         * The id the module's device is attached under.
         *
         * @return The id, or {@code null} while no device is attached.
         */
        public @Nullable String deviceId() {
            return deviceId;
        }

        /**
         * Whether the module in this slot is in use: the pocket computer has the slot and the slot holds a module.
         *
         * @return Whether it is.
         */
        public boolean isActive() {
            return upgrade != null && index < moduleSlots();
        }

        private boolean updateFromItem(@Nullable UpgradeData<IPocketUpgrade> stored) {
            var upgrade = this.upgrade;
            if (upgrade == null || !(upgrade.getUpgrade() instanceof PocketEquipment)) return false;
            if (stored == null || stored == upgrade.getUpgradeData() || stored.holder() != upgrade.getUpgradeHolder()) return false;

            var item = stored.getUpgradeItem();
            if (ItemStack.isSameItemSameComponents(item, upgrade.getItem()) || !upgrade.getUpgrade().isUpgradeItem(item)) return false;
            upgrade.getHandle().setItem(item);
            return true;
        }

        @Override
        public ServerLevel getLevel() {
            return PocketBrain.this.getLevel();
        }

        @Override
        public Vec3 getPosition() {
            return PocketBrain.this.getPosition();
        }

        @Override
        public @Nullable Entity getEntity() {
            return PocketBrain.this.getEntity();
        }

        @Override
        public int getColour() {
            return PocketBrain.this.getColour();
        }

        @Override
        public void setColour(int colour) {
            PocketBrain.this.setColour(colour);
        }

        @Override
        public int getLight() {
            return PocketBrain.this.getLight();
        }

        @Override
        public void setLight(int colour) {
            PocketBrain.this.setLight(colour);
        }

        @Override
        public DataComponentPatch getUpgradeData() {
            var upgrade = this.upgrade;
            return upgrade == null ? DataComponentPatch.EMPTY : upgrade.getData();
        }

        @Override
        public void setUpgradeData(DataComponentPatch data) {
            var upgrade = this.upgrade;
            if (upgrade == null || upgrade.getData().equals(data)) return;

            upgrade.setData(data);
            // An upgrade that keeps the item it was equipped with stores its data (a device id) beside it.
            if (!(upgrade.getUpgrade() instanceof PocketEquipment)) upgrade.recomputeItem();
            dirty = true;
        }

        /**
         * Create the module's device again and attach it under its id, or detach it when the slot is empty or one the
         * pocket computer no longer has.
         */
        @Override
        public void invalidatePeripheral() {
            var upgrade = this.upgrade;
            var created = upgrade == null || index >= moduleSlots() ? null : upgrade.getUpgrade().createPeripheral(access());
            plugged = upgrade != null && index < moduleSlots();

            if (deviceId != null) computer.setDevice(deviceId, null);
            device = created;
            deviceId = null;
            if (created == null) return;

            var ids = ServerContext.get(Objects.requireNonNull(getLevel().getServer())).deviceIds();
            var id = deviceId = ids.upgradeId(getUpgradeData(), created, this::setUpgradeData);
            computer.setDevice(id, created);
        }

        @Override
        public @Nullable UpgradeData<IPocketUpgrade> getUpgrade() {
            var upgrade = this.upgrade;
            return upgrade == null ? null : upgrade.getUpgradeData();
        }

        @Override
        public @Nullable UpgradeHandle<IPocketUpgrade> getUpgradeHandle() {
            var upgrade = this.upgrade;
            return upgrade == null ? null : upgrade.getHandle();
        }

        @Override
        public void setUpgrade(@Nullable UpgradeData<IPocketUpgrade> upgrade) {
            if (Objects.equals(getUpgrade(), upgrade)) return;

            this.upgrade = upgrade == null ? null : new UpgradeHolder(this, upgrade);
            dirty = true;
            invalidatePeripheral();
        }
    }

    private final class UpgradeHolder extends AbstractUpgradeHolder<IPocketUpgrade> {
        private final Slot slot;

        UpgradeHolder(Slot slot, UpgradeData<IPocketUpgrade> upgrade) {
            super(upgrade);
            this.slot = slot;
        }

        @Override
        protected void requireValid() {
            if (slot.upgrade != this) throw new IllegalStateException("Upgrade is no longer present");
        }

        @Override
        protected void setChanged() {
            dirty = true;
        }

        @Override
        protected void remove() {
            slot.setUpgrade(null);
        }
    }
}
