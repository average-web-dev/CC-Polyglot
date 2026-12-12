// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import com.google.auto.service.AutoService;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.media.IMedia;
import dev.averagewebdev.ccpolyglot.api.media.MediaLookup;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElement;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElementLookup;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.EnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.FluidMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.InventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleFluidStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralLookup;
import dev.averagewebdev.ccpolyglot.impl.Peripherals;
import dev.averagewebdev.ccpolyglot.mixin.ArgumentTypeInfosAccessor;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
=======
import dev.averagewebdev.ccpolyglot.shared.CCPolyglot;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.shared.config.ConfigFile;
import dev.averagewebdev.ccpolyglot.shared.network.container.ContainerData;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleStackStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedSlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import team.reborn.energy.api.EnergyStorage;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
<<<<<<< HEAD
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
=======
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@AutoService(PlatformHelper.class)
public class PlatformHelperImpl implements PlatformHelper {
    @Override
    public boolean isModLoaded(String id) {
        return FabricLoader.getInstance().isModLoaded(id);
    }

    @Override
    public ConfigFile.Builder createConfigBuilder() {
        return new FabricConfigFile.Builder();
    }

    @SuppressWarnings("unchecked")
    private static <T> Registry<T> getRegistry(ResourceKey<Registry<T>> id) {
        var registry = (Registry<T>) BuiltInRegistries.REGISTRY.getValue(id.identifier());
        if (registry == null) throw new IllegalArgumentException("Unknown registry " + id);
        return registry;
    }

    @Override
    public <T> RegistrationHelper<T> createRegistrationHelper(ResourceKey<Registry<T>> registry) {
        return new RegistrationHelperImpl<>(getRegistry(registry));
    }

    @Override
    public <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>, I extends ArgumentTypeInfo<A, T>> I registerArgumentTypeInfo(Class<A> klass, I info) {
        ArgumentTypeInfosAccessor.classMap().put(klass, info);
        return info;
    }

    @Override
    public <C extends AbstractContainerMenu, T extends ContainerData> MenuType<C> createMenuType(StreamCodec<RegistryFriendlyByteBuf, T> codec, ContainerData.Factory<C, T> factory) {
        return new ExtendedMenuType<>(factory::create, codec);
    }

    @Override
    public void openMenu(Player player, Component title, MenuConstructor menu, ContainerData data) {
        player.openMenu(new WrappedMenuProvider<>(title, menu, data));
    }

    @Override
    public ComponentAccess<IPeripheral> createPeripheralAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        return new PeripheralAccessImpl(owner);
    }

    @Override
    public ComponentAccess<WiredElement> createWiredElementAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        return new ComponentAccessImpl<>(owner, WiredElementLookup.get());
    }

    @Override
    public boolean hasWiredElementIn(Level level, BlockPos pos, Direction direction) {
        return WiredElementLookup.get().find(level, pos.relative(direction), direction.getOpposite()) != null;
    }

    @Override
