// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.craftItem
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers
import dev.averagewebdev.ccpolyglot.shared.integration.UpgradeRecipeGenerator
import dev.averagewebdev.ccpolyglot.shared.recipe.ConversionRecipe
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.item.crafting.RecipeType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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

    /**
     * The recipes our JEI and REI plugins show ([UpgradeRecipeGenerator]) take any item the crafting recipe takes, not
     * only an upgrade's crafting item, and put modules into a turtle's module slots.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Recipe_mod_upgrade_recipes(context: GameTestHelper) = context.sequence {
        thenExecute {
            val registries = context.level.registryAccess()
            val generator = UpgradeRecipeGenerator({ it }, registries)

            // The drill and the battery are no upgrade's crafting item. Both hold energy, so they are the equipment
            // module of a turtle (the drill only as its store) and equipment for a pocket computer.
            for (id in listOf("energy_drill", "battery")) {
                val item = ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", id)))
                assertTrue(generator.isUpgrade(item), "$id is an upgrade")

                val (turtles, pockets) = generator.findRecipesWithInput(item)
                    .map { it.getResultItem(registries) }
                    .partition { it.item is TurtleItem }
                assertEquals(3, turtles.size, "A normal, an advanced and a netherite turtle with $id")
                assertEquals(3, pockets.size, "A normal, an advanced and a netherite pocket computer with $id")
                for (pocket in pockets) {
                    assertEquals(
                        ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "equipment"),
                        PocketComputerItem.getUpgradeWithData(pocket)?.holder()?.key()?.location(),
                        "The pocket computer equips the $id",
                    )
                }
                val module = TurtleItem.getModule(turtles[0], 0) ?: throw GameTestAssertException("No module in ${turtles[0]}")
                assertEquals(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "equipment"), module.holder().key().location())
                assertEquals(item.item, module.upgradeItem.item, "The turtle keeps the $id")
            }

            assertFalse(generator.isUpgrade(ItemStack(Items.DIRT)), "Dirt is no upgrade")
            assertFalse(generator.isUpgrade(ItemStack(Items.DIAMOND_PICKAXE)), "A tool is no module")

            // A turtle with a compass and a speaker comes from one with either, the other crafted in.
            val compass = TurtleModules.moduleOf(registries, ItemStack(Items.COMPASS))!!
            val speaker = TurtleModules.moduleOf(registries, ItemStack(ModRegistry.Items.SPEAKER.get()))!!
            val bare = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
            val withCompass = TurtleItem.withModule(bare, registries, compass)
            val ways = generator.findRecipesWithOutput(TurtleItem.withModule(withCompass, registries, speaker))
            assertEquals(2, ways.size, "Two ways to a turtle with two modules")

            // A turtle with a free module slot takes every module.
            val usages = generator.findRecipesWithInput(withCompass)
            assertEquals(RecipeModHelpers.turtleModules(registries).size, usages.size)
            assertTrue(
                usages.any { TurtleItem.getModule(it.getResultItem(registries), 1)?.upgrade() == speaker.upgrade() },
                "The speaker is one of them",
            )
        }
    }
}
