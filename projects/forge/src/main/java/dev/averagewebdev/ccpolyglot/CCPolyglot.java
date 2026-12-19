// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.ForgeCCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.media.MediaCapability;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElementCapability;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralCapability;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.impl.MediaProviders;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.impl.Services;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.integration.CreateIntegration;
import dev.averagewebdev.ccpolyglot.shared.integration.MoreRedIntegration;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessage;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.network.client.ClientNetworkContext;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworkContext;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.EnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.FluidMethods;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.InventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.DeviceIdAttachment;
import dev.averagewebdev.ccpolyglot.shared.platform.ForgeConfigFile;
import dev.averagewebdev.ccpolyglot.shared.platform.ForgeMultiTankFluidHandler;
import dev.averagewebdev.ccpolyglot.shared.platform.ForgeTankFluidHandler;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.RecipeFunction;
import dev.averagewebdev.ccpolyglot.shared.pocket.PocketItemEnergy;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleEnergyStorage;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleFluidHandler;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleItemEnergy;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttribute;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiFunction;

@Mod(CCPolyglotAPI.MOD_ID)
@EventBusSubscriber(modid = CCPolyglotAPI.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class CCPolyglot {
    private static @Nullable IEventBus eventBus;

    public CCPolyglot(IEventBus eventBus, ModContainer container) {
        withEventBus(eventBus, ModRegistry::register);
        DeviceIdAttachment.register(eventBus);

        container.registerConfig(ModConfig.Type.SERVER, ((ForgeConfigFile) ConfigSpec.serverSpec).spec());
        container.registerConfig(ModConfig.Type.CLIENT, ((ForgeConfigFile) ConfigSpec.clientSpec).spec());

        if (ModList.get().isLoaded(MoreRedIntegration.MOD_ID)) MoreRedIntegration.setup(eventBus);
    }

    private static void withEventBus(IEventBus eventBus, Runnable task) {
        CCPolyglot.eventBus = eventBus;
        task.run();
        CCPolyglot.eventBus = null;
    }

    public static IEventBus getEventBus() {
        var bus = eventBus;
        if (bus == null) throw new NullPointerException("Bus is not available.");
        return bus;
    }

    @SubscribeEvent
    public static void registerRegistries(NewRegistryEvent event) {
        event.create(new RegistryBuilder<>(ITurtleUpgrade.typeRegistry()));
        event.create(new RegistryBuilder<>(IPocketUpgrade.typeRegistry()));
        event.create(new RegistryBuilder<>(RecipeFunction.REGISTRY).sync(true));
        event.create(new RegistryBuilder<>(CarrierAttribute.REGISTRY).sync(true));
        event.create(new RegistryBuilder<>(UpgradeHook.REGISTRY).sync(true));
    }

    @SubscribeEvent
    public static void registerDynamicRegistries(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(ITurtleUpgrade.REGISTRY, TurtleUpgrades.instance().upgradeCodec(), TurtleUpgrades.instance().upgradeCodec());
        event.dataPackRegistry(IPocketUpgrade.REGISTRY, PocketUpgrades.instance().upgradeCodec(), PocketUpgrades.instance().upgradeCodec());
        event.dataPackRegistry(TurtleOverlay.REGISTRY, TurtleOverlay.DIRECT_CODEC, TurtleOverlay.DIRECT_CODEC);
        event.dataPackRegistry(UpgradeDefinition.REGISTRY, UpgradeDefinition.CODEC, UpgradeDefinition.CODEC);
    }

    @SubscribeEvent
    public static void init(FMLCommonSetupEvent event) {
        event.enqueueWork(ModRegistry::registerMainThread);

        CCPolyglotAPI.registerGenericSource(new InventoryMethods());
        CCPolyglotAPI.registerGenericSource(new FluidMethods());
        CCPolyglotAPI.registerGenericSource(new EnergyMethods());

        ForgeCCPolyglotAPI.registerGenericCapability(Capabilities.ItemHandler.BLOCK);
        ForgeCCPolyglotAPI.registerGenericCapability(Capabilities.FluidHandler.BLOCK);
        ForgeCCPolyglotAPI.registerGenericCapability(Capabilities.EnergyStorage.BLOCK);


        if (ModList.get().isLoaded(CreateIntegration.ID)) event.enqueueWork(CreateIntegration::setup);
    }

    @SubscribeEvent
    public static void registerNetwork(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(CCPolyglotAPI.MOD_ID).versioned(CCPolyglotAPI.getInstalledVersion());

        for (var type : NetworkMessages.getServerbound()) registerServerbound(registrar, type);
        for (var type : NetworkMessages.getClientbound()) registerClientbound(registrar, type);
    }

    private static <T extends NetworkMessage<ServerNetworkContext>> void registerServerbound(PayloadRegistrar registrar, CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, T> type) {
        registrar.playToServer(type.type(), type.codec(), (t, context) -> context.enqueueWork(() -> t.handle(() -> (ServerPlayer) context.player())));
    }

    private static <T extends NetworkMessage<ClientNetworkContext>> void registerClientbound(PayloadRegistrar registrar, CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, T> type) {
        registrar.playToClient(type.type(), type.codec(), (t, context) -> context.enqueueWork(() -> t.handle(ClientHolderHolder.get())));
    }

    /**
     * Attach capabilities to our block entities.
     *
     * @param event The event to register capabilities with.
     */
    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        ModRegistry.registerPeripherals(new BlockComponentImpl<>(event, PeripheralCapability.get()));
        ModRegistry.registerWiredElements(new BlockComponentImpl<>(event, WiredElementCapability.get()));

        var media = new ItemComponentImpl<>(event, MediaCapability.get());
        ModRegistry.registerMedia(media);
        media.registerFallback((stack, ctx) -> MediaProviders.get(stack));

        // Register inventories for our block entities.
        var unsidedContainers = List.of(
            ModRegistry.BlockEntities.TURTLE_NORMAL,
            ModRegistry.BlockEntities.TURTLE_ADVANCED,
            ModRegistry.BlockEntities.TURTLE_NETHERITE,
            ModRegistry.BlockEntities.DISK_DRIVE
        );
        for (var inv : unsidedContainers) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, inv.get(), (be, side) -> new InvWrapper(be));
        }

        // Expose turtles' energy buffers as Forge Energy, so they can be charged/discharged from cables/generators.
        // Charge/discharge per face is gated by the script-configured per-side rates (see TurtleEnergyStorage).
        for (var turtle : List.of(ModRegistry.BlockEntities.TURTLE_NORMAL, ModRegistry.BlockEntities.TURTLE_ADVANCED, ModRegistry.BlockEntities.TURTLE_NETHERITE)) {
            event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK, turtle.get(),
                (be, side) -> new TurtleEnergyStorage((TurtleAccessInternal) be.getAccess(), side)
            );
            // The tank modules, gated per tank by the rates set through their turtle_module devices.
            event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK, turtle.get(),
                (be, side) -> new TurtleFluidHandler((TurtleAccessInternal) be.getAccess(), side, false)
            );
        }

        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK, ModRegistry.BlockEntities.PRINTER.get(),
            (be, side) -> side == null ? new InvWrapper(be) : new SidedInvWrapper(be, side)
        );

        // Only a single turtle: the energy of a stack would be split between its items.
        event.registerItem(
            Capabilities.EnergyStorage.ITEM,
            (stack, ctx) -> stack.getCount() == 1 && stack.getItem() instanceof TurtleItem turtle ? new TurtleItemEnergy(stack, turtle) : null,
            ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get(), ModRegistry.Items.TURTLE_NETHERITE.get()
        );
        event.registerItem(
            Capabilities.EnergyStorage.ITEM, (stack, ctx) -> PocketItemEnergy.of(stack),
            ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get()
        );
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new ForgeTankFluidHandler.Item(stack), ModRegistry.Items.TANK.get());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new ForgeMultiTankFluidHandler(stack), ModRegistry.Items.MULTI_TANK.get());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModRegistry.BlockEntities.TANK.get(), (tank, side) -> new ForgeTankFluidHandler(tank));
    }

    private record BlockComponentImpl<T, C extends @Nullable Object>(
        RegisterCapabilitiesEvent event, BlockCapability<T, C> capability
    ) implements ModRegistry.BlockComponent<T, C> {
        @Override
        public <B extends BlockEntity> void registerForBlockEntity(BlockEntityType<B> blockEntityType, BiFunction<? super B, C, @Nullable T> provider) {
            event.registerBlockEntity(capability, blockEntityType, provider::apply);
        }
    }

    private record ItemComponentImpl<T>(
        RegisterCapabilitiesEvent event, ItemCapability<T, @Nullable Void> capability
    ) implements ModRegistry.ItemComponent<T> {
        @Override
        public void registerForItems(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider, ItemLike... items) {
            event.registerItem(capability, provider::apply, items);
        }

        @Override
        public void registerFallback(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider) {
            var items = BuiltInRegistries.ITEM.stream().toArray(ItemLike[]::new);
            event.registerItem(capability, provider::apply, items);
        }
    }

    @SubscribeEvent
    public static void sync(ModConfigEvent.Loading event) {
        syncConfig(event.getConfig());
    }

    @SubscribeEvent
    public static void sync(ModConfigEvent.Reloading event) {
        syncConfig(event.getConfig());
    }

    private static void syncConfig(ModConfig config) {
        if (!config.getModId().equals(CCPolyglotAPI.MOD_ID)) return;

        Path path;
        try {
            path = config.getFullPath();
        } catch (IllegalStateException ignored) {
            path = null; // getFullPath throws if loading a non-valid file.
        }

        if (config.getType() == ModConfig.Type.SERVER && ((ForgeConfigFile) ConfigSpec.serverSpec).spec().isLoaded()) {
            ConfigSpec.syncServer(path);
        } else if (config.getType() == ModConfig.Type.CLIENT) {
            ConfigSpec.syncClient(path);
        }
    }

    @SubscribeEvent
    public static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        CommonHooks.onBuildCreativeTab(event.getTabKey(), event.getParameters(), event);
    }

    /**
     * This holds an instance of {@link ClientNetworkContext}. This is a separate class to ensure that the instance is
     * lazily created when needed on the client.
     */
    private static final class ClientHolderHolder {
        private static final @Nullable ClientNetworkContext INSTANCE;
        private static final @Nullable Throwable ERROR;

        static {
            var helper = Services.tryLoad(ClientNetworkContext.class);
            INSTANCE = helper.instance();
            ERROR = helper.error();
        }

        static ClientNetworkContext get() {
            var instance = INSTANCE;
            return instance == null ? Services.raise(ClientNetworkContext.class, ERROR) : instance;
        }
    }
}
