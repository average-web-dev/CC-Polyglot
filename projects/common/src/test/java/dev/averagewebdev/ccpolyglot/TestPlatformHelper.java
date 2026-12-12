// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot;

import com.google.auto.service.AutoService;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.ArgumentType;
import dev.averagewebdev.ccpolyglot.api.media.IMedia;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElement;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.impl.AbstractCCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.impl.CCPolyglotAPIService;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigFile;
import dev.averagewebdev.ccpolyglot.shared.network.container.ContainerData;
import dev.averagewebdev.ccpolyglot.shared.platform.*;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

@AutoService({ PlatformHelper.class, CCPolyglotAPIService.class })
public class TestPlatformHelper extends AbstractCCPolyglotAPI implements PlatformHelper {
    /**
     * The energy storage returned by {@link #getEnergyStorage} for every block, or {@code null} for none. Tests which
     * set this must reset it afterwards.
     */
    public static @Nullable EnergyHandle energyStorage;

    @Override
    public boolean isModLoaded(String id) {
        return false;
    }

    @Override
    public ConfigFile.Builder createConfigBuilder() {
        throw new UnsupportedOperationException("Cannot create config file inside tests");
    }

    @Override
    public <T> RegistrationHelper<T> createRegistrationHelper(ResourceKey<Registry<T>> registry) {
        throw new UnsupportedOperationException("Cannot query registry inside tests");
    }

    @Override
    public <A extends ArgumentType<?>, T extends ArgumentTypeInfo.Template<A>, I extends ArgumentTypeInfo<A, T>> I registerArgumentTypeInfo(Class<A> klass, I info) {
        throw new UnsupportedOperationException("Cannot register ArgumentTypeInfo inside tests");
    }

    @Override
    public List<TagKey<Item>> getDyeTags() {
        throw new UnsupportedOperationException("Cannot query tags inside tests");
    }

    @Override
    public <C extends AbstractContainerMenu, T extends ContainerData> MenuType<C> createMenuType(StreamCodec<RegistryFriendlyByteBuf, T> reader, ContainerData.Factory<C, T> factory) {
        throw new UnsupportedOperationException("Cannot create MenuType inside tests");
    }

    @Override
    public void openMenu(Player player, Component title, MenuConstructor menu, ContainerData data) {
        throw new UnsupportedOperationException("Cannot open menu inside tests");
    }

    @Override
    public ComponentAccess<IPeripheral> createPeripheralAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public ComponentAccess<WiredElement> createWiredElementAccess(BlockEntity owner, Consumer<Direction> invalidate) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public boolean hasWiredElementIn(Level level, BlockPos pos, Direction direction) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public boolean onNotifyNeighbour(Level level, BlockPos pos, BlockState block, Direction direction) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(Level level, BlockPos pos, Direction side) {
        return energyStorage;
    }

    @Override
    public CreativeModeTab.Builder newCreativeModeTab() {
        throw new IllegalStateException("Cannot create creative tab inside tests");
    }

    @Override
    public RecipeIngredients getRecipeIngredients() {
        throw new UnsupportedOperationException("Cannot query recipes inside tests");
    }

    @Override
    public int getBurnTime(MinecraftServer server, ItemStack stack) {
        throw new UnsupportedOperationException("Cannot get burn time inside tests");
    }

    @Override
    public ItemStackTemplate getCraftingRemainingItem(ItemStack stack) {
        return stack.getItem().getCraftingRemainder();
    }

    @Override
    public ServerPlayer createFakePlayer(ServerLevel world, GameProfile name) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public InteractionResult canAttackEntity(ServerPlayer player, Entity entity) {
        throw new UnsupportedOperationException("Cannot get burn time inside tests");
    }

    @Override
    public boolean interactWithFluidBlock(Player player, InteractionHand hand, Level level, BlockPos pos, Direction side) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public boolean interactWithTurtleTanks(Player player, InteractionHand hand, TurtleAccessInternal turtle) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public boolean interactWithEntity(ServerPlayer player, EntityHitResult hit) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public UseOnResult useOn(ServerPlayer player, ItemStack stack, BlockHitResult hit) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public @Nullable IMedia getMedia(ItemStack stack) {
        return null;
    }

    @Override
<<<<<<< HEAD
    public ItemContainer wrapContainer(Container container) {
        throw new UnsupportedOperationException("Cannot wrap container");
    }

    @Override
    public ItemContainer wrapContainerRotated(Container container, int offset) {
=======
    public ClickEvent createOpenFolderAction(Path path) {
        throw new UnsupportedOperationException("Cannot create open folder ClickEvent");
    }

    @Override
    public ContainerTransfer.Slotted wrapContainer(Container container) {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        throw new UnsupportedOperationException("Cannot wrap container");
    }

    @Nullable
    @Override
    public ItemContainer getContainer(ServerLevel level, BlockPos pos, Direction side) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Nullable
    @Override
    public ItemContainer getContainer(ItemReference item) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Nullable
    @Override
    public FluidContainer getFluidContainer(ItemReference item) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Nullable
    @Override
    public FluidContainer getFluidContainer(ServerLevel level, BlockPos pos, Direction side) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(ItemReference item) {
        return null;
    }

    @Override
    public @Nullable ItemContainer getContainer(IPeripheral peripheral) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public @Nullable FluidContainer getFluidContainer(IPeripheral peripheral) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public @Nullable EnergyHandle getEnergyStorage(IPeripheral peripheral) {
        throw new UnsupportedOperationException("Cannot interact with the world inside tests");
    }

    @Override
    public String getInstalledVersion() {
        return "1.0";
    }

    private final Map<BlockEntity, Map<String, DeviceIds.Stored>> deviceIds = new WeakHashMap<>();

    @Override
    public @Nullable Map<String, DeviceIds.Stored> getDeviceIds(BlockEntity entity) {
        return deviceIds.get(entity);
    }

    @Override
    public void setDeviceIds(BlockEntity entity, @Nullable Map<String, DeviceIds.Stored> ids) {
        if (ids == null) deviceIds.remove(entity); else deviceIds.put(entity, ids);
    }
}
