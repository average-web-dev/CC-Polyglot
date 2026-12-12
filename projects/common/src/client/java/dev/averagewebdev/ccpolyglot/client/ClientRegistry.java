// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.client.StandaloneModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.*;
import dev.averagewebdev.ccpolyglot.client.gui.*;
import dev.averagewebdev.ccpolyglot.client.item.colour.PocketComputerLight;
import dev.averagewebdev.ccpolyglot.client.item.model.TurtleOverlayModel;
import dev.averagewebdev.ccpolyglot.client.item.properties.PocketComputerStateProperty;
import dev.averagewebdev.ccpolyglot.client.item.properties.TurtleShowElfOverlay;
import dev.averagewebdev.ccpolyglot.client.model.LecternBookModel;
import dev.averagewebdev.ccpolyglot.client.model.LecternPocketModel;
import dev.averagewebdev.ccpolyglot.client.model.LecternPrintoutModel;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import dev.averagewebdev.ccpolyglot.client.platform.ModelKey;
import dev.averagewebdev.ccpolyglot.client.render.CustomLecternRenderer;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.client.render.RenderTypes;
import dev.averagewebdev.ccpolyglot.client.render.TankBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.render.TurtleBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleModemModeller;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleEquipmentModeller;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleUpgradeModellers;
import dev.averagewebdev.ccpolyglot.core.util.Colour;
=======
import dev.averagewebdev.ccpolyglot.client.render.TurtleBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleOverlayManager;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleUpgradeModelManager;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.cuboid.MissingCuboidModel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Registers client-side objects, such as {@link BlockEntityRendererProvider}s and
 * {@link MenuScreens.ScreenConstructor}.
 * <p>
 * The functions in this class should be called from a loader-specific class.
 *
 * @see ModRegistry The common registry for actual game objects.
 */
public final class ClientRegistry {
    private ClientRegistry() {
    }

    private static final Map<Identifier, ModelKey<StandaloneModel>> models = new ConcurrentHashMap<>();

    public static ModelKey<StandaloneModel> getModel(Identifier model) {
        return models.computeIfAbsent(model, m -> ClientPlatformHelper.get().createModelKey(m::toString));
    }

    public static StandaloneModel getModel(ModelManager manager, Identifier modelId) {
        var model = getModel(modelId).get(manager);
        if (model != null) return model;

        return Objects.requireNonNull(getModel(MissingCuboidModel.LOCATION).get(manager));
    }

    /**
     * Register any client-side objects which don't have to be done on the main thread.
     */
    public static void register() {
        BlockEntityRenderers.register(ModRegistry.BlockEntities.MONITOR_NORMAL.get(), MonitorBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModRegistry.BlockEntities.MONITOR_ADVANCED.get(), MonitorBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModRegistry.BlockEntities.TURTLE_NORMAL.get(), TurtleBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModRegistry.BlockEntities.TURTLE_ADVANCED.get(), TurtleBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModRegistry.BlockEntities.LECTERN.get(), CustomLecternRenderer::new);
        BlockEntityRenderers.register(ModRegistry.BlockEntities.TANK.get(), TankBlockEntityRenderer::new);
    }

    public static void registerMenuScreens(RegisterMenuScreen register) {
        register.<AbstractComputerMenu, ComputerScreen<AbstractComputerMenu>>register(ModRegistry.Menus.COMPUTER.get(), ComputerScreen::new);
        register.<AbstractComputerMenu, NoTermComputerScreen<AbstractComputerMenu>>register(ModRegistry.Menus.POCKET_COMPUTER_NO_TERM.get(), NoTermComputerScreen::new);
        register.register(ModRegistry.Menus.POCKET_COMPUTER_LECTERN.get(), PocketComputerLecternScreen::new);
        register.register(ModRegistry.Menus.TURTLE.get(), TurtleScreen::new);

        register.register(ModRegistry.Menus.PRINTER.get(), PrinterScreen::new);
        register.register(ModRegistry.Menus.DISK_DRIVE.get(), DiskDriveScreen::new);
        register.register(ModRegistry.Menus.PRINTOUT.get(), PrintoutScreen::new);
    }

    public interface RegisterMenuScreen {
        <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory);
    }

