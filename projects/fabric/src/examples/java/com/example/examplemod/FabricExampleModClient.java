package com.example.examplemod;

import dev.averagewebdev.ccrhino.api.client.FabricCCRhinoAPIClient;
import dev.averagewebdev.ccrhino.api.client.turtle.TurtleUpgradeModeller;
import net.fabricmc.api.ClientModInitializer;

public class FabricExampleModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // @start region=turtle_modellers
        FabricCCRhinoAPIClient.registerTurtleUpgradeModeller(ExampleMod.EXAMPLE_TURTLE_UPGRADE, TurtleUpgradeModeller.flatItem());
        // @end region=turtle_modellers
    }
}
