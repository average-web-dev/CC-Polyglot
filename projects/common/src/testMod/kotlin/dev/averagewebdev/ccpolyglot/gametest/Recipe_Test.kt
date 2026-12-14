// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.craftItem
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers
import dev.averagewebdev.ccpolyglot.shared.integration.UpgradeRecipeGenerator
import dev.averagewebdev.ccpolyglot.shared.recipe.ConversionRecipe
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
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
     * The upgrade recipes our JEI and REI plugins show ([UpgradeRecipeGenerator]) take any item the crafting recipe
     * takes, not only an upgrade's crafting item, and lead to turtles with two upgrades.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Recipe_mod_upgrade_recipes(context: GameTestHelper) = context.sequence {
        thenExecute {
            val registries = context.level.registryAccess()
            val generator = UpgradeRecipeGenerator({ it }, registries)

            // The drill and the battery are no upgrade's crafting item: the generic tool and the equipment take them. Both
            // hold energy, so they are equipment for a pocket computer.
            for ((id, upgrade) in listOf("energy_drill" to "tool", "battery" to "equipment")) {
                val item = ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", id)))
                assertTrue(generator.isUpgrade(item), "$id is an upgrade")

                val (turtles, pockets) = generator.findRecipesWithInput(item)
                    .map { it.getResultItem(registries) }
                    .partition { it.item is TurtleItem }
                assertEquals(2, turtles.size, "A normal and an advanced turtle with $id")
                assertEquals(2, pockets.size, "A normal and an advanced pocket computer with $id")
                for (pocket in pockets) {
                    assertEquals(
                        ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "equipment"),
                        PocketComputerItem.getUpgradeWithData(pocket)?.holder()?.key()?.location(),
                        "The pocket computer equips the $id",
                    )
                }
                val turtle = turtles[0]
                val right = TurtleItem.getUpgradeWithData(turtle, TurtleSide.RIGHT) ?: throw GameTestAssertException("No upgrade on $turtle")
                assertEquals(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, upgrade), right.holder().key().location())
                assertEquals(item.item, right.upgradeItem.item, "The turtle keeps the $id")
            }

            assertFalse(generator.isUpgrade(ItemStack(Items.DIRT)), "Dirt is no upgrade")

            // A mining crafting turtle comes from a mining turtle with a crafting table, or the other way round.
            val pickaxe = TurtleUpgrades.instance().get(registries, ItemStack(Items.DIAMOND_PICKAXE))!!
            val table = TurtleUpgrades.instance().get(registries, ItemStack(Items.CRAFTING_TABLE))!!
            val turtle = ModRegistry.Items.TURTLE_ADVANCED.get()
            val ways = generator.findRecipesWithOutput(RecipeModHelpers.turtle(turtle, pickaxe, table))
            assertEquals(2, ways.size, "Two ways to a turtle with two upgrades")

            // A turtle with one upgrade takes every upgrade on its other side.
            val usages = generator.findRecipesWithInput(RecipeModHelpers.turtle(turtle, null, pickaxe))
            assertEquals(RecipeModHelpers.turtleUpgrades(registries).size, usages.size)
            assertTrue(
                usages.any { TurtleItem.getUpgrade(it.getResultItem(registries), TurtleSide.LEFT) == table.upgrade() },
                "The crafting table is one of them",
            )
        }
    }
}
