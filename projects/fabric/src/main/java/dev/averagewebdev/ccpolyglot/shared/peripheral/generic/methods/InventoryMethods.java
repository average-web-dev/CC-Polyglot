// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import com.google.common.annotations.VisibleForTesting;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedSlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Inventory methods for Fabric's {@link Storage}s of {@link ItemVariant}s. Storages without slots (a bundle) are
 * treated as having one slot per stack they hold.
 * <p>
 * The generic peripheral system doesn't (currently) support generics, and so we need to wrap this in a
 * {@link StorageWrapper} box.
 */
public final class InventoryMethods extends AbstractInventoryMethods<InventoryMethods.StorageWrapper> {
    public InventoryMethods(MinecraftServer registries) {
        super(registries.registryAccess());
    }

    @VisibleForTesting
    InventoryMethods(HolderLookup.Provider registries) {
        super(registries);
    }

    /**
     * Wrapper over a {@link Storage}.
     */
    public static final class StorageWrapper {
        private final Storage<ItemVariant> storage;
        private final FabricItemContainer container;

        public StorageWrapper(Storage<ItemVariant> storage) {
            this.storage = storage;
            this.container = new FabricItemContainer(storage);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof StorageWrapper other)) return false;

            var otherStorage = other.storage;

            /*
             Equality for inventory storage isn't really defined, and most of the time falls back to reference
             equality.
              - Vanilla inventories are exposed via ContainerStorage - the creation of this is cached, so will be
                the same object.
              - Double chests are combined into a CombinedSlottedStorage. We check the parts are equal.
            */
            if (
                storage instanceof CombinedSlottedStorage<?, ?> cs && storage.getClass() == otherStorage.getClass()
                    && cs.parts.equals(((CombinedStorage<?, ?>) otherStorage).parts)
            ) {
                return true;
            }

            return storage.equals(otherStorage);
        }

        @Override
        public int hashCode() {
            return storage instanceof CombinedSlottedStorage<?, ?> cs ? cs.parts.hashCode() : storage.hashCode();
        }
    }

    @Override
    protected ItemContainer getContainer(StorageWrapper inventory) {
        return inventory.container;
    }

    @Override
    public @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        return container(peripheral);
    }

    /**
     * Find the {@link ItemContainer} of a peripheral, as {@link #getContainer(IPeripheral)} does.
     *
     * @param peripheral The peripheral.
     * @return Its container, or {@code null} if it is not an inventory.
     */
    public static @Nullable ItemContainer container(IPeripheral peripheral) {
        // An equipped item's target is its carrier (the turtle), whose own inventory is not the item's.
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.items();
        var storage = extractHandler(peripheral);
        return storage == null ? null : new FabricItemContainer(storage);
    }

    public static @Nullable StorageWrapper extractContainer(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var storage = extractContainerImpl(level, pos, state, blockEntity, direction);
        return storage == null ? null : new StorageWrapper(storage);
    }

    @SuppressWarnings("NullAway") // FIXME: Doesn't cope with @Nullable type parameter.
    private static @Nullable Storage<ItemVariant> extractContainerImpl(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var internal = ItemStorage.SIDED.find(level, pos, state, blockEntity, null);
        if (internal != null) return internal;

        return direction != null ? ItemStorage.SIDED.find(level, pos, state, blockEntity, direction) : null;
    }

    public static @Nullable Storage<ItemVariant> extractHandler(IPeripheral peripheral) {
        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;
        if (!(peripheral.getTarget() instanceof BlockEntity blockEntity) || blockEntity.isRemoved()) return null;

        var level = blockEntity.getLevel();
        if (level == null) return null;
        return extractContainerImpl(level, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
    }
}