<<<<<<< HEAD
    public ItemContainer wrapContainer(Container container) {
        return new FabricItemContainer(InventoryStorage.of(container, null));
=======
    public ContainerTransfer.Slotted wrapContainer(Container container) {
        return FabricContainerTransfer.of(ContainerStorage.of(container, null));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    public ItemContainer wrapContainerRotated(Container container, int offset) {
        return FabricItemContainer.rotated(InventoryStorage.of(container, null), offset);
    }

    @Override
    public @Nullable ItemContainer getContainer(ServerLevel level, BlockPos pos, Direction side) {
        var storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage != null) return new FabricItemContainer(storage);

        var entity = InventoryUtil.getEntityContainer(level, pos, side);
<<<<<<< HEAD
        return entity == null ? null : new FabricItemContainer(InventoryStorage.of(entity, side));
    }

    @Override
    public @Nullable ItemContainer getContainer(ItemReference item) {
        var stackStorage = new ItemReferenceStorage(item);
        var storage = ItemStorage.ITEM.find(stackStorage.stack, ContainerItemContext.ofSingleSlot(stackStorage));
        if (storage == null) return null;
        if (storage instanceof SlottedStorage<?> slotted) {
            @SuppressWarnings("unchecked")
            var slots = ((SlottedStorage<ItemVariant>) slotted).getSlots().stream().map(EmptySlotCapacity::new).toList();
            return new FabricItemContainer(new CombinedSlottedStorage<>(slots));
        }
        return new FabricItemContainer(storage);
    }

    /**
     * Fabric's item container storage (a shulker box) gives an empty slot the capacity of the empty stack (1), so an
     * insert into it moves one item. This inserts the rest once the slot holds the item.
     */
    private record EmptySlotCapacity(SingleSlotStorage<ItemVariant> slot) implements SingleSlotStorage<ItemVariant> {
        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            var inserted = slot.insert(resource, maxAmount, transaction);
            if (inserted > 0 && inserted < maxAmount) inserted += slot.insert(resource, maxAmount - inserted, transaction);
            return inserted;
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            return slot.extract(resource, maxAmount, transaction);
        }

        @Override
        public boolean isResourceBlank() {
            return slot.isResourceBlank();
        }

        @Override
        public ItemVariant getResource() {
            return slot.getResource();
        }

        @Override
        public long getAmount() {
            return slot.getAmount();
        }

        @Override
        public long getCapacity() {
            return slot.isResourceBlank() ? Item.DEFAULT_MAX_STACK_SIZE : slot.getCapacity();
        }
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(ItemReference item) {
        var stackStorage = new ItemReferenceStorage(item);
        var storage = FluidStorage.ITEM.find(stackStorage.stack, ContainerItemContext.ofSingleSlot(stackStorage));
        return storage == null ? null : new FabricFluidContainer(storage);
    }

    /**
     * The fluid storage of an item, which stores what a transaction made of the item on its final commit.
     *
     * @param item The item.
     * @return The item's fluid storage, or {@code null} if it holds no fluids.
     */
    public static @Nullable Storage<FluidVariant> itemFluidStorage(ItemReference item) {
        var stackStorage = new ItemReferenceStorage(item);
        return FluidStorage.ITEM.find(stackStorage.stack, ContainerItemContext.ofSingleSlot(stackStorage));
    }

    /**
     * The energy storage of an item, which stores what a transaction made of the item on its final commit.
     *
     * @param item The item.
     * @return The item's energy storage, or {@code null} if it holds no energy.
     */
    public static @Nullable EnergyStorage itemEnergyStorage(ItemReference item) {
        var stackStorage = new ItemReferenceStorage(item);
        return EnergyStorage.ITEM.find(stackStorage.stack, ContainerItemContext.ofSingleSlot(stackStorage));
    }

    /**
     * The item an equipped item's device holds, for a block's device that names it: its target is the carrier (the
     * turtle), whose own storages are not the item's.
     *
     * @param equipment The equipped item's device.
     * @return A reference to the item, or {@code null} if it is no longer equipped.
     */
    public static @Nullable ItemReference equippedItem(EquipmentPeripheral equipment) {
        try {
            return equipment.item().reference();
        } catch (ScriptException e) {
            return null;
        }
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(ServerLevel level, BlockPos pos, Direction side) {
        var storage = FluidStorage.SIDED.find(level, pos, side);
        return storage == null ? null : new FabricFluidContainer(storage);
    }

    private static final class ItemReferenceStorage extends SingleStackStorage {
        private final ItemReference reference;
        private ItemStack stack;

        private ItemReferenceStorage(ItemReference reference) {
            this.reference = reference;
            this.stack = reference.get();
        }

        @Override
        protected ItemStack getStack() {
            return stack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        protected void onFinalCommit() {
            // The current stack may be temporarily set to invalid values (e.g. the empty stack when swapping the item).
            // We only update the reference after a final commit.
            reference.set(stack);
        }
=======
        return entity == null ? null : FabricContainerTransfer.of(ContainerStorage.of(entity, side));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    public RecipeIngredients getRecipeIngredients() {
        return new RecipeIngredients(
            ConventionalItemTags.REDSTONE_DUSTS,
            ConventionalItemTags.STRINGS,
            ConventionalItemTags.LEATHERS,
            ConventionalItemTags.GLASS_PANES,
            ConventionalItemTags.GOLD_INGOTS,
            ConventionalItemTags.STORAGE_BLOCKS_GOLD,
            ConventionalItemTags.IRON_INGOTS,
            ConventionalItemTags.DYES,
            ConventionalItemTags.ENDER_PEARLS,
            ConventionalItemTags.WOODEN_CHESTS
        );
    }

    @Override
    public List<TagKey<Item>> getDyeTags() {
        return List.of(
            ConventionalItemTags.WHITE_DYES,
            ConventionalItemTags.ORANGE_DYES,
            ConventionalItemTags.MAGENTA_DYES,
            ConventionalItemTags.LIGHT_BLUE_DYES,
            ConventionalItemTags.YELLOW_DYES,
            ConventionalItemTags.LIME_DYES,
            ConventionalItemTags.PINK_DYES,
            ConventionalItemTags.GRAY_DYES,
            ConventionalItemTags.LIGHT_GRAY_DYES,
            ConventionalItemTags.CYAN_DYES,
            ConventionalItemTags.PURPLE_DYES,
            ConventionalItemTags.BLUE_DYES,
            ConventionalItemTags.BROWN_DYES,
            ConventionalItemTags.GREEN_DYES,
            ConventionalItemTags.RED_DYES,
            ConventionalItemTags.BLACK_DYES
        );
    }

    @Override
    public int getBurnTime(MinecraftServer server, ItemStack stack) {
        return server.fuelValues().burnDuration(stack);
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(Level level, BlockPos pos, Direction side) {
        var storage = EnergyStorage.SIDED.find(level, pos, side);
        return storage == null ? null : new FabricEnergyHandle(storage);
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(ItemReference item) {
        var stackStorage = new ItemReferenceStorage(item);
        var storage = EnergyStorage.ITEM.find(stackStorage.stack, ContainerItemContext.ofSingleSlot(stackStorage));
        return storage == null ? null : new FabricEnergyHandle(storage);
    }

    @Override
    public @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.items();
        return new InventoryMethods().getContainer(peripheral);
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.fluids();
        var storage = FluidMethods.extractHandler(peripheral);
        return storage == null ? null : storage.container();
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.energy();
        var storage = EnergyMethods.extractHandler(peripheral);
        return storage == null ? null : new FabricEnergyHandle(storage);
    }

    /**
     * A Tech Reborn {@link EnergyStorage} as an {@link EnergyHandle}.
     */
    private record FabricEnergyHandle(EnergyStorage storage) implements EnergyHandle {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            try (var tx = Transaction.openOuter()) {
                var inserted = storage.insert(amount, tx);
                if (!simulate) tx.commit();
                return (int) inserted;
            }
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            try (var tx = Transaction.openOuter()) {
                var extracted = storage.extract(amount, tx);
                if (!simulate) tx.commit();
                return (int) extracted;
            }
        }

        @Override
        public long getEnergyStored() {
            return storage.getAmount();
        }

        @Override
        public long getMaxEnergyStored() {
            return storage.getCapacity();
        }

        @Override
        public boolean canReceive() {
            return storage.supportsInsertion();
        }

        @Override
        public boolean canExtract() {
            return storage.supportsExtraction();
        }
    }

    @Override
    public CreativeModeTab.Builder newCreativeModeTab() {
        return FabricCreativeModeTab.builder();
    }

    @Override
    public @Nullable ItemStackTemplate getCraftingRemainingItem(ItemStack stack) {
        return stack.getCraftingRemainder();
    }

    @Override
    public boolean onNotifyNeighbour(Level level, BlockPos pos, BlockState block, Direction direction) {
        return true;
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel world, GameProfile name) {
        return new FakePlayer(world, name);
    }

    @Override
    public InteractionResult canAttackEntity(ServerPlayer player, Entity entity) {
        return AttackEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, entity, null);
    }

    @Override
    public boolean interactWithFluidBlock(Player player, InteractionHand hand, Level level, BlockPos pos, Direction side) {
        var storage = FluidStorage.SIDED.find(level, pos, side);
        return storage != null && FluidStorageUtil.interactWithFluidStorage(storage, player, hand);
    }

    @Override
    public boolean interactWithTurtleTanks(Player player, InteractionHand hand, TurtleAccessInternal turtle) {
        return FluidStorageUtil.interactWithFluidStorage(new TurtleFluidStorage(turtle, null, true), player, hand);
    }

    @Override
    public boolean interactWithEntity(ServerPlayer player, EntityHitResult hit) {
        var entity = hit.getEntity();
        return UseEntityCallback.EVENT.invoker().interact(player, entity.level(), InteractionHand.MAIN_HAND, entity, hit).consumesAction()
            || player.interactOn(entity, InteractionHand.MAIN_HAND, hit.getLocation().subtract(entity.position())).consumesAction();
    }

    @Override
    public UseOnResult useOn(ServerPlayer player, ItemStack stack, BlockHitResult hit) {
        var result = UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, hit);
        if (result != InteractionResult.PASS) return new UseOnResult.Handled(result);
        return new UseOnResult.Continue(true, true);
    }

    @Override
    @SuppressWarnings("NullAway") // NullAway doesn't like the null here.
    public @Nullable IMedia getMedia(ItemStack stack) {
        return MediaLookup.get().find(stack, null);
    }

    @Override
<<<<<<< HEAD
    public @Nullable Map<String, DeviceIds.Stored> getDeviceIds(BlockEntity entity) {
        return entity.getAttached(DeviceIdAttachment.DEVICE_IDS);
    }

    @Override
    public void setDeviceIds(BlockEntity entity, @Nullable Map<String, DeviceIds.Stored> ids) {
        entity.setAttached(DeviceIdAttachment.DEVICE_IDS, ids);
=======
    public ClickEvent createOpenFolderAction(Path path) {
        return new ClickEvent.RunCommand(
            "/" + CCPolyglot.CLIENT_OPEN_FOLDER + " " + StringArgumentType.escapeIfRequired(path.toAbsolutePath().toString())
        );
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    private static final class RegistrationHelperImpl<T> implements RegistrationHelper<T> {
        private final Registry<T> registry;
        private final List<RegistryEntryImpl<? extends T>> entries = new ArrayList<>();

        private RegistrationHelperImpl(Registry<T> registry) {
            this.registry = registry;
        }

        @Override
        public <U extends T> RegistryEntry<U> register(String name, Supplier<U> create) {
            var entry = new RegistryEntryImpl<>(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name), create);
            entries.add(entry);
            return entry;
        }

        @Override
        public void register() {
            for (var entry : entries) entry.register(registry);
        }
    }

    private static final class RegistryEntryImpl<T> implements RegistryEntry<T> {
        private final Identifier id;
        private final Supplier<T> supplier;
        private @Nullable T instance;

        RegistryEntryImpl(Identifier id, Supplier<T> supplier) {
            this.id = id;
            this.supplier = supplier;
        }

        void register(Registry<? super T> registry) {
            Registry.register(registry, id, instance = supplier.get());
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public T get() {
            if (instance == null) throw new IllegalStateException(id + " has not been constructed yet");
            return instance;
        }
    }

    private record WrappedMenuProvider<T extends ContainerData>(
        Component title, MenuConstructor menu, T data
    ) implements ExtendedMenuProvider<T> {
        @Nullable
        @Override
        public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
            return menu.createMenu(id, inventory, player);
        }

        @Override
        public Component getDisplayName() {
            return title;
        }

        @Override
        public T getScreenOpeningData(ServerPlayer player) {
            return data;
        }
    }

    private static class ComponentAccessImpl<T> implements ComponentAccess<T> {
        private final BlockEntity owner;
        private final BlockApiLookup<T, Direction> lookup;
        @SuppressWarnings({ "unchecked", "rawtypes" })
        final BlockApiCache<T, Direction>[] caches = new BlockApiCache[6];

        private ComponentAccessImpl(BlockEntity owner, BlockApiLookup<T, Direction> lookup) {
            this.owner = owner;
            this.lookup = lookup;
        }

        @Nullable
        @Override
        public T get(Direction direction) {
            var cache = caches[direction.ordinal()];
            if (cache == null) {
                cache = caches[direction.ordinal()] = BlockApiCache.create(lookup, getLevel(), owner.getBlockPos().relative(direction));
            }

            return cache.find(direction.getOpposite());
        }

        private ServerLevel getLevel() {
            return Objects.requireNonNull((ServerLevel) owner.getLevel(), "Block entity is not in a level");
        }
    }

    private static final class PeripheralAccessImpl extends ComponentAccessImpl<IPeripheral> {
        private PeripheralAccessImpl(BlockEntity owner) {
            super(owner, PeripheralLookup.get());
        }

        @Nullable
        @Override
        public IPeripheral get(Direction direction) {
            var result = super.get(direction);
            if (result != null) return result;

            var cache = caches[direction.ordinal()];
            return Peripherals.getGenericPeripheral(cache.getLevel(), cache.getPos(), direction.getOpposite(), cache.getBlockEntity());
        }
    }
}
