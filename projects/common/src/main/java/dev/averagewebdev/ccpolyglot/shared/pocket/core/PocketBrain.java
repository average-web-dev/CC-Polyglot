// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.impl.AbstractUpgradeHolder;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.network.client.PocketComputerDataMessage;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworking;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerWatcher;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Holds additional state for a pocket computer. This includes pocket computer upgrade,
 * {@linkplain IPocketAccess#getLight() light colour} and {@linkplain IPocketAccess#getColour() colour}.
 * <p>
 * This state is read when the brain is created, and written back to the holding item stack when the holding entity is
 * ticked (see {@link #updateItem(ItemStack)}).
 * <p>
 * The brain is the {@link IPocketAccess} of the top upgrade; the bottom one has its own ({@link #slot(PocketSide)}).
 * TODO(#97): temporary second pocket slot.
 */
public final class PocketBrain implements IPocketAccess {
    private final PocketServerComputer computer;

    private PocketHolder holder;
    private Vec3 position;

    private boolean dirty = false;
    private final Slot top;
    private final Slot bottom;
    private int colour = -1;
    private int lightColour = -1;
    private final PlayerWatcher playerWatcher = new PlayerWatcher();

    public PocketBrain(
        PocketHolder holder, @Nullable UpgradeData<IPocketUpgrade> top, @Nullable UpgradeData<IPocketUpgrade> bottom,
        int colour, ServerComputer.Properties properties
    ) {
        this.computer = new PocketServerComputer(this, holder, properties);
        this.holder = holder;
        this.position = holder.pos();
        this.top = new Slot(PocketSide.TOP, top);
        this.bottom = new Slot(PocketSide.BOTTOM, bottom);
        this.colour = colour;
    }

    /**
     * The access of an upgrade slot: the brain itself for the top one.
     * <p>
     * TODO(#97): temporary second pocket slot.
     *
     * @param side The slot.
     * @return Its access.
     */
    public Slot slot(PocketSide side) {
        return side == PocketSide.TOP ? top : bottom;
    }

    /**
     * The slots, top first.
     *
     * @return Both slots.
     */
    public List<Slot> slots() {
        return List.of(top, bottom);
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
        for (var slot : slots()) slot.side.set(stack, slot.getUpgrade());
        return true;
    }

    /**
     * Take over a change made to the item of the equipped upgrade from outside, while the computer was not looking (an
     * energy item equipped on the pocket computer, charged through the pocket computer's item by a charger).
     *
     * @param stack The pocket computer's item.
     */
    public void updateFromItem(ItemStack stack) {
        if (dirty) return;
        var changed = false;
        for (var slot : slots()) changed |= slot.updateFromItem(stack);
        // The items are the same as the stack's again, so there is nothing to write back.
        if (changed) dirty = false;
    }

    /**
     * Create the devices of both slots.
     */
    public void invalidatePeripherals() {
        for (var slot : slots()) slot.invalidatePeripheral();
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
        return top.getUpgradeData();
    }

    @Override
    public void setUpgradeData(DataComponentPatch data) {
        top.setUpgradeData(data);
    }

    @Override
    public void invalidatePeripheral() {
        top.invalidatePeripheral();
    }

    @Override
    public @Nullable UpgradeData<IPocketUpgrade> getUpgrade() {
        return top.getUpgrade();
    }

    @Override
    public @Nullable UpgradeHandle<IPocketUpgrade> getUpgradeHandle() {
        return top.getUpgradeHandle();
    }

    /**
     * Set the upgrade for this pocket computer, also updating the item stack.
     * <p>
     * Note this method is not thread safe - it must be called from the server thread.
     *
     * @param upgrade The new upgrade to set it to, may be {@code null}.
     */
    @Override
    public void setUpgrade(@Nullable UpgradeData<IPocketUpgrade> upgrade) {
        top.setUpgrade(upgrade);
    }

    /**
     * An upgrade slot of the pocket computer, as the {@link IPocketAccess} its upgrade sees. Everything but the upgrade
     * is the pocket computer's.
     * <p>
     * TODO(#97): temporary second pocket slot.
     */
    public final class Slot implements IPocketAccess {
        private final PocketSide side;
        private @Nullable UpgradeHolder upgrade;

        private Slot(PocketSide side, @Nullable UpgradeData<IPocketUpgrade> upgrade) {
            this.side = side;
            this.upgrade = upgrade == null ? null : new UpgradeHolder(this, upgrade);
        }

        public PocketSide side() {
            return side;
        }

        public PocketBrain brain() {
            return PocketBrain.this;
        }

        /**
         * The access its upgrade sees: the brain for the top slot, this slot for the bottom one.
         *
         * @return The access.
         */
        public IPocketAccess access() {
            return side == PocketSide.TOP ? PocketBrain.this : this;
        }

        private boolean updateFromItem(ItemStack stack) {
            var upgrade = this.upgrade;
            if (upgrade == null || !(upgrade.getUpgrade() instanceof PocketEquipment)) return false;

            var stored = side.get(stack);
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

        @Override
        public void invalidatePeripheral() {
            var peripheral = upgrade == null ? null : upgrade.getUpgrade().createPeripheral(access());
            computer.setPeripheral(side.computerSide(), peripheral);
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
