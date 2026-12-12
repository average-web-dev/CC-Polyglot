// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import com.google.auto.service.AutoService;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.ArgumentType;
import dev.averagewebdev.ccpolyglot.CCPolyglot;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.media.IMedia;
import dev.averagewebdev.ccpolyglot.api.media.MediaCapability;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElement;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElementCapability;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralCapability;
import dev.averagewebdev.ccpolyglot.impl.Peripherals;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.EnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.FluidMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.InventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleFluidHandler;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigFile;
import dev.averagewebdev.ccpolyglot.shared.network.container.ContainerData;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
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
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.context.UseOnContext;
<<<<<<< HEAD
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.EventHooks;
<<<<<<< HEAD
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@AutoService(PlatformHelper.class)
public class PlatformHelperImpl implements PlatformHelper {
    @Override
    public boolean isModLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    @Override
    public ConfigFile.Builder createConfigBuilder() {
        return new ForgeConfigFile.Builder();
    }

    @Override
    public <T> RegistrationHelper<T> createRegistrationHelper(ResourceKey<Registry<T>> registry) {
        return new RegistrationHelperImpl<>(DeferredRegister.create(registry, CCPolyglotAPI.MOD_ID));
    }

    @Override
    public <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>, I extends ArgumentTypeInfo<A, T>> I registerArgumentTypeInfo(Class<A> klass, I info) {
        return ArgumentTypeInfos.registerByClass(klass, info);
    }

    @Override
    public <C extends AbstractContainerMenu, T extends ContainerData> MenuType<C> createMenuType(StreamCodec<RegistryFriendlyByteBuf, T> codec, ContainerData.Factory<C, T> factory) {
        return IMenuTypeExtension.create((id, player, data) -> factory.create(id, player, codec.decode(data)));
    }

    @Override
    public void openMenu(Player player, Component title, MenuConstructor menu, ContainerData data) {
        player.openMenu(new SimpleMenuProvider(menu, title), data::toBytes);
    }

    @Override
    public void invalidateComponent(BlockEntity owner) {
        owner.invalidateCapabilities();
    }

    @Override
    public ComponentAccess<IPeripheral> createPeripheralAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        return new PeripheralAccess(owner, invalidate);
    }

    @Override
    public ComponentAccess<WiredElement> createWiredElementAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        return new ComponentAccessImpl<>(owner, WiredElementCapability.get(), invalidate);
    }

    @Override
    public boolean hasWiredElementIn(Level level, BlockPos pos, Direction direction) {
        if (!level.isLoaded(pos)) return false;
        return level.getCapability(WiredElementCapability.get(), pos.relative(direction), direction.getOpposite()) != null;
    }

    @Override
