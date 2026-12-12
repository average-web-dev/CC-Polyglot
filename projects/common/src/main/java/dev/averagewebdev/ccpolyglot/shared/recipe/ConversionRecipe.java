// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Converts one item into its counterpart of another mod, such as CC: Tweaked's computer into ours (#76).
 * <p>
 * Only an item without state converts: one that has components other than its name and colour (a computer or disk
 * id, turtle upgrades or fuel, …) does not match, as that state cannot move to the other mod. The result is a fresh
 * item, keeping only the name and colour.
 */
public final class ConversionRecipe extends CustomShapelessRecipe {
    public static final MapCodec<ConversionRecipe> CODEC = ShapelessRecipeSpec.CODEC.xmap(ConversionRecipe::new, CustomShapelessRecipe::toSpec);
    public static final StreamCodec<RegistryFriendlyByteBuf, ConversionRecipe> STREAM_CODEC = ShapelessRecipeSpec.STREAM_CODEC.map(ConversionRecipe::new, CustomShapelessRecipe::toSpec);
    public static final RecipeSerializer<ConversionRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    /** The components the result keeps. */
    private static final Set<DataComponentType<?>> KEPT = Set.of(DataComponents.CUSTOM_NAME, DataComponents.DYED_COLOR);

    /** Components an item may have without being refused, but which the result does not keep. */
    private static final Set<DataComponentType<?>> IGNORED = Set.of(DataComponents.REPAIR_COST);

    public ConversionRecipe(ShapelessRecipeSpec recipe) {
        super(recipe);
        if (recipe.ingredients().size() != 1) throw new IllegalArgumentException("A conversion has one ingredient");
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        var item = single(input);
        return item != null && toSpec().ingredients().getFirst().test(item) && isConvertible(item);
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        var item = single(input);
        if (item == null) return ItemStack.EMPTY;

        var result = toSpec().result().create();
        for (var type : KEPT) copy(item, result, type);
        return result;
    }

    @Override
    public RecipeSerializer<ConversionRecipe> getSerializer() {
        return SERIALIZER;
    }

    private static @Nullable ItemStack single(CraftingInput input) {
        if (input.ingredientCount() != 1) return null;
        for (var item : input.items()) {
            if (!item.isEmpty()) return item;
        }
        return null;
    }

    private static boolean isConvertible(ItemStack item) {
        for (var component : item.getComponentsPatch().entrySet()) {
            var type = component.getKey();
            if (!KEPT.contains(type) && !IGNORED.contains(type)) return false;
        }
        return true;
    }

    private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
        var value = from.get(type);
        if (value != null) to.set(type, value);
    }
}