<<<<<<< HEAD
    public static void registerTurtleModellers(RegisterTurtleUpgradeModeller register) {
        register.register(ModRegistry.TurtleUpgradeTypes.SPEAKER.get(), TurtleUpgradeModeller.sided(
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_speaker_left"),
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_speaker_right")
        ));
        register.register(ModRegistry.TurtleUpgradeTypes.WORKBENCH.get(), TurtleUpgradeModeller.sided(
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_crafting_table_left"),
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_crafting_table_right")
        ));
        register.register(ModRegistry.TurtleUpgradeTypes.WIRELESS_MODEM.get(), new TurtleModemModeller());
        register.register(ModRegistry.TurtleUpgradeTypes.TOOL.get(), TurtleUpgradeModeller.flatItem());
        register.register(ModRegistry.TurtleUpgradeTypes.GENERIC_TOOL.get(), TurtleUpgradeModeller.flatItem());
        register.register(ModRegistry.TurtleUpgradeTypes.COMPASS.get(), TurtleUpgradeModeller.flatItem());
        register.register(ModRegistry.TurtleUpgradeTypes.HAND.get(), TurtleUpgradeModeller.flatItem());
        register.register(ModRegistry.TurtleUpgradeTypes.EQUIPMENT.get(), new TurtleEquipmentModeller());
=======
    public static void registerTurtleModels(RegisterTurtleUpgradeModel register) {
        register.register(BasicUpgradeModel.ID, BasicUpgradeModel.CODEC);
        register.register(ItemUpgradeModel.ID, ItemUpgradeModel.CODEC);
        register.register(SelectUpgradeModel.ID, SelectUpgradeModel.CODEC);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    private static final Identifier[] EXTRA_MODELS = {
        TurtleOverlay.ELF_MODEL,
        TurtleBlockEntityRenderer.NORMAL_TURTLE_MODEL,
        TurtleBlockEntityRenderer.ADVANCED_TURTLE_MODEL,
        TurtleBlockEntityRenderer.COLOUR_TURTLE_MODEL,
        MissingCuboidModel.LOCATION,
    };

<<<<<<< HEAD
    public static void registerExtraModels(Consumer<ResourceLocation> register, Collection<ResourceLocation> extraModels) {
        for (var model : EXTRA_MODELS) register.accept(model);
        extraModels.forEach(register);
        TurtleUpgradeModellers.getDependencies().forEach(register);
    }

    public static void registerItemColours(BiConsumer<ItemColor, ItemLike> register) {
        register.accept(
            (stack, layer) -> layer == 1 ? DyedItemColor.getOrDefault(stack, Colour.WHITE.getARGB()) : -1,
            ModRegistry.Items.DISK.get()
        );

        register.accept(ClientRegistry::getPocketColour, ModRegistry.Items.POCKET_COMPUTER_NORMAL.get());
        register.accept(ClientRegistry::getPocketColour, ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get());

        register.accept(ClientRegistry::getTurtleColour, ModRegistry.Blocks.TURTLE_NORMAL.get());
        register.accept(ClientRegistry::getTurtleColour, ModRegistry.Blocks.TURTLE_ADVANCED.get());
    }

    private static int getPocketColour(ItemStack stack, int layer) {
        return switch (layer) {
            default -> -1;
            case 1 -> DyedItemColor.getOrDefault(stack, -1); // Frame colour
            case 2 -> { // Light colour
                var computer = ClientPocketComputers.get(stack);
                yield computer == null || computer.getLightState() == -1 ? Colour.BLACK.getARGB() : FastColor.ARGB32.opaque(computer.getLightState());
            }
        };
    }

    private static int getTurtleColour(ItemStack stack, int layer) {
        return layer == 0 ? DyedItemColor.getOrDefault(stack, -1) : -1;
    }

    public static void registerShaders(ResourceProvider resources, BiConsumer<ShaderInstance, Consumer<ShaderInstance>> load) throws IOException {
        RenderTypes.registerShaders(resources, (name, create, onLoaded) -> {
            ShaderInstance shader;
            try {
                shader = create.get();
            } catch (Exception e) {
                LOG.error("Failed to load {}", name, e);
                onLoaded.accept(null);
                return;
            }

            load.accept(shader, onLoaded);
        });
    }

    private record UnclampedPropertyFunction(
        ClampedItemPropertyFunction function
    ) implements ClampedItemPropertyFunction {
        @Override
        public float unclampedCall(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int layer) {
            return function.unclampedCall(stack, level, entity, layer);
        }

        @Deprecated
        @Override
        public float call(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int layer) {
            return function.unclampedCall(stack, level, entity, layer);
        }
=======
    /**
     * Additional models to load.
     *
     * @param turtleOverlays The unbaked turtle models.
     * @param turtleUpgrades The unbaked turtle upgrades.
     * @see #gatherExtraModels(ResourceManager, Executor)
     * @see #registerExtraModels(RegisterExtraModels, ExtraModels)
     */
    public record ExtraModels(
        Map<Identifier, TurtleOverlay.Unbaked> turtleOverlays,
        Map<Identifier, TurtleUpgradeModel.Unbaked> turtleUpgrades
    ) {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    /**
     * Gather the list of extra models to load.
     *
     * @param resources The current resource manager.
     * @param executor  The executor to schedule loading on.
     * @return A promise which contains our extra models.
     */
    public static CompletableFuture<ExtraModels> gatherExtraModels(ResourceManager resources, Executor executor) {
        var turtleOverlays = TurtleOverlayManager.loader().load(resources, executor);
        var turtleUpgrades = TurtleUpgradeModelManager.loader().load(resources, executor);
        return turtleOverlays.thenCombine(turtleUpgrades, ExtraModels::new);
    }

    /**
     * A callback used to register a model for a {@link ModelKey}.
     */
    public interface RegisterExtraModels {
        default <U extends ResolvableModel, T> void register(ModelKey<T> key, U unbaked, BiFunction<U, ModelBaker, T> bake) {
            register(key, unbaked, ResolvableModel::resolveDependencies, bake);
        }

        /**
         * Register an extra model.
         * <p>
         * This accepts functions to resolve dependencies and bake the model. While this would be conceptually nicer as
         * an interface, it would require multiple adaptors to convert between "upgrade model", "a"bstract model" and
         * "platform-specific model", so working with functions is cleaner.
         *
         * @param key     The model key for this model.
         * @param unbaked The unbaked model.
         * @param resolve The function to resolve dependencies for this model.
         * @param bake    The function to bake this model.
         * @param <U>     The type of unbaked model.
         * @param <T>     The type of baked model.
         */
        <U, T> void register(ModelKey<T> key, U unbaked, BiConsumer<U, ResolvableModel.Resolver> resolve, BiFunction<U, ModelBaker, T> bake);
    }

    public static void registerExtraModels(RegisterExtraModels register, ExtraModels models) {
        for (var model : EXTRA_MODELS) {
            register.register(getModel(model), model, (id, r) -> r.markDependency(id), StandaloneModel::of);
        }
        TurtleOverlayManager.loader().register(register, models.turtleOverlays());
        TurtleUpgradeModelManager.loader().register(register, models.turtleUpgrades());
    }

    public static void registerItemModels(BiConsumer<Identifier, MapCodec<? extends ItemModel.Unbaked>> register) {
        register.accept(TurtleOverlayModel.ID, TurtleOverlayModel.CODEC);
        register.accept(dev.averagewebdev.ccpolyglot.client.item.model.TurtleUpgradeModel.ID, dev.averagewebdev.ccpolyglot.client.item.model.TurtleUpgradeModel.CODEC);
    }

    public static void registerItemColours(BiConsumer<Identifier, MapCodec<? extends ItemTintSource>> register) {
        register.accept(PocketComputerLight.ID, PocketComputerLight.CODEC);
    }

    public static void registerSelectItemProperties(BiConsumer<Identifier, SelectItemModelProperty.Type<?, ?>> register) {
        register.accept(PocketComputerStateProperty.ID, PocketComputerStateProperty.TYPE);
    }

    public static void registerConditionalItemProperties(BiConsumer<Identifier, MapCodec<? extends ConditionalItemModelProperty>> register) {
        register.accept(TurtleShowElfOverlay.ID, TurtleShowElfOverlay.CODEC);
    }

    public static void registerLayerDefinitions(BiConsumer<ModelLayerLocation, Supplier<LayerDefinition>> register) {
        register.accept(LecternBookModel.LAYER, LecternBookModel::createLayer);
        register.accept(LecternPrintoutModel.LAYER, LecternPrintoutModel::createLayer);
        register.accept(LecternPocketModel.LAYER, LecternPocketModel::createLayer);
    }

    public interface RegisterPictureInPictureRenderer {
        <T extends PictureInPictureRenderState> void register(Class<T> state, Function<MultiBufferSource.BufferSource, PictureInPictureRenderer<T>> factory);
    }

    public static void registerPictureInPictureRenderers(RegisterPictureInPictureRenderer register) {
        register.register(PrintoutScreen.PrintoutRenderState.class, PrintoutScreen.PrintoutPictureRenderer::new);
    }

    public static void registerDebugScreenEntries(BiConsumer<Identifier, DebugScreenEntry> register) {
        register.accept(LookingAtBlockEntityDebugEntry.ID, LookingAtBlockEntityDebugEntry.create());
    }
}
