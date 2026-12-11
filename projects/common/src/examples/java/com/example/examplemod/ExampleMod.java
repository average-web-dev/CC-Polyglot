package com.example.examplemod;

import com.example.examplemod.data.TurtleUpgradeProvider;
import com.example.examplemod.peripheral.FurnacePeripheral;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import net.minecraft.core.component.DataComponents;

/**
 * Our example mod, containing the various things we register.
 * <p>
 * This isn't an especially good template to follow! It's convenient for our example mod (as we need to be multi-loader
 * compatible), but there's a good chance there's a better pattern to follow. For example, on Forge you'd use
 * {@code DeferredRegister} to register things), and multi-loader mods probably have their own abstractions.
 * <p>
 * See {@code FabricExampleMod} and {@code ForgeExampleMod} for the actual mod entrypoints.
 */
public final class ExampleMod {
    public static final String MOD_ID = "examplemod";

    /**
     * The upgrade type for our example turtle upgrade. See the documentation for {@link UpgradeType} or
     * {@code FabricExampleMod}/{@code ForgeExampleMod} for how this is registered.
     * <p>
     * This only defines the upgrade type. See {@link TurtleUpgradeProvider} for defining the actual upgrade.
     */
    // @start region=turtle_upgrades
    public static final UpgradeType<ExampleTurtleUpgrade> EXAMPLE_TURTLE_UPGRADE = UpgradeType.simpleWithCustomItem(
        ExampleTurtleUpgrade::new
    );
    // @end region=turtle_upgrades

    public static void registerCCPolyglot() {
        // @start region=generic_source
        CCPolyglotAPI.registerGenericSource(new FurnacePeripheral());
        // @end region=generic_source

        // @start region=details
        VanillaDetailRegistries.ITEM_STACK.addProvider((out, stack) -> {
            var food = stack.get(DataComponents.FOOD);
            if (food == null) return;

            out.put("saturation", food.saturation());
            out.put("nutrition", food.nutrition());
        });
        // @end region=details

        ExampleAPI.register();
    }
}
