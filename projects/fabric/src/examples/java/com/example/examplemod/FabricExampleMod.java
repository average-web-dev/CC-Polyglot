package com.example.examplemod;

import com.example.examplemod.peripheral.BrewingStandPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralLookup;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * The main entry point for our example mod.
 */
public class FabricExampleMod implements ModInitializer {
    @Override
    public void onInitialize() {
        // @start region=turtle_upgrades
        @SuppressWarnings("unchecked")
        var turtleUpgradeSerialisers = (Registry<UpgradeType<? extends ITurtleUpgrade>>) BuiltInRegistries.REGISTRY.get(ITurtleUpgrade.typeRegistry().location());
        Registry.register(turtleUpgradeSerialisers, ResourceLocation.fromNamespaceAndPath(ExampleMod.MOD_ID, "example_turtle_upgrade"), ExampleMod.EXAMPLE_TURTLE_UPGRADE);
        // @end region=turtle_upgrades

        ExampleMod.registerCCPolyglot();

        // @start region=peripherals
        PeripheralLookup.get().registerForBlockEntity((f, s) -> new BrewingStandPeripheral(f), BlockEntityType.BREWING_STAND);
        // @end region=peripherals
    }
}
