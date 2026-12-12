// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.upgrades;

import com.mojang.serialization.Codec;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Codec for an {@link Ingredient} which writes ingredients representing a single item as a plain string.
 * <p>
 * Since Minecraft 1.21.2 the vanilla ingredient codec does this itself (an item id, a {@code #tag} or a list).
 */
public final class ItemOrIngredient {
    private ItemOrIngredient() {
    }

    public static final Codec<Ingredient> CODEC = Ingredient.CODEC;
}
