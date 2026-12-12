// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.export.Exporter;
import dev.averagewebdev.ccpolyglot.gametest.api.ClientTestEnvironment;
import dev.averagewebdev.ccpolyglot.mixin.gametest.RegistryLoadTaskAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.registry.FuelValueEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryLoadTask;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyItem;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

public class TestMod implements ModInitializer, ClientModInitializer {
    private static final long BATTERY_CAPACITY = 10_000;
    private static @Nullable List<TestInstance> tests = null;

    @Override
    public void onInitialize() {
        TestHooks.init();

        var fuelCrystal = registerItem("fuel_crystal", FuelCrystalItem::new, new Item.Properties());
        FuelValueEvents.BUILD.register((builder, context) -> builder.add(fuelCrystal, FuelCrystalItem.BURN_TIME));

        var battery = registerItem("battery", Item::new, new Item.Properties().stacksTo(1));
        // A battery that stacks, as some mods' energy items do.
        var energyCell = registerItem("energy_cell", Item::new, new Item.Properties());
        var energyDrill = registerItem("energy_drill", EnergyDrillItem::new, new Item.Properties());
        EnergyDrillItem.energy = new EnergyDrillItem.Energy() {
            @Override
            public int get(ItemStack stack) {
                return (int) SimpleEnergyItem.getStoredEnergyUnchecked(stack);
            }

            @Override
            public void set(ItemStack stack, int energy) {
                SimpleEnergyItem.setStoredEnergyUnchecked(stack, energy);
            }
        };
        EnergyStorage.ITEM.registerForItems(
            (stack, context) -> SimpleEnergyItem.createStorage(context, BATTERY_CAPACITY, BATTERY_CAPACITY, BATTERY_CAPACITY),
            battery, energyCell, energyDrill
        );

        var storageTestKey = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(TestHooks.MOD_ID, "storage_test"));
        var storageTest = Registry.register(BuiltInRegistries.BLOCK, storageTestKey, new StorageTestBlock(BlockBehaviour.Properties.of().setId(storageTestKey)));
        var storageTestType = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, storageTestKey.identifier(),
            new BlockEntityType<>(StorageTestBlockEntity::new, Set.<Block>of(storageTest))
        );
        StorageTestBlockEntity.setType(storageTestType);
        StorageTestStorages.register(storageTestType);

        var phase = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "test_mod");
        ServerLifecycleEvents.SERVER_STARTED.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        ServerLifecycleEvents.SERVER_STARTED.register(phase, TestHooks::onServerStarted);
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) -> CCTestCommand.register(dispatcher, buildContext));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !TestHooks.onBeforeDestroyBlock(level, pos, state));

        Registry.register(BuiltInRegistries.TEST_ENVIRONMENT_DEFINITION_TYPE, Identifier.fromNamespaceAndPath(TestHooks.MOD_ID, "client"), ClientTestEnvironment.CODEC);
        Registry.register(BuiltInRegistries.TEST_ENVIRONMENT_DEFINITION_TYPE, Identifier.fromNamespaceAndPath(TestHooks.MOD_ID, "batch"), BatchTestEnvironment.CODEC);

        var tests = TestMod.tests = TestHooks.loadTests();
        for (var test : tests) Registry.register(BuiltInRegistries.TEST_FUNCTION, test.getId(), test.getFunction());
    }

    @Override
    public void onInitializeClient() {
        ServerTickEvents.START_SERVER_TICK.register(ClientTestHooks::onServerTick);
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> ClientTestHooks.onOpenScreen(screen));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> Exporter.register(dispatcher));
    }

    private static <T extends Item> T registerItem(String name, Function<Item.Properties, T> factory, Item.Properties properties) {
        var key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(TestHooks.MOD_ID, name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }

    public static void registerDynamicEntries(List<RegistryLoadTask<?>> registries) {
        @SuppressWarnings("unchecked")
        var testInstances = (WritableRegistry<GameTestInstance>) registries.stream()
            .map(x -> ((RegistryLoadTaskAccessor<?>) x).getRegistry())
            .filter(x -> x.key() == Registries.TEST_INSTANCE)
            .findFirst()
            .orElse(null);
        if (testInstances == null) return;
        for (var test : Objects.requireNonNull(tests)) {
            if (!testInstances.containsKey(test.getId())) {
                Registry.register(testInstances, test.getId(), test.getInstance());
            }
        }
    }
}
