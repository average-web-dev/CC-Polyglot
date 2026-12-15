// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.client.turtle.HandModels
import dev.averagewebdev.ccpolyglot.client.turtle.ModuleIcons
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleEquipmentModeller
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks
import dev.averagewebdev.ccpolyglot.gametest.api.ClientGameTest
import dev.averagewebdev.ccpolyglot.gametest.api.ClientTestHelper
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
import dev.averagewebdev.ccpolyglot.gametest.api.positionAt
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnClient
import dev.averagewebdev.ccpolyglot.gametest.api.thenScreenshot
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

/**
 * How turtles draw what they carry (#97 P6, #123). Each test places its own turtle in the default structure and reads
 * the client's copy at that position, never a turtle by label (#136). The screenshots are for looking at; the checks
 * are on what the client decided to draw.
 */
class Turtle_Render_Test {
    private val pos = BlockPos(2, 2, 2)

    private fun GameTestHelper.placeTurtle(): TurtleAccessInternal {
        setBlock(pos, ModRegistry.Blocks.TURTLE_ADVANCED.get())
        return getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_ADVANCED.get()).access as TurtleAccessInternal
    }

    private fun GameTestHelper.placeTurtleWithHands(left: ItemStack, right: ItemStack): TurtleAccessInternal {
        val turtle = placeTurtle()
        turtle.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
        turtle.hands.set(TurtleSide.LEFT, left)
        turtle.hands.set(TurtleSide.RIGHT, right)
        return turtle
    }

    /** Put the camera somewhere, with empty hands: an item an earlier test left there would show in the picture. */
    private fun GameTestHelper.camera(at: BlockPos, yRot: Float, xRot: Float) {
        positionAt(at, yRot, xRot)
        level.randomPlayer!!.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY)
    }

    /** Look at the turtle's front (it faces north) from two blocks away, a little from the left and above. */
    private fun GameTestHelper.lookAtTurtle() = camera(BlockPos(1, 2, 0), yRot = -25.0f, xRot = 35.0f)

    /** Look at the turtle's back and right side. */
    private fun GameTestHelper.lookAtBack() = camera(BlockPos(4, 2, 3), yRot = 117.0f, xRot = 35.0f)

    /** Look down onto the turtle's head from just in front of it. */
    private fun GameTestHelper.lookAtHead() = camera(BlockPos(2, 3, 1), yRot = 0.0f, xRot = 65.0f)

    /** The client's copy of the turtle this test placed. */
    private fun ClientTestHelper.turtle(helper: GameTestHelper): TurtleBlockEntity =
        minecraft.level!!.getBlockEntity(helper.absolutePos(pos)) as TurtleBlockEntity

    /**
     * Hands without a look draw their item through the item renderer: a chest (drawn by its own renderer) as a small
     * block, a shield (its own renderer too) flat at the side.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Hands_item_renderer(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.placeTurtleWithHands(ItemStack(Items.CHEST), ItemStack(Items.SHIELD))
            helper.lookAtTurtle()
        }
        thenIdle(5)
        thenOnClient {
            val turtle = turtle(helper)
            val chest = turtle.getHandItem(TurtleSide.LEFT)
            val shield = turtle.getHandItem(TurtleSide.RIGHT)
            assertEquals(Items.CHEST, chest.item, "The client knows the left hand")
            assertEquals(Items.SHIELD, shield.item, "The client knows the right hand")

            assertTrue(TurtleLooks.of(chest).hand().isEmpty, "A chest has no look of its own")
            assertEquals(TurtleEquipmentModeller.blockTransform(TurtleSide.LEFT), HandModels.placement(chest, TurtleSide.LEFT), "A chest is a small block")
            assertTrue(TurtleLooks.of(shield).hand().isEmpty, "A shield has no look of its own")
            assertTrue(!TurtleEquipmentModeller.isSmallBlock(shield), "A shield is drawn flat")
            assertEquals(ItemDisplayContext.FIXED, HandModels.displayContext(shield), "A shield is drawn as an item frame shows it")
            assertEquals(ItemDisplayContext.NONE, HandModels.displayContext(chest))
        }
        thenScreenshot()
        thenExecute { helper.lookAtBack() }
        thenScreenshot("back")
    }

    /** Items with a look of their own (the tank, shulker boxes) draw the look's slab instead of the item. */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Hand_look(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.placeTurtleWithHands(ItemStack(ModRegistry.Items.TANK.get()), ItemStack(Items.MAGENTA_SHULKER_BOX))
            helper.lookAtTurtle()
        }
        thenIdle(5)
        thenOnClient {
            val turtle = turtle(helper)
            for (side in TurtleSide.entries) {
                val look = TurtleLooks.of(turtle.getHandItem(side)).hand()
                assertTrue(look.isPresent, "The $side hand's item has a look")
            }
            assertEquals(
                TurtleEquipmentModeller.slabModel(TurtleEquipmentModeller.TANK_MODEL, TurtleSide.LEFT),
                TurtleLooks.of(turtle.getHandItem(TurtleSide.LEFT)).hand().get().left(),
            )
        }
        thenScreenshot()
        thenExecute { helper.lookAtBack() }
        thenScreenshot("back")
    }

    /**
     * Module slots are buttons on the head, each module's inventory icon on its button: five slots (three upgrades of
     * one slot each on the advanced turtle's two) make a 3 × 3 grid, an empty slot an empty button. The turtle item in
     * the player's hand bakes the same into its model.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Module_icons(helper: GameTestHelper) = helper.sequence {
        val modules = listOf(ItemStack(Items.COMPASS), ItemStack(Items.WATER_BUCKET), ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack(Items.MAGENTA_SHULKER_BOX))
        thenExecute {
            val registries = helper.level.registryAccess()
            val turtle = helper.placeTurtle()
            for (slot in 0 until 3) turtle.upgradeSlots.set(slot, ItemStack(Items.AMETHYST_SHARD))
            assertEquals(5, turtle.modules.size(), "Three upgrades add a module slot each")

            var item = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
            for (slot in 0 until 3) item = TurtleItem.withUpgrade(item, registries, ItemStack(Items.AMETHYST_SHARD))
            for ((slot, stack) in modules.withIndex()) {
                if (stack.isEmpty) continue
                val module = TurtleModules.moduleOf(registries, stack) ?: throw AssertionError("$stack is a module")
                turtle.modules.set(slot, module)
            }
            // The same slots as the placed turtle, where crafting would fill the empty one.
            item.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), turtle.modules.contents())

            helper.lookAtTurtle()
            helper.level.randomPlayer!!.setItemInHand(InteractionHand.MAIN_HAND, item)
        }
        thenIdle(5)
        thenOnClient {
            val turtle = turtle(helper)
            assertEquals(5, turtle.moduleSlots, "The client knows the module slots")
            assertEquals(5, ModuleIcons.layout(turtle.moduleSlots).size, "One button per slot")
            for ((slot, stack) in modules.withIndex()) {
                assertEquals(stack.item, turtle.getModuleItem(slot).item, "The client knows module $slot")
            }
        }
        // With the GUI, so the turtle item in the hand shows.
        thenScreenshot(showGui = true)
        thenExecute { helper.lookAtHead() }
        thenScreenshot("head")
        thenExecute { helper.lookAtBack() }
        thenScreenshot("back")
    }

    /**
     * The first module that holds items is worn on the back, chosen by the server: with a tank in slot 0 and a shulker
     * box in slot 1, the box (its look's back model); without the box, nothing; a bundle (an item holder without a
     * look, as another mod's backpack) as an item frame would show it.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Back_module(helper: GameTestHelper) = helper.sequence {
        lateinit var turtle: TurtleAccessInternal
        thenExecute {
            val registries = helper.level.registryAccess()
            turtle = helper.placeTurtle()
            turtle.modules.set(0, TurtleModules.moduleOf(registries, ItemStack(ModRegistry.Items.TANK.get())))
            turtle.modules.set(1, TurtleModules.moduleOf(registries, ItemStack(Items.MAGENTA_SHULKER_BOX)))
            assertEquals(1, turtle.modules.backSlot(), "The shulker box is worn on the back, the tank is not")
            helper.lookAtBack()
        }
        thenIdle(5)
        thenOnClient {
            val back = turtle(helper).backModuleItem
            assertEquals(Items.MAGENTA_SHULKER_BOX, back.item, "The client knows the back module")
            assertTrue(TurtleLooks.of(back).back().isPresent, "A shulker box has a back model")
        }
        thenScreenshot()
        thenExecute {
            turtle.modules.set(1, null)
            assertEquals(-1, turtle.modules.backSlot(), "Nothing is worn on the back")
        }
        thenIdle(5)
        thenOnClient { assertTrue(turtle(helper).backModuleItem.isEmpty, "The client knows the back is empty") }
        thenScreenshot("empty")
        thenExecute {
            turtle.modules.set(1, TurtleModules.moduleOf(helper.level.registryAccess(), ItemStack(Items.BUNDLE)))
            assertEquals(1, turtle.modules.backSlot(), "A bundle holds items, so it is worn on the back")
        }
        thenIdle(5)
        thenOnClient {
            val back = turtle(helper).backModuleItem
            assertEquals(Items.BUNDLE, back.item)
            assertTrue(TurtleLooks.of(back).back().isEmpty, "A bundle has no back model: drawn as the item")
        }
        thenScreenshot("item")
    }

    /**
     * A module whose look has a body changes the whole turtle: the test mod's energy cell draws a frame around the
     * body and the cell inside, instead of the turtle's own body.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Body_look(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val cell = ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "energy_cell")))
            turtle.modules.set(0, TurtleModules.moduleOf(helper.level.registryAccess(), cell))
            helper.lookAtTurtle()
        }
        thenIdle(5)
        thenOnClient {
            val module = turtle(helper).getModuleItem(0)
            assertEquals("cctest:energy_cell", BuiltInRegistries.ITEM.getKey(module.item).toString(), "The client knows the module")
            assertTrue(TurtleLooks.of(module).body().isPresent, "The energy cell has a body look")
        }
        thenScreenshot()
        thenExecute { helper.lookAtBack() }
        thenScreenshot("back")
    }
}
