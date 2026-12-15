// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import dev.averagewebdev.ccpolyglot.export.Exporter;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ComponentItemHandler;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("cctest")
public class TestMod {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("cctest");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("cctest");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "cctest");
    private static final DeferredRegister<UpgradeHook> UPGRADE_HOOKS = DeferredRegister.create(UpgradeHook.REGISTRY, "cctest");

    static {
        UPGRADE_HOOKS.register(TestUpgradeHook.ID, TestUpgradeHook::new);
    }

    private static final DeferredBlock<StorageTestBlock> STORAGE_TEST = BLOCKS.registerBlock("storage_test", StorageTestBlock::new, BlockBehaviour.Properties.of());
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageTestBlockEntity>> STORAGE_TEST_ENTITY = BLOCK_ENTITIES.register(
        "storage_test", () -> {
            var type = BlockEntityType.Builder.of(StorageTestBlockEntity::new, STORAGE_TEST.get()).build(null);
            StorageTestBlockEntity.setType(type);
            return type;
        }
    );

    static {
        ITEMS.registerItem("fuel_crystal", FuelCrystalItem::new);
    }

    private static final DeferredItem<Item> BATTERY = ITEMS.registerSimpleItem("battery", new Item.Properties().stacksTo(1));
    /** A battery that stacks, as some mods' energy items do. */
    private static final DeferredItem<Item> ENERGY_CELL = ITEMS.registerSimpleItem("energy_cell", new Item.Properties());
    private static final DeferredItem<EnergyDrillItem> ENERGY_DRILL = ITEMS.registerItem("energy_drill", EnergyDrillItem::new);

    public TestMod(IEventBus modBus) {
        TestHooks.init();
        EnergyDrillItem.energy = new EnergyDrillItem.Energy() {
            @Override
            public int get(ItemStack stack) {
                return new BatteryEnergy(stack).getEnergyStored();
            }

            @Override
            public void set(ItemStack stack, int energy) {
                new BatteryEnergy(stack).setEnergy(energy);
            }
        };
        ITEMS.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        UPGRADE_HOOKS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            StorageTestCapabilities.register(e, STORAGE_TEST_ENTITY.get());
            e.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> new BatteryEnergy(stack), BATTERY.get(), ENERGY_CELL.get(), ENERGY_DRILL.get());
            // A bundle holds items on Fabric: here too, as an item holder without a turtle look of its own.
            e.registerItem(Capabilities.ItemHandler.ITEM, (stack, context) -> new ComponentItemHandler(stack, DataComponents.CONTAINER, 1), Items.BUNDLE);
        });

        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOW, (ServerStartedEvent e) -> TestHooks.onServerStarted(e.getServer()));
        bus.addListener((RegisterCommandsEvent e) -> CCTestCommand.register(e.getDispatcher(), e.getBuildContext()));
        bus.addListener((BlockEvent.BreakEvent e) -> {
            if (TestHooks.onBeforeDestroyBlock(e.getLevel(), e.getPos(), e.getState())) e.setCanceled(true);
        });

        if (FMLEnvironment.dist == Dist.CLIENT) TestMod.onInitializeClient();

        modBus.addListener((RegisterGameTestsEvent event) -> TestHooks.loadTests(event::register));
    }

    private static void onInitializeClient() {
        var bus = NeoForge.EVENT_BUS;

        bus.addListener((ServerTickEvent.Pre e) -> ClientTestHooks.onServerTick(e.getServer()));
        bus.addListener((ScreenEvent.Opening e) -> {
            if (ClientTestHooks.onOpenScreen(e.getScreen())) e.setCanceled(true);
        });
        bus.addListener((RegisterClientCommandsEvent e) -> Exporter.register(e.getDispatcher()));
    }
}
