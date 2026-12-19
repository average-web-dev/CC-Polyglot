// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.media.MediaLookup;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElementLookup;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralLookup;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.impl.Peripherals;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.command.CommandCCPolyglot;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.EnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.FluidMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.InventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.DeviceIdAttachment;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricConfigFile;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricMultiTankStorage;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricTankBlockStorage;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricTankStorage;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.RecipeFunction;
import dev.averagewebdev.ccpolyglot.shared.pocket.PocketItemEnergy;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleEnergyStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleFluidStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleItemEnergy;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttribute;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;

public class CCPolyglot {
    private static final LevelResource SERVERCONFIG = new LevelResource("serverconfig");

    public static void init() {
        for (var type : NetworkMessages.getServerbound()) registerPayloadType(PayloadTypeRegistry.playC2S(), type);
        for (var type : NetworkMessages.getClientbound()) registerPayloadType(PayloadTypeRegistry.playS2C(), type);

        for (var type : NetworkMessages.getServerbound()) {
            ServerPlayNetworking.registerGlobalReceiver(type.type(), (packet, player) -> packet.handle(player::player));
        }

        FabricRegistryBuilder.createSimple(RecipeFunction.REGISTRY).attribute(RegistryAttribute.SYNCED).buildAndRegister();
        FabricRegistryBuilder.createSimple(CarrierAttribute.REGISTRY).attribute(RegistryAttribute.SYNCED).buildAndRegister();
        FabricRegistryBuilder.createSimple(UpgradeHook.REGISTRY).attribute(RegistryAttribute.SYNCED).buildAndRegister();

        DynamicRegistries.registerSynced(ITurtleUpgrade.REGISTRY, TurtleUpgrades.instance().upgradeCodec());
        DynamicRegistries.registerSynced(IPocketUpgrade.REGISTRY, PocketUpgrades.instance().upgradeCodec());
        DynamicRegistries.registerSynced(TurtleOverlay.REGISTRY, TurtleOverlay.DIRECT_CODEC);
        DynamicRegistries.registerSynced(UpgradeDefinition.REGISTRY, UpgradeDefinition.CODEC);

        ModRegistry.register();
        DeviceIdAttachment.register();
        ModRegistry.registerMainThread();

        ModRegistry.registerPeripherals(new BlockComponentImpl<>(PeripheralLookup.get()));
        ModRegistry.registerWiredElements(new BlockComponentImpl<>(WiredElementLookup.get()));
        ModRegistry.registerMedia(new ItemComponentImpl<>(MediaLookup.get()));

        // Expose turtles' energy buffers as Tech Reborn Energy, so they can be charged/discharged on Fabric.
        for (var turtle : List.of(ModRegistry.BlockEntities.TURTLE_NORMAL, ModRegistry.BlockEntities.TURTLE_ADVANCED, ModRegistry.BlockEntities.TURTLE_NETHERITE)) {
            EnergyStorage.SIDED.registerForBlockEntity(
                (be, dir) -> new TurtleEnergyStorage((TurtleAccessInternal) be.getAccess(), dir), turtle.get()
            );
            // The equipped tanks, gated per tank by the rates set through their turtle_equipment devices.
            FluidStorage.SIDED.registerForBlockEntity(
                (be, dir) -> new TurtleFluidStorage((TurtleAccessInternal) be.getAccess(), dir, false), turtle.get()
            );
        }

        // Only a single turtle: the energy of a stack would be split between its items.
        EnergyStorage.ITEM.registerForItems(
            (stack, context) -> context.getAmount() == 1 && stack.getItem() instanceof TurtleItem turtle ? new TurtleItemEnergy(context, turtle) : null,
            ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get(), ModRegistry.Items.TURTLE_NETHERITE.get()
        );
        EnergyStorage.ITEM.registerForItems(
            PocketItemEnergy::of, ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get()
        );
        FluidStorage.ITEM.registerForItems((stack, context) -> new FabricTankStorage(context), ModRegistry.Items.TANK.get());
        FluidStorage.ITEM.registerForItems((stack, context) -> new FabricMultiTankStorage(context), ModRegistry.Items.MULTI_TANK.get());
        FluidStorage.SIDED.registerForBlockEntity((tank, side) -> tank.fluidStorage(FabricTankBlockStorage::new), ModRegistry.BlockEntities.TANK.get());

        // Register commands
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> CommandCCPolyglot.register(dispatcher));