<<<<<<< HEAD
    public ItemContainer wrapContainer(Container container) {
        return new ForgeItemContainer(new InvWrapper(container));
    }

    @Override
    public ItemContainer wrapContainerRotated(Container container, int offset) {
        return ForgeItemContainer.rotated(new InvWrapper(container), offset);
=======
    public ContainerTransfer.Slotted wrapContainer(Container container) {
        return new ForgeContainerTransfer(VanillaContainerWrapper.of(container));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Nullable
    @Override
<<<<<<< HEAD
    public ItemContainer getContainer(ServerLevel level, BlockPos pos, Direction side) {
        var inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        if (inventory != null) return new ForgeItemContainer(inventory);

        var entity = InventoryUtil.getEntityContainer(level, pos, side);
        return entity == null ? null : new ForgeItemContainer(new InvWrapper(entity));
    }

    @Override
    public @Nullable ItemContainer getContainer(ItemReference item) {
        var handler = item.get().getCapability(Capabilities.ItemHandler.ITEM);
        return handler == null ? null : new ForgeItemContainer(new ExtractCountLimit(handler, () -> item.set(item.get())));
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(ItemReference item) {
        var handler = item.get().getCapability(Capabilities.FluidHandler.ITEM);
        return handler == null ? null : new ForgeFluidContainer(handler, () -> item.set(handler.getContainer()));
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(ServerLevel level, BlockPos pos, Direction side) {
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        return handler == null ? null : new ForgeFluidContainer(handler, () -> {
        });
    }

    /**
     * NeoForge's item container handler (a shulker box) extracts up to the item's maximum stack size, not the count in
     * the slot, so moving "everything" out of a slot of 27 would hand out 64. This extracts what the slot holds.
     */
    private record ExtractCountLimit(IItemHandler handler, Runnable onChange) implements IItemHandler {
        @Override
        public int getSlots() {
            return handler.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return handler.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            var rest = handler.insertItem(slot, stack, simulate);
            if (!simulate && rest.getCount() != stack.getCount()) onChange.run();
            return rest;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var extracted = handler.extractItem(slot, Math.min(amount, handler.getStackInSlot(slot).getCount()), simulate);
            if (!simulate && !extracted.isEmpty()) onChange.run();
            return extracted;
        }

        @Override
        public int getSlotLimit(int slot) {
            return handler.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return handler.isItemValid(slot, stack);
        }
=======
    public ContainerTransfer getContainer(ServerLevel level, BlockPos pos, Direction side) {
        var inventory = level.getCapability(Capabilities.Item.BLOCK, pos, side);
        if (inventory != null) return new ForgeContainerTransfer(inventory);

        var entity = InventoryUtil.getEntityContainer(level, pos, side);
        return entity == null ? null : new ForgeContainerTransfer(VanillaContainerWrapper.of(entity));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    public RecipeIngredients getRecipeIngredients() {
        return new RecipeIngredients(
            Tags.Items.DUSTS_REDSTONE,
            Tags.Items.STRINGS,
            Tags.Items.LEATHERS,
            Tags.Items.GLASS_PANES,
            Tags.Items.INGOTS_GOLD,
            Tags.Items.STORAGE_BLOCKS_GOLD,
            Tags.Items.INGOTS_IRON,
            Tags.Items.DYES,
            Tags.Items.ENDER_PEARLS,
            Tags.Items.CHESTS_WOODEN
        );
    }

    @Override
    public List<TagKey<Item>> getDyeTags() {
        return List.of(
            Tags.Items.DYES_WHITE,
            Tags.Items.DYES_ORANGE,
            Tags.Items.DYES_MAGENTA,
            Tags.Items.DYES_LIGHT_BLUE,
            Tags.Items.DYES_YELLOW,
            Tags.Items.DYES_LIME,
            Tags.Items.DYES_PINK,
            Tags.Items.DYES_GRAY,
            Tags.Items.DYES_LIGHT_GRAY,
            Tags.Items.DYES_CYAN,
            Tags.Items.DYES_PURPLE,
            Tags.Items.DYES_BLUE,
            Tags.Items.DYES_BROWN,
            Tags.Items.DYES_GREEN,
            Tags.Items.DYES_RED,
            Tags.Items.DYES_BLACK
        );
    }

    @Override
<<<<<<< HEAD
    public int getBurnTime(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING);
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(Level level, BlockPos pos, Direction side) {
        var storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
        return storage == null ? null : new ForgeEnergyHandle(storage, () -> {
        });
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(ItemReference item) {
        var storage = item.get().getCapability(Capabilities.EnergyStorage.ITEM);
        return storage == null ? null : new ForgeEnergyHandle(storage, () -> item.set(item.get()));
    }

    @Override
    public @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.items();
        return new InventoryMethods().getContainer(peripheral);
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.fluids();
        var handler = FluidMethods.extractHandler(peripheral);
        return handler == null ? null : new ForgeFluidContainer(handler, () -> {
        });
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return equipment.energy();
        var storage = EnergyMethods.extractHandler(peripheral);
        return storage == null ? null : new ForgeEnergyHandle(storage, () -> {
        });
    }

    /**
     * An {@link IEnergyStorage} as an {@link EnergyHandle}, calling {@code onChange} after energy moved (to store an
     * item that NeoForge changed in place).
     */
    private record ForgeEnergyHandle(IEnergyStorage storage, Runnable onChange) implements EnergyHandle {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            var received = storage.receiveEnergy(amount, simulate);
            if (!simulate && received > 0) onChange.run();
            return received;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            var extracted = storage.extractEnergy(amount, simulate);
            if (!simulate && extracted > 0) onChange.run();
            return extracted;
        }

        @Override
        public long getEnergyStored() {
            return storage.getEnergyStored();
        }

        @Override
        public long getMaxEnergyStored() {
            return storage.getMaxEnergyStored();
        }

        @Override
        public boolean canReceive() {
            return storage.canReceive();
        }

        @Override
        public boolean canExtract() {
            return storage.canExtract();
        }
=======
    public int getBurnTime(MinecraftServer server, ItemStack stack) {
        return stack.getBurnTime(null, server.fuelValues());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    public CreativeModeTab.Builder newCreativeModeTab() {
        return CreativeModeTab.builder();
    }

    @Override
    public @Nullable ItemStackTemplate getCraftingRemainingItem(ItemStack stack) {
        return stack.getCraftingRemainder();
    }

    @Override
    public boolean onNotifyNeighbour(Level level, BlockPos pos, BlockState block, Direction direction) {
        return !EventHooks.onNeighborNotify(level, pos, block, EnumSet.of(direction), false).isCanceled();
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel world, GameProfile profile) {
        return new FakePlayerExt(world, profile);
    }

    @Override
    public InteractionResult canAttackEntity(ServerPlayer player, Entity entity) {
        return CommonHooks.onPlayerAttackTarget(player, entity) ? InteractionResult.PASS : InteractionResult.SUCCESS;
    }

    @Override
    public boolean interactWithFluidBlock(Player player, InteractionHand hand, Level level, BlockPos pos, Direction side) {
        return FluidUtil.interactWithFluidHandler(player, hand, level, pos, side);
    }

    @Override
    public boolean interactWithTurtleTanks(Player player, InteractionHand hand, TurtleAccessInternal turtle) {
        return FluidUtil.interactWithFluidHandler(player, hand, new TurtleFluidHandler(turtle, null, true));
    }

    @Override
    public boolean interactWithEntity(ServerPlayer player, EntityHitResult hit) {
        var entity = hit.getEntity();
        var hitPos = hit.getLocation().subtract(entity.position());
        var interactAt = CommonHooks.onInteractEntityAt(player, entity, hitPos, InteractionHand.MAIN_HAND);
        if (interactAt == null) interactAt = player.interactOn(entity, InteractionHand.MAIN_HAND, hitPos);
        return interactAt.consumesAction();
    }

    @Override
    public UseOnResult useOn(ServerPlayer player, ItemStack stack, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        var event = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        if (event.isCanceled()) return new UseOnResult.Handled(event.getCancellationResult());

        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        if (!event.getUseItem().isFalse()) {
            var result = stack.onItemUseFirst(context);
            if (result != InteractionResult.PASS) return new UseOnResult.Handled(event.getCancellationResult());
        }

        return new UseOnResult.Continue(!event.getUseBlock().isFalse(), !event.getUseItem().isFalse());
    }

    @Override
    public @Nullable IMedia getMedia(ItemStack stack) {
        return stack.getCapability(MediaCapability.get());
    }

    @Override
<<<<<<< HEAD
    public @Nullable Map<String, DeviceIds.Stored> getDeviceIds(BlockEntity entity) {
        return entity.getExistingData(DeviceIdAttachment.DEVICE_IDS).orElse(null);
    }

    @Override
    public void setDeviceIds(BlockEntity entity, @Nullable Map<String, DeviceIds.Stored> ids) {
        if (ids == null) {
            entity.removeData(DeviceIdAttachment.DEVICE_IDS);
        } else {
            entity.setData(DeviceIdAttachment.DEVICE_IDS, ids);
        }
=======
    public ClickEvent createOpenFolderAction(Path path) {
        return new ClickEvent.OpenFile(path.toAbsolutePath().toString());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    private record RegistrationHelperImpl<R>(DeferredRegister<R> registry) implements RegistrationHelper<R> {
        @Override
        public <T extends R> RegistryEntry<T> register(String name, Supplier<T> create) {
            return new RegistryEntryImpl<>(registry().register(name, create));
        }

        @Override
        public void register() {
            registry().register(CCPolyglot.getEventBus());
        }
    }

    private record RegistryEntryImpl<R, T extends R>(DeferredHolder<R, T> object) implements RegistryEntry<T> {
        @Override
        public Identifier id() {
            return object().getId();
        }

        @Override
        public T get() {
            return object().get();
        }
    }

    private static class ComponentAccessImpl<T> implements ComponentAccess<T> {
        private final BlockEntity owner;
        private final BlockCapability<T, Direction> capability;
        private final Consumer<Direction> invalidate;
        @SuppressWarnings({ "unchecked", "rawtypes" })
        final BlockCapabilityCache<T, Direction>[] caches = new BlockCapabilityCache[6];

        ComponentAccessImpl(BlockEntity owner, BlockCapability<T, Direction> capability, Consumer<Direction> invalidate) {
            this.owner = owner;
            this.capability = capability;
            this.invalidate = invalidate;
        }

        @Nullable
        @Override
        public T get(Direction direction) {
            var level = getLevel();
            var cache = caches[direction.ordinal()];
            if (cache == null) {
                cache = caches[direction.ordinal()] = BlockCapabilityCache.create(
                    capability, level, owner.getBlockPos().relative(direction),
                    direction.getOpposite(), () -> !owner.isRemoved(), () -> this.invalidate.accept(direction)
                );
            }

            return cache.getCapability();
        }

        final ServerLevel getLevel() {
            return Objects.requireNonNull((ServerLevel) owner.getLevel(), "Block entity is not in a level");
        }
    }

    private static class PeripheralAccess extends ComponentAccessImpl<IPeripheral> {
        PeripheralAccess(BlockEntity owner, Consumer<Direction> invalidate) {
            super(owner, PeripheralCapability.get(), invalidate);
        }

        @Nullable
        @Override
        public IPeripheral get(Direction direction) {
            var result = super.get(direction);
            if (result != null) return result;

            var cache = caches[direction.ordinal()];
            return Peripherals.getGenericPeripheral(cache.level(), cache.pos(), cache.context(), cache.level().getBlockEntity(cache.pos()));
        }
    }
}
