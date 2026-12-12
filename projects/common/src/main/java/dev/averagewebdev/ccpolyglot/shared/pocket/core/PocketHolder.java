// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.util.BlockEntityHelpers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
<<<<<<< HEAD
import net.minecraft.world.level.block.LecternBlock;
=======
import net.minecraft.world.item.ItemStack;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.world.phys.Vec3;

/**
 * An object that holds a pocket computer item.
 */
public sealed interface PocketHolder {
    /**
     * The level this holder is in.
     *
     * @return The holder's level.
     */
    ServerLevel level();

    /**
     * The position of this holder.
     *
     * @return The position of this holder.
     */
    Vec3 pos();

    /**
     * Which way this holder looks, horizontally: the yaw in degrees as Minecraft counts it (0 is south, 90 west).
     *
     * @return The holder's yaw.
     */
    float yaw();

    /**
     * How far this holder looks up or down: the pitch in degrees as Minecraft counts it (-90 is up, 90 down).
     *
     * @return The holder's pitch.
     */
    float pitch();

    /**
     * The block position of this holder.
     *
     * @return The position of this holder.
     */
    BlockPos blockPos();

    /**
     * Get the current pocket computer stack.
     *
     * @param computer The owning computer.
     * @return The found stack. This is empty if no valid stack is found.
     */
    ItemStack getStack(ServerComputer computer);

    /**
     * Determine if this holder is still valid for a particular computer.
     *
     * @param computer The current computer.
     * @return Whether this holder is valid.
     */
    default boolean isValid(ServerComputer computer) {
        return !getStack(computer).isEmpty();
    }

    /**
     * Mark the pocket computer item as having changed.
     */
    void setChanged();

    /**
     * Whether the terminal is visible to all players in range, and so should be broadcast to everyone.
     *
     * @return Whether to send the terminal.
     */
    default boolean isTerminalAlwaysVisible() {
        return false;
    }

    /**
     * An {@link Entity} holding a pocket computer.
     */
    sealed interface EntityHolder extends PocketHolder {
        /**
         * Get the entity holding this pocket computer.
         *
         * @return The holding entity.
         */
        Entity entity();

        @Override
        default ServerLevel level() {
            return (ServerLevel) entity().level();
        }

        @Override
        default Vec3 pos() {
            return entity().getEyePosition();
        }

        @Override
        default float yaw() {
            return entity().getYRot();
        }

        @Override
        default float pitch() {
            return entity().getXRot();
        }

        @Override
        default BlockPos blockPos() {
            return entity().blockPosition();
        }
    }

    /**
     * A pocket computer in a player's slot.
     *
     * @param entity The current player.
     * @param slot   The slot the pocket computer is in.
     */
    record PlayerHolder(ServerPlayer entity, int slot) implements EntityHolder {
        @Override
        public ItemStack getStack(ServerComputer computer) {
            if (!entity().isAlive()) return ItemStack.EMPTY;

            var item = entity().getInventory().getItem(this.slot());
            return PocketComputerItem.isServerComputer(computer, item) ? item : ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            entity.getInventory().setChanged();
        }
    }

    /**
     * A pocket computer in a {@link LivingEntity}'s slot.
     *
     * @param entity The current player.
     * @param slot   The slot the pocket computer is in.
     */
    record LivingEntityHolder(LivingEntity entity, EquipmentSlot slot) implements EntityHolder {
        @Override
        public ItemStack getStack(ServerComputer computer) {
            if (!entity().isAlive()) return ItemStack.EMPTY;

            var item = entity().getItemBySlot(this.slot());
            return PocketComputerItem.isServerComputer(computer, item) ? item : ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            // TODO: What can we do?
        }
    }

    /**
     * A pocket computer in an {@link ItemEntity}.
     *
     * @param entity The item entity.
     */
    record ItemEntityHolder(ItemEntity entity) implements EntityHolder {
        @Override
        public ItemStack getStack(ServerComputer computer) {
            if (!entity().isAlive()) return ItemStack.EMPTY;

            var item = entity().getItem();
            return PocketComputerItem.isServerComputer(computer, item) ? item : ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            entity.setItem(entity.getItem().copy());
        }
    }

    /**
     * A pocket computer in a {@link CustomLecternBlockEntity}.
     *
     * @param lectern The lectern holding this item.
     */
    record LecternHolder(CustomLecternBlockEntity lectern) implements PocketHolder {
        @Override
        public ServerLevel level() {
            return (ServerLevel) lectern.getLevel();
        }

        @Override
        public Vec3 pos() {
            return Vec3.atCenterOf(lectern.getBlockPos());
        }

        // The way someone reading at the lectern looks.
        @Override
        public float yaw() {
            return lectern.getBlockState().getValue(LecternBlock.FACING).getOpposite().toYRot();
        }

        @Override
        public float pitch() {
            return 0;
        }

        @Override
        public BlockPos blockPos() {
            return lectern.getBlockPos();
        }

        @Override
        public ItemStack getStack(ServerComputer computer) {
            if (lectern.isRemoved()) return ItemStack.EMPTY;

            var item = lectern.getItem();
            return PocketComputerItem.isServerComputer(computer, item) ? item : ItemStack.EMPTY;
        }

        @Override
        public void setChanged() {
            BlockEntityHelpers.updateBlock(lectern());
        }

        @Override
        public boolean isTerminalAlwaysVisible() {
            return true;
        }
    }
}