        // Register hooks
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            ((FabricConfigFile) ConfigSpec.serverSpec).load(
                server.getWorldPath(SERVERCONFIG).resolve(CCPolyglotAPI.MOD_ID + "-server.toml"),
                FabricLoader.getInstance().getConfigDir().resolve(CCPolyglotAPI.MOD_ID + "-server.toml")
            );
            CommonHooks.onServerStarting(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CommonHooks.onServerStopped();
            ((FabricConfigFile) ConfigSpec.serverSpec).unload();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(CommonHooks::onServerStarted);

        ServerTickEvents.START_SERVER_TICK.register(CommonHooks::onServerTickStart);
        ServerTickEvents.START_SERVER_TICK.register(s -> CommonHooks.onServerTickEnd());
        ServerChunkEvents.CHUNK_UNLOAD.register((l, c) -> CommonHooks.onServerChunkUnload(c));
        ServerChunkEvents.CHUNK_LEVEL_TYPE_CHANGE.register((level, chunk, oldStatus, newStatus) ->
            CommonHooks.onChunkTicketLevelChanged(level, chunk.getPos().toLong(), ChunkLevel.byStatus(oldStatus), ChunkLevel.byStatus(newStatus)));

        PlayerBlockBreakEvents.BEFORE.register(FabricCommonHooks::onBlockDestroy);
        FabricCommonHooks.registerPlayerEvents();
        UseBlockCallback.EVENT.register(CommonHooks::onUseBlock);

        ItemGroupEvents.MODIFY_ENTRIES_ALL.register((tab, entries) -> CommonHooks.onBuildCreativeTab(
            BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).orElseThrow(),
            entries.getContext(), entries
        ));

        CommonHooks.onDatapackReload((name, listener) -> ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new ReloadListener(name, listener)));


        CCPolyglotAPI.registerGenericSource(new InventoryMethods());
        CCPolyglotAPI.registerGenericSource(new FluidMethods());
        CCPolyglotAPI.registerGenericSource(new EnergyMethods());

        Peripherals.addGenericLookup(InventoryMethods::extractContainer);
        Peripherals.addGenericLookup(FluidMethods::extractContainer);
        Peripherals.addGenericLookup(EnergyMethods::extractStorage);
    }

    private static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerPayloadType(PayloadTypeRegistry<B> registry, CustomPacketPayload.TypeAndCodec<B, T> type) {
        registry.register(type.type(), type.codec());
    }

    private record ReloadListener(String name, PreparableReloadListener listener)
        implements IdentifiableResourceReloadListener {

        @Override
        public ResourceLocation getFabricId() {
            return ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name);
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier preparationBarrier, ResourceManager resourceManager, ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler, Executor backgroundExecutor, Executor gameExecutor) {
            return listener.reload(preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler, backgroundExecutor, gameExecutor);
        }
    }

    private record BlockComponentImpl<T, C extends @Nullable Object>(
        BlockApiLookup<T, C> lookup
    ) implements ModRegistry.BlockComponent<T, C> {
        @Override
        public <B extends BlockEntity> void registerForBlockEntity(BlockEntityType<B> blockEntityType, BiFunction<? super B, C, @Nullable T> provider) {
            lookup.registerForBlockEntity(provider, blockEntityType);
        }
    }

    private record ItemComponentImpl<T>(
        ItemApiLookup<T, @Nullable Void> lookup
    ) implements ModRegistry.ItemComponent<T> {
        @Override
        public void registerForItems(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider, ItemLike... items) {
            lookup().registerForItems(provider::apply, items);
        }

        @Override
        public void registerFallback(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider) {
            lookup().registerFallback(provider::apply);
        }
    }
}
