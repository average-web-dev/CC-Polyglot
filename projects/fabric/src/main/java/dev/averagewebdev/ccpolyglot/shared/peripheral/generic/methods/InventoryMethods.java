// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

<<<<<<< HEAD
=======
import com.google.common.annotations.VisibleForTesting;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.lua.LuaException;
import dev.averagewebdev.ccpolyglot.api.lua.LuaFunction;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
<<<<<<< HEAD
=======
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
    private final HolderLookup.Provider registries;

    public InventoryMethods(MinecraftServer registries) {
        this.registries = registries.registryAccess();
    }

    @VisibleForTesting
    InventoryMethods(HolderLookup.Provider registries) {
        this.registries = registries;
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
              - Vanilla inventories are exposed via InventoryStorage - the creation of this is cached, so will be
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
<<<<<<< HEAD
    public @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        // An equipped item's target is its carrier (the turtle), whose own inventory is not the item's.
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.items();
        var storage = extractHandler(peripheral);
        return storage == null ? null : new FabricItemContainer(storage);
=======
    @LuaFunction(mainThread = true)
    public Map<Integer, Map<String, ?>> list(StorageWrapper inventory) {
        Map<Integer, Map<String, ?>> result = new HashMap<>();
        var slots = inventory.storage().getSlots();
        var size = slots.size();
        for (var i = 0; i < size; i++) {
            var stack = toStack(slots.get(i));
            if (!stack.isEmpty()) {
                result.put(i + 1, VanillaDetailRegistries.ITEM_STACK.getBasicDetails(registries, stack));
            }
        }

        return result;
    }

    @Override
    @Nullable
    @LuaFunction(mainThread = true)
    public Map<String, ?> getItemDetail(StorageWrapper inventory, int slot) throws LuaException {
        assertBetween(slot, 1, inventory.storage().getSlotCount(), "Slot out of range (%s)");

        var stack = toStack(inventory.storage().getSlot(slot - 1));
        return stack.isEmpty() ? null : VanillaDetailRegistries.ITEM_STACK.getDetails(registries, stack);
    }

    @Override
    @LuaFunction(mainThread = true)
    public long getItemLimit(StorageWrapper inventory, int slot) throws LuaException {
        assertBetween(slot, 1, inventory.storage().getSlotCount(), "Slot out of range (%s)");
        return inventory.storage().getSlot(slot - 1).getCapacity();
    }

    @Override
    @LuaFunction(mainThread = true)
    public int pushItems(
        StorageWrapper from, IComputerAccess computer,
        String toName, int fromSlot, Optional<Integer> limit, Optional<Integer> toSlot
    ) throws LuaException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(toName);
        if (location == null) throw new LuaException("Target '" + toName + "' does not exist");

        var to = extractHandler(location);
        if (to == null) throw new LuaException("Target '" + toName + "' is not an inventory");

        var fromStorage = from.storage();

        // Validate slots
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        assertBetween(fromSlot, 1, fromStorage.getSlotCount(), "From slot out of range (%s)");
        if (toSlot.isPresent()) assertBetween(toSlot.get(), 1, to.getSlots().size(), "To slot out of range (%s)");

        if (actualLimit <= 0) return 0;
        return moveItem(fromStorage, fromSlot - 1, to, toSlot.orElse(0) - 1, actualLimit);
    }

    @Override
    @LuaFunction(mainThread = true)
    public int pullItems(
        StorageWrapper to, IComputerAccess computer,
        String fromName, int fromSlot, Optional<Integer> limit, Optional<Integer> toSlot
    ) throws LuaException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(fromName);
        if (location == null) throw new LuaException("Source '" + fromName + "' does not exist");

        var toStorage = to.storage();

        var from = extractHandler(location);
        if (from == null) throw new LuaException("Source '" + fromName + "' is not an inventory");

        // Validate slots
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        assertBetween(fromSlot, 1, from.getSlots().size(), "From slot out of range (%s)");
        if (toSlot.isPresent()) assertBetween(toSlot.get(), 1, toStorage.getSlotCount(), "To slot out of range (%s)");

        if (actualLimit <= 0) return 0;
        return moveItem(from, fromSlot - 1, toStorage, toSlot.orElse(0) - 1, actualLimit);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
