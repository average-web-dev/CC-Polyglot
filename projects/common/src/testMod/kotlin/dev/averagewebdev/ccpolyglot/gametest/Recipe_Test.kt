// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.craftItem
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.recipe.ConversionRecipe
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.item.crafting.RecipeType
import org.junit.jupiter.api.Assertions.assertEquals
import java.util.*

class Recipe_Test {
    /**
     * Test that crafting results contain NBT data.
     *
     * Mostly useful for Fabric, where we need a mixin for this.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Craft_result_has_nbt(context: GameTestHelper) = context.sequence {
        thenExecute {
            val result = context.craftItem(
                ItemStack(Items.SKELETON_SKULL),
                ItemStack(ModRegistry.Items.COMPUTER_ADVANCED.get()),
            )

            val profile = GameProfile(UUID.fromString("f3c8d69b-0776-4512-8434-d1b2165909eb"), "dan200")

            val tag = DataComponentPatch.builder().set(DataComponents.PROFILE, ResolvableProfile(profile)).build()
            assertEquals(tag, result.componentsPatch, "Expected NBT tags to be the same")
        }
    }

    /**
     * The conversion recipes between CC: Tweaked's items and ours only load when CC: Tweaked is installed (#76).
     */
    @GameTest(template = Structures.DEFAULT)
    fun Conversions_only_with_cc_tweaked(context: GameTestHelper) = context.sequence {
        thenExecute {
            val conversions = context.level.server.recipeManager.getAllRecipesFor(RecipeType.CRAFTING).filter { it.value is ConversionRecipe }
            val expected = if (Coexistence_Test.isCCTweakedInstalled()) 2 * Coexistence_Test.CONVERTIBLE.size else 0
            if (conversions.size != expected) {
                throw GameTestAssertException("Expected $expected conversion recipes, got ${conversions.map { it.id() }}")
            }
        }
    }
}
