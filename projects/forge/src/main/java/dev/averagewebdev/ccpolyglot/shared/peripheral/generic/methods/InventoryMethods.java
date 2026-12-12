// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import com.google.common.annotations.VisibleForTesting;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.ForgeItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.util.CapabilityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.jspecify.annotations.Nullable;

/**
 * Inventory methods for Forge's {@link ResourceHandler}.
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
     * Wrapper over an item {@link ResourceHandler}: the generic peripheral system doesn't (currently) support
     * generics.
     *
     * @param storage The item handler.
     */
    public record StorageWrapper(ResourceHandler<ItemResource> storage) {
    }

    @Override
    protected ItemContainer getContainer(StorageWrapper inventory) {
        return new ForgeItemContainer(inventory.storage());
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
        var handler = extractHandler(peripheral);
        return handler == null ? null : new ForgeItemContainer(handler);
    }

    public static @Nullable StorageWrapper extractContainer(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var storage = CapabilityUtil.getCapability(level, Capabilities.Item.BLOCK, pos, state, blockEntity, direction);
        return storage == null ? null : new StorageWrapper(storage);
    }

    public static @Nullable ResourceHandler<ItemResource> extractHandler(IPeripheral peripheral) {
        var object = peripheral.getTarget();
        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;

        if (object instanceof BlockEntity blockEntity) {
            if (blockEntity.isRemoved()) return null;

            var level = blockEntity.getLevel();
            if (!(level instanceof ServerLevel serverLevel)) return null;

            var result = CapabilityUtil.getCapability(serverLevel, Capabilities.Item.BLOCK, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
            if (result != null) return result;
        }

        if (object instanceof Container container) return VanillaContainerWrapper.of(container);
        return null;
    }
}
