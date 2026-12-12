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
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.platform.DeviceIdAttachment;
=======
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableBlock;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.shared.platform.FabricConfigFile;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricMultiTankStorage;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricTankBlockStorage;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricTankStorage;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.RecipeFunction;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleEnergyStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleFluidStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
<<<<<<< HEAD
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
=======
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
<<<<<<< HEAD
import net.minecraft.resources.ResourceLocation;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

<<<<<<< HEAD
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import java.util.function.BiFunction;

public class CCPolyglot {
    private static final LevelResource SERVERCONFIG = new LevelResource("serverconfig");

    /**
     * The client-side command to open a folder. Ideally this would live under the main {@code computercraft}
     * namespace, but unfortunately that overrides commands, rather than merging them.
     */
    public static final String CLIENT_OPEN_FOLDER = "computercraft-open-folder";

    public static void init() {
        for (var type : NetworkMessages.getServerbound()) {
            registerPayloadType(PayloadTypeRegistry.serverboundPlay(), type);
        }
        for (var type : NetworkMessages.getClientbound()) {
            registerPayloadType(PayloadTypeRegistry.clientboundPlay(), type);
        }

        for (var type : NetworkMessages.getServerbound()) {
            ServerPlayNetworking.registerGlobalReceiver(type.type(), (packet, player) -> packet.handle(player::player));
        }

        FabricRegistryBuilder.create(RecipeFunction.REGISTRY).attribute(RegistryAttribute.SYNCED).buildAndRegister();

        DynamicRegistries.registerSynced(ITurtleUpgrade.REGISTRY, TurtleUpgrades.instance().upgradeCodec());
        DynamicRegistries.registerSynced(IPocketUpgrade.REGISTRY, PocketUpgrades.instance().upgradeCodec());

        ModRegistry.register();
<<<<<<< HEAD
        DeviceIdAttachment.register();
        ModRegistry.registerMainThread();
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        ModRegistry.registerPeripherals(new BlockComponentImpl<>(PeripheralLookup.get()));
        ModRegistry.registerWiredElements(new BlockComponentImpl<>(WiredElementLookup.get()));
        ModRegistry.registerMedia(new ItemComponentImpl<>(MediaLookup.get()));

        // Expose turtles' energy buffers as Tech Reborn Energy, so they can be charged/discharged on Fabric.
        for (var turtle : List.of(ModRegistry.BlockEntities.TURTLE_NORMAL, ModRegistry.BlockEntities.TURTLE_ADVANCED)) {
            EnergyStorage.SIDED.registerForBlockEntity(
                (be, dir) -> new TurtleEnergyStorage((TurtleAccessInternal) be.getAccess(), dir), turtle.get()
            );
            // The equipped tanks, gated per tank by the rates set through their turtle_equipment devices.
            FluidStorage.SIDED.registerForBlockEntity(
                (be, dir) -> new TurtleFluidStorage((TurtleAccessInternal) be.getAccess(), dir, false), turtle.get()
            );
        }

        FluidStorage.ITEM.registerForItems((stack, context) -> new FabricTankStorage(context), ModRegistry.Items.TANK.get());
        FluidStorage.ITEM.registerForItems((stack, context) -> new FabricMultiTankStorage(context), ModRegistry.Items.MULTI_TANK.get());
        FluidStorage.SIDED.registerForBlockEntity((tank, side) -> tank.fluidStorage(FabricTankBlockStorage::new), ModRegistry.BlockEntities.TANK.get());

        // Register commands
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> CommandCCPolyglot.register(dispatcher));

        // Register tooltips
        for (var tooltip : ModRegistry.DataComponents.TOOLTIP_COMPONENTS) {
            ItemComponentTooltipProviderRegistry.addAfter(DataComponents.LORE, tooltip.get());
        }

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
<<<<<<< HEAD
        ServerChunkEvents.CHUNK_LEVEL_TYPE_CHANGE.register((level, chunk, oldStatus, newStatus) ->
            CommonHooks.onChunkTicketLevelChanged(level, chunk.getPos().toLong(), ChunkLevel.byStatus(oldStatus), ChunkLevel.byStatus(newStatus)));
=======
        ServerChunkEvents.FULL_CHUNK_STATUS_CHANGE.register((level, chunk, oldStatus, newStatus) ->
            CommonHooks.onChunkTicketLevelChanged(level, chunk.getPos().pack(), ChunkLevel.byStatus(oldStatus), ChunkLevel.byStatus(newStatus)));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        PlayerBlockBreakEvents.BEFORE.register(FabricCommonHooks::onBlockDestroy);
        UseBlockCallback.EVENT.register(CommonHooks::onUseBlock);

<<<<<<< HEAD
        ItemGroupEvents.MODIFY_ENTRIES_ALL.register((tab, entries) -> CommonHooks.onBuildCreativeTab(
=======
        PlayerPickItemEvents.BLOCK.register((player, pos, state, includeData) ->
            state.getBlock() instanceof CableBlock cable ? cable.getCloneItemStack(player.level(), pos, state, includeData, player) : null
        );

        LootTableEvents.MODIFY.register((id, tableBuilder, source, registries) -> {
            var pool = CommonHooks.getExtraLootPool(id);
            if (pool != null) tableBuilder.withPool(pool);
        });

        CreativeModeTabEvents.MODIFY_OUTPUT_ALL.register((tab, entries) -> CommonHooks.onBuildCreativeTab(
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).orElseThrow(),
            entries.getContext(), entries
        ));

        CommonHooks.onDatapackReload(ResourceLoader.get(PackType.SERVER_DATA)::registerReloadListener);


<<<<<<< HEAD
        CCPolyglotAPI.registerGenericSource(new InventoryMethods());
        CCPolyglotAPI.registerGenericSource(new FluidMethods());
        CCPolyglotAPI.registerGenericSource(new EnergyMethods());
=======
        CCPolyglotAPI.registerGenericSource(InventoryMethods::new);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        Peripherals.addGenericLookup(InventoryMethods::extractContainer);
        Peripherals.addGenericLookup(FluidMethods::extractContainer);
        Peripherals.addGenericLookup(EnergyMethods::extractStorage);
    }

    private static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerPayloadType(PayloadTypeRegistry<B> registry, CustomPacketPayload.TypeAndCodec<B, T> type) {
        registry.register(type.type(), type.codec());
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
