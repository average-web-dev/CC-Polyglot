// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.core.TestUpgradeHook
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity
import dev.averagewebdev.ccpolyglot.shared.turtle.core.MoveDirection
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurnDirection
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleMoveCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleTurnCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.level.block.Blocks
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

/**
 * A turtle's upgrade slots and the attributes its upgrades change (#97 P1). The upgrades are the test mod's
 * definitions in `data/cctest/cc_polyglot/upgrade`: a diamond (capacity and rates), an emerald (speed), redstone (the
 * test hook, through a tag) and lapis (pocket computers only).
 */
class Turtle_Upgrade_Test {
    private val pos = BlockPos(2, 1, 2)

    private fun GameTestHelper.placeTurtle(advanced: Boolean = false): TurtleBlockEntity {
        val block = if (advanced) ModRegistry.Blocks.TURTLE_ADVANCED.get() else ModRegistry.Blocks.TURTLE_NORMAL.get()
        val type = if (advanced) ModRegistry.BlockEntities.TURTLE_ADVANCED.get() else ModRegistry.BlockEntities.TURTLE_NORMAL.get()
        setBlock(pos, block)
        return getBlockEntity(pos, type)
    }

    private val TurtleBlockEntity.internal get() = access as TurtleAccessInternal

    private fun TurtleCommandResult.assertSuccess() = assertTrue(isSuccess, "Command failed: $errorMessage")

