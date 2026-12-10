// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.recipe.ConversionRecipe;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * {@linkplain ConversionRecipe Conversion recipes} between CC: Tweaked's items and ours, in both directions, for the
 * items whose base recipe both mods have (#76): with both mods installed, such a recipe may give either mod's item.
 * <p>
 * The recipes name CC: Tweaked's items, so they only load when it is installed: the JSON carries the load conditions
 * of both loaders. The common {@link RecipeProvider} cannot write those, so the files are written here.
 */
final class ConversionRecipeProvider implements DataProvider {
    private static final String CC_TWEAKED = "computercraft";

    private static final List<String> ITEMS = List.of(
        "computer_normal", "computer_advanced", "computer_command",
        "turtle_normal", "turtle_advanced",
        "pocket_computer_normal", "pocket_computer_advanced",
        "monitor_normal", "monitor_advanced",
        "wired_modem", "cable", "wireless_modem_normal", "wireless_modem_advanced",
        "disk_drive", "printer", "speaker",
        "disk"
    );

    private final PackOutput.PathProvider recipes;

    ConversionRecipeProvider(PackOutput output) {
        recipes = output.createPathProvider(PackOutput.Target.DATA_PACK, "recipe");
    }

    @Override
    public CompletableFuture<?> run(CachedOutput output) {
        List<CompletableFuture<?>> files = new ArrayList<>();
        for (var item : ITEMS) {
            var theirs = ResourceLocation.fromNamespaceAndPath(CC_TWEAKED, item);
            var ours = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, item);
            files.add(save(output, "conversion/from_cc_tweaked/" + item, theirs, ours));
            files.add(save(output, "conversion/to_cc_tweaked/" + item, ours, theirs));
        }
        return CompletableFuture.allOf(files.toArray(CompletableFuture[]::new));
    }

    private CompletableFuture<?> save(CachedOutput output, String name, ResourceLocation from, ResourceLocation to) {
        var json = new JsonObject();
        json.addProperty("type", ModRegistry.RecipeSerializers.CONVERSION.id().toString());
        json.addProperty("category", "misc");
        json.addProperty("group", CCPolyglotAPI.MOD_ID + ":conversion");

        var ingredient = new JsonObject();
        ingredient.addProperty("item", from.toString());
        var ingredients = new JsonArray();
        ingredients.add(ingredient);
        json.add("ingredients", ingredients);

        var result = new JsonObject();
        result.addProperty("count", 1);
        result.addProperty("id", to.toString());
        json.add("result", result);

        var neoForge = new JsonObject();
        neoForge.addProperty("type", "neoforge:mod_loaded");
        neoForge.addProperty("modid", CC_TWEAKED);
        json.add("neoforge:conditions", single(neoForge));

        var fabric = new JsonObject();
        fabric.addProperty("condition", "fabric:all_mods_loaded");
        var mods = new JsonArray();
        mods.add(CC_TWEAKED);
        fabric.add("values", mods);
        json.add("fabric:load_conditions", single(fabric));

        return DataProvider.saveStable(output, json, recipes.json(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name)));
    }

    private static JsonArray single(JsonObject object) {
        var array = new JsonArray();
        array.add(object);
        return array;
    }

    @Override
    public String getName() {
        return "Conversion recipes";
    }
}
