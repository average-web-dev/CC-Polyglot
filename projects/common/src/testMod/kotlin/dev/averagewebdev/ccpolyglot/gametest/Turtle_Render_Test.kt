// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.client.turtle.HandModels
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
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestHelper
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

    /** Look at the turtle's front (it faces north) from two blocks away, a little from the left and above. */
    private fun GameTestHelper.lookAtTurtle() = positionAt(BlockPos(1, 2, 0), yRot = -25.0f, xRot = 35.0f)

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
        }
        thenScreenshot()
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
    }
}
