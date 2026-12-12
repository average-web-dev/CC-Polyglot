// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import dev.averagewebdev.ccpolyglot.export.Exporter;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
<<<<<<< HEAD
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
=======
import net.neoforged.neoforge.registries.RegisterEvent;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

@Mod("cctest")
public class TestMod {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("cctest");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("cctest");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "cctest");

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
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            StorageTestCapabilities.register(e, STORAGE_TEST_ENTITY.get());
            e.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> new BatteryEnergy(stack), BATTERY.get(), ENERGY_CELL.get(), ENERGY_DRILL.get());
        });

        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOW, (ServerStartedEvent e) -> TestHooks.onServerStarted(e.getServer()));
        bus.addListener((RegisterCommandsEvent e) -> CCTestCommand.register(e.getDispatcher(), e.getBuildContext()));
        bus.addListener((BreakBlockEvent e) -> {
            if (TestHooks.onBeforeDestroyBlock(e.getLevel(), e.getPos(), e.getState())) e.setCanceled(true);
        });

        if (FMLEnvironment.getDist() == Dist.CLIENT) TestMod.onInitializeClient();

        var tests = TestHooks.loadTests();
        modBus.addListener((RegisterEvent event) -> {
            for (var test : tests) event.register(Registries.TEST_FUNCTION, test.getId(), test::getFunction);
        });
        modBus.addListener((RegisterGameTestsEvent event) -> {
            for (var test : tests) event.registerTest(test.getId(), test.getInstance());
        });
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