    /** A normal turtle has one upgrade slot, an advanced one four; only turtle upgrades go in, one at a time. */
    @GameTest(template = Structures.DEFAULT)
    fun Slots_per_tier(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val normal = helper.placeTurtle().internal.upgradeSlots
            assertEquals(1, normal.size())
            assertTrue(normal.set(0, ItemStack(Items.DIAMOND)), "A diamond is an upgrade")
            assertFalse(normal.set(1, ItemStack(Items.DIAMOND)), "A normal turtle has no second slot")
            assertFalse(normal.set(0, ItemStack(Items.STONE)), "Stone is no upgrade")
            assertFalse(normal.set(0, ItemStack(Items.LAPIS_LAZULI)), "Lapis is an upgrade for pocket computers only")
            assertFalse(normal.set(0, ItemStack(Items.DIAMOND, 2)), "One upgrade per slot")
            assertEquals(Items.DIAMOND, normal.get(0).item)

            val advanced = helper.placeTurtle(advanced = true).internal.upgradeSlots
            assertEquals(4, advanced.size())
            assertTrue(advanced.set(3, ItemStack(Items.EMERALD)))
        }
    }

    /**
     * Upgrades change the attributes in vanilla's order, each copy counts, and of two definitions for an item the
     * first by id applies (`capacity`, not `capacity_again`).
     */
    @GameTest(template = Structures.DEFAULT)
    fun Attributes_follow_upgrades(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle(advanced = true).internal
            val attributes = { turtle.attributes }
            assertEquals(2_000_000, attributes().getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get()))

            turtle.upgradeSlots.set(0, ItemStack(Items.DIAMOND))
            turtle.upgradeSlots.set(1, ItemStack(Items.DIAMOND))
            turtle.upgradeSlots.set(2, ItemStack(Items.EMERALD))
            assertEquals(6_000_000, attributes().getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get()), "Two diamonds: base + 2 x base")
            assertEquals(12_000, attributes().getInt(ModRegistry.CarrierAttributes.CHARGE_RATE.get()))
            assertEquals(11_000, attributes().getInt(ModRegistry.CarrierAttributes.DISCHARGE_RATE.get()))
            assertEquals(400, attributes().getInt(ModRegistry.CarrierAttributes.BURN_RATE.get()), "x 2 per diamond")
            assertEquals(4, attributes().getInt(ModRegistry.CarrierAttributes.MOVE_TICKS.get()))
            assertEquals(60, attributes().getInt(ModRegistry.CarrierAttributes.ENERGY_PER_MOVE.get()))
            assertEquals(8, attributes().getInt(ModRegistry.CarrierAttributes.ACTION_TICKS.get()), "Untouched")

            turtle.upgradeSlots.set(1, ItemStack.EMPTY)
            assertEquals(4_000_000, attributes().getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get()), "One diamond left")
        }
    }

    /** A broken turtle keeps its upgrades in its item, and has them again when it is placed. */
    @GameTest(template = Structures.DEFAULT)
    fun Upgrades_stay_with_the_item(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle(advanced = true)
            turtle.internal.upgradeSlots.set(2, ItemStack(Items.EMERALD))

            val item = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
            item.applyComponents(turtle.collectComponents())
            assertEquals(Items.EMERALD, item.get(ModRegistry.DataComponents.TURTLE_UPGRADES.get())!!.stream().toList()[2].item)

            helper.setBlock(pos, Blocks.AIR)
            val placed = helper.placeTurtle(advanced = true)
            placed.applyComponentsFromItemStack(item)
            assertEquals(Items.EMERALD, placed.internal.upgradeSlots.get(2).item)
            assertEquals(4, placed.internal.attributes.getInt(ModRegistry.CarrierAttributes.MOVE_TICKS.get()))
        }
    }

    /** An upgrade's hook is told when it is fitted and removed, and updated every tick in between. */
    @GameTest(template = Structures.DEFAULT)
    fun Hook_runs(helper: GameTestHelper) = helper.sequence {
        val at = helper.absolutePos(pos)
        thenExecute {
            val turtle = helper.placeTurtle().internal
            turtle.upgradeSlots.set(0, ItemStack(Items.REDSTONE))
        }
        thenIdle(3)
        thenExecute {
            assertEquals(listOf("attached 0"), TestUpgradeHook.events(at))
            assertTrue(TestUpgradeHook.updates(at) >= 2, "Updated every tick: ${TestUpgradeHook.updates(at)}")
            helper.getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_NORMAL.get()).internal.upgradeSlots.set(0, ItemStack.EMPTY)
            assertEquals(listOf("attached 0", "detached 0"), TestUpgradeHook.events(at))

            helper.getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_NORMAL.get()).internal.upgradeSlots.set(0, ItemStack(Items.REDSTONE))
            helper.setBlock(pos, Blocks.AIR)
            assertEquals(listOf("attached 0", "detached 0", "attached 0", "detached 0"), TestUpgradeHook.events(at), "Removed with the turtle")
        }
    }

    /** The turtle's energy follows its upgrades: capacity, rates and the burner; a lower capacity loses what is over it. */
    @GameTest(template = Structures.DEFAULT)
    fun Energy_follows_upgrades(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val brain = turtle.access as TurtleBrain
            assertEquals(400_000, turtle.access.energyCapacity)
            assertEquals(50, brain.burner.rate)

            brain.upgradeSlots.set(0, ItemStack(Items.DIAMOND))
            assertEquals(800_000, turtle.access.energyCapacity, "base + 1 x base")
            assertEquals(3_000, brain.maxChargeRate)
            assertEquals(2_500, brain.maxDischargeRate)
            assertEquals(100, brain.burner.rate)

            brain.setOwnEnergy(700_000)
            assertEquals(700_000, turtle.access.energyLevel)
            brain.upgradeSlots.set(0, ItemStack.EMPTY)
            assertEquals(400_000, turtle.access.energyLevel, "Clamped to the lower capacity")
            brain.upgradeSlots.set(0, ItemStack(Items.DIAMOND))
            assertEquals(400_000, turtle.access.energyLevel, "What was over it is lost")
        }
    }

    /** A move costs and takes what the turtle's upgrades say, and the client is told how long its animation runs. */
    @GameTest(template = Structures.DEFAULT)
    fun Moves_follow_upgrades(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val brain = helper.placeTurtle().access as TurtleBrain
            brain.upgradeSlots.set(0, ItemStack(Items.EMERALD))
            brain.setOwnEnergy(1_000)

            TurtleMoveCommand(MoveDirection.UP).execute(brain).assertSuccess()
            assertEquals(1_000 - 3 * Config.turtleEnergyPerMove, brain.energyLevel, "x 3 per emerald")
            val tag = brain.owner.getUpdateTag(helper.level.registryAccess())
            assertEquals(TurtleAnimation.MOVE_UP.ordinal, tag.getInt("Animation"))
            assertEquals(Config.turtleMoveTicks / 2, tag.getInt("AnimationTicks"), "Half the move ticks")

            TurtleTurnCommand(TurnDirection.LEFT).execute(brain).assertSuccess()
            assertEquals(Config.turtleTurnTicks / 2, brain.owner.getUpdateTag(helper.level.registryAccess()).getInt("AnimationTicks"))

            brain.upgradeSlots.set(0, ItemStack.EMPTY)
            TurtleTurnCommand(TurnDirection.LEFT).execute(brain).assertSuccess()
            assertEquals(Config.turtleTurnTicks, brain.owner.getUpdateTag(helper.level.registryAccess()).getInt("AnimationTicks"))
        }
    }

    /** A turtle item's capacity and rates follow the upgrades it carries. */
    @GameTest(template = Structures.DEFAULT)
    fun Item_energy_follows_upgrades(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val stack = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
            val item = stack.item as TurtleItem
            assertEquals(2_000_000, item.getEnergyCapacity(stack))

            stack.set(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND))))
            assertEquals(6_000_000, item.getEnergyCapacity(stack))
            assertEquals(12_000, item.getMaxChargeRate(stack))
            TurtleItem.setEnergy(stack, 5_000_000)
            assertEquals(5_000_000, item.getEnergy(stack))
        }
    }
}
