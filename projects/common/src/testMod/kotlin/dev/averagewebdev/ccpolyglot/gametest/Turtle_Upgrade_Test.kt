// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.ClientGameTest
import dev.averagewebdev.ccpolyglot.gametest.api.craftItem
import dev.averagewebdev.ccpolyglot.gametest.api.positionAt
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnClient
import dev.averagewebdev.ccpolyglot.gametest.api.thenScreenshot
import dev.averagewebdev.ccpolyglot.gametest.core.TestUpgradeHook
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import java.util.UUID
import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtlePeripheral
import dev.averagewebdev.ccpolyglot.shared.turtle.core.InteractDirection
import dev.averagewebdev.ccpolyglot.shared.turtle.core.MoveDirection
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurnDirection
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleMoveCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleTurnCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.crafting.TurtleGridCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandAction
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.HandsContainer
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.level.GameType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.Optional
import net.minecraft.world.item.crafting.SmithingRecipeInput
import net.minecraft.world.item.crafting.SmithingRecipe
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.resources.ResourceLocation
import net.minecraft.network.chat.Component
import net.minecraft.core.component.DataComponents
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI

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

    private fun GameTestHelper.placeTurtle(tier: CarrierTier): TurtleBlockEntity {
        if (tier != CarrierTier.NETHERITE) return placeTurtle(tier == CarrierTier.ADVANCED)
        setBlock(pos, ModRegistry.Blocks.TURTLE_NETHERITE.get())
        return getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_NETHERITE.get())
    }

    private val TurtleBlockEntity.internal get() = access as TurtleAccessInternal

    private fun TurtleCommandResult.assertSuccess() = assertTrue(isSuccess, "Command failed: $errorMessage")

    /**
     * A normal turtle has one upgrade slot, an advanced one four, a netherite one eight; only turtle upgrades go in, one
     * at a time.
     */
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

            val netherite = helper.placeTurtle(CarrierTier.NETHERITE).internal.upgradeSlots
            assertEquals(8, netherite.size())
            assertTrue(netherite.set(7, ItemStack(Items.EMERALD)))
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

    /**
     * A turtle crafted with a wireless modem has it as a module, whose device is there once the turtle is placed; broken
     * again, the turtle keeps the module in its item.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Modules_stay_with_the_item(helper: GameTestHelper) = helper.sequence {
        lateinit var turtle: TurtleBlockEntity
        thenExecute {
            val crafted = helper.craftItem(
                ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), ItemStack(ModRegistry.Items.TURTLE_NORMAL.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            )
            turtle = helper.placeTurtle()
            turtle.applyComponentsFromItemStack(crafted)
            assertEquals(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), turtle.internal.modules.get(0)!!.item().item)
        }
        thenWaitUntil { helper.assertTrue(turtle.internal.modules.get(0)!!.device() != null, "The modem's device is attached") }
        thenExecute {
            val item = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            item.applyComponents(turtle.collectComponents())

            helper.setBlock(pos, Blocks.AIR)
            val placed = helper.placeTurtle()
            placed.applyComponentsFromItemStack(item)
            assertEquals(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get(), placed.internal.modules.get(0)!!.item().item, "The module came back")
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

    /**
     * Another computer reaches a turtle's upgrade slots, module slots and burner through its `turtle` device, moving
     * items to and from a chest: only what fits goes in, an upgrade whose module slots hold modules stays, and the
     * turtle itself is refused. The amethyst shard is the test mod's upgrade that adds a module slot.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Outside_access(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val chestPos = BlockPos(1, 1, 2)
            helper.setBlock(chestPos, Blocks.CHEST)
            val chest = helper.getBlockEntity(chestPos, BlockEntityType.CHEST)
            chest.setItem(0, ItemStack(Items.AMETHYST_SHARD))
            chest.setItem(1, ItemStack(Items.COMPASS))
            chest.setItem(2, ItemStack(Items.COAL, 10))
            chest.setItem(3, ItemStack(Items.STONE))

            val device = TurtlePeripheral(turtle)
            val other = NeighbourAccess(99, mapOf("chest" to BlockTargetPeripheral(chest)))

            assertEquals(1, device.pullUpgrade(other, "chest", 0, Optional.empty()), "The shard into the free slot")
            assertEquals(Items.AMETHYST_SHARD, turtle.internal.upgradeSlots.get(0).item)
            assertEquals(1, device.getUpgrades().items().size)
            assertEquals(3, device.getModules().size(), "Two module slots and the shard's")
            assertEquals(0, device.pullUpgrade(other, "chest", 3, Optional.empty()), "Stone is no upgrade")
            assertEquals(0, device.pullModule(other, "chest", 3, Optional.empty()), "nor a module")

            assertEquals(1, device.pullModule(other, "chest", 1, Optional.of(2)), "The compass into the third module slot")
            assertEquals(Items.COMPASS, turtle.internal.modules.get(2)!!.item().item)
            assertTrue(chest.getItem(1).isEmpty)
            val error = assertThrows(ScriptException::class.java) { device.pushUpgrade(other, 0, "chest", Optional.empty()) }
            assertEquals(TurtleErrorCodes.SLOTS_IN_USE, error.error.code())

            assertEquals(1, device.pushModule(other, 2, "chest", Optional.of(5)))
            assertEquals(Items.COMPASS, chest.getItem(5).item)
            assertEquals(1, device.pushUpgrade(other, 0, "chest", Optional.empty()), "Without the module the shard may go")
            assertTrue(turtle.internal.upgradeSlots.get(0).isEmpty)

            assertEquals(4, device.pullBurner(other, "chest", 2, Optional.of(4)))
            assertEquals(4, turtle.internal.burner.item.count)
            assertEquals(0, device.pullBurner(other, "chest", 3, Optional.empty()), "Stone is no fuel")
            assertEquals(4, device.pushBurner(other, "chest", Optional.empty(), Optional.empty()))
            assertTrue(turtle.internal.burner.item.isEmpty)

            val own = NeighbourAccess(turtle.createServerComputer().id, mapOf("chest" to BlockTargetPeripheral(chest)))
            val denied = assertThrows(ScriptException::class.java) { device.pullModule(own, "chest", 5, Optional.empty()) }
            assertEquals("EPERM", denied.error.code(), "The turtle never changes its own upgrades")
        }
    }

    /**
     * The turtle screen's "Modules & Upgrades" page: its slots are there only while the page is shown, take only
     * their kind, and shift-clicking fills them first; an upgrade whose module slots hold modules cannot be taken.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Modules_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val brain = turtle.internal as TurtleBrain
            val player = helper.makeMockPlayer(GameType.SURVIVAL)
            val menu = TurtleMenu.ofBrain(0, player.inventory, brain)
            val upgrade = menu.getSlot(TurtleMenu.UPGRADE_SLOTS)
            val module = menu.getSlot(TurtleMenu.MODULE_SLOTS)
            // Player inventory slot 9 + n is the menu's slot MAX_INVENTORY_SIZE + n.
            player.inventory.setItem(9, ItemStack(Items.AMETHYST_SHARD, 2))
            player.inventory.setItem(10, ItemStack(Items.COMPASS))
            player.inventory.setItem(11, ItemStack(Items.STONE))

            assertFalse(upgrade.isActive, "Hidden on the terminal page")
            assertFalse(upgrade.mayPlace(ItemStack(Items.AMETHYST_SHARD)))
            menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE)
            assertTrue(brain.upgradeSlots.get(0).isEmpty, "The shard goes into the inventory on the terminal page")
            assertEquals(Items.AMETHYST_SHARD, brain.inventory.getItem(0).item)
            brain.inventory.setItem(0, ItemStack.EMPTY)
            player.inventory.setItem(9, ItemStack(Items.AMETHYST_SHARD, 2))

            assertTrue(menu.clickMenuButton(player, TurtleMenu.PAGE_MODULES))
            assertTrue(upgrade.isActive)
            assertEquals(1, menu.upgradeSlots)
            assertEquals(2, menu.moduleSlots)
            assertFalse(menu.getSlot(TurtleMenu.UPGRADE_SLOTS + 1).isActive, "A normal turtle has one upgrade slot")
            assertFalse(upgrade.mayPlace(ItemStack(Items.STONE)), "Stone is no upgrade")
            assertFalse(module.mayPlace(ItemStack(Items.STONE)), "nor a module")

            menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE)
            assertEquals(Items.AMETHYST_SHARD, brain.upgradeSlots.get(0).item, "One shard into the upgrade slot")
            assertEquals(Items.AMETHYST_SHARD, brain.inventory.getItem(0).item, "the other into the inventory")
            assertEquals(3, menu.moduleSlots, "The shard adds a module slot")
            assertTrue(menu.getSlot(TurtleMenu.MODULE_SLOTS + 2).isActive)

            menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE + 1)
            assertEquals(Items.COMPASS, brain.modules.get(0)!!.item().item, "The compass into the first module slot")
            menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE + 2)
            assertEquals(Items.STONE, brain.inventory.getItem(1).item, "Stone into the inventory")

            menu.quickMoveStack(player, TurtleMenu.MODULE_SLOTS)
            assertNull(brain.modules.get(0), "Shift-clicking a module takes it out")
            assertEquals(1, player.inventory.countItem(Items.COMPASS))
            brain.modules.set(2, TurtleModules.moduleOf(helper.level.registryAccess(), ItemStack(Items.COMPASS)))
            assertFalse(upgrade.mayPickup(player), "The shard's module slot holds a module")
            menu.clicked(TurtleMenu.UPGRADE_SLOTS, 0, ClickType.QUICK_MOVE, player)
            assertEquals(Items.AMETHYST_SHARD, brain.upgradeSlots.get(0).item)

            assertTrue(menu.clickMenuButton(player, TurtleMenu.PAGE_TERMINAL))
            menu.clicked(TurtleMenu.MODULE_SLOTS + 2, 0, ClickType.QUICK_MOVE, player)
            assertNotNull(brain.modules.get(2), "A hidden slot cannot be clicked")
        }
    }

    /**
     * Another computer, and the turtle itself, reach a turtle's hands through its `turtle` device: a stack goes in and
     * out, an item that needs aiming is refused, and so is a turtle without hands. The hand upgrade stays in while a
     * hand holds something.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Hands_outside_access(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val chestPos = BlockPos(1, 1, 2)
            helper.setBlock(chestPos, Blocks.CHEST)
            val chest = helper.getBlockEntity(chestPos, BlockEntityType.CHEST)
            chest.setItem(0, ItemStack(Items.TORCH, 20))
            chest.setItem(1, ItemStack(Items.BOW))
            chest.setItem(2, ItemStack(Items.IRON_PICKAXE))

            val device = TurtlePeripheral(turtle)
            val other = NeighbourAccess(99, mapOf("chest" to BlockTargetPeripheral(chest)))

            assertNull(device.getHands(), "No hands without the hand upgrade")
            val noHands = assertThrows(ScriptException::class.java) { device.pullHand(other, "chest", 0, TurtleSide.LEFT, Optional.empty()) }
            assertEquals(TurtleErrorCodes.NO_HANDS, noHands.error.code())

            turtle.internal.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
            val empty = device.getHands()!!
            assertNull(empty.left())
            assertNull(empty.right())

            assertEquals(16, device.pullHand(other, "chest", 0, TurtleSide.LEFT, Optional.of(16)))
            assertEquals(16, turtle.internal.hands.get(TurtleSide.LEFT).count, "A hand holds a stack")
            assertEquals(4, chest.getItem(0).count)
            val cannotHold = assertThrows(ScriptException::class.java) { device.pullHand(other, "chest", 1, TurtleSide.RIGHT, Optional.empty()) }
            assertEquals(TurtleErrorCodes.CANNOT_HOLD, cannotHold.error.code())
            assertEquals(0, device.pullHand(other, "chest", 2, TurtleSide.LEFT, Optional.empty()), "The left hand holds torches")

            val own = NeighbourAccess(turtle.createServerComputer().id, mapOf("chest" to BlockTargetPeripheral(chest)))
            assertEquals(1, device.pullHand(own, "chest", 2, TurtleSide.RIGHT, Optional.empty()), "The turtle fills its own hands")
            assertEquals("minecraft:iron_pickaxe", device.getHands()!!.right()!!.fields().name())

            val inUse = assertThrows(ScriptException::class.java) { device.pushUpgrade(other, 0, "chest", Optional.empty()) }
            assertEquals(TurtleErrorCodes.SLOTS_IN_USE, inUse.error.code(), "The hands hold items")

            assertEquals(1, device.pushHand(own, TurtleSide.RIGHT, "chest", Optional.empty(), Optional.of(2)))
            assertEquals(Items.IRON_PICKAXE, chest.getItem(2).item)
            assertEquals(10, device.pushHand(other, TurtleSide.LEFT, "chest", Optional.of(10), Optional.empty()))
            assertEquals(6, turtle.internal.hands.get(TurtleSide.LEFT).count)
            assertEquals(6, device.pushHand(other, TurtleSide.LEFT, "chest", Optional.empty(), Optional.empty()))
            assertTrue(turtle.internal.hands.isEmpty)
            assertEquals(1, device.pushUpgrade(other, 0, "chest", Optional.empty()), "Empty hands may go")
        }
    }

    /**
     * A turtle loaded from its saved data (its chunk loading, a structure) has its hands at once, before its first tick:
     * a program may dig straight away.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Hands_after_reload(helper: GameTestHelper) = helper.sequence {
        val at = BlockPos(2, 2, 2)
        fun turtleAt() = helper.getBlockEntity(at, ModRegistry.BlockEntities.TURTLE_NORMAL.get())
        thenExecute {
            helper.setBlock(at, ModRegistry.Blocks.TURTLE_NORMAL.get())
            turtleAt().internal.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
            turtleAt().internal.hands.set(TurtleSide.LEFT, ItemStack(Items.DIAMOND_PICKAXE))
        }
        thenIdle(2)
        thenExecute {
            val saved = turtleAt().saveWithFullMetadata(helper.level.registryAccess())
            helper.setBlock(at, Blocks.AIR)
            helper.setBlock(at, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val turtle = turtleAt()
            turtle.loadWithComponents(saved, helper.level.registryAccess())

            assertTrue(turtle.internal.hands.present(), "The hands are there before the first tick")
            assertEquals(Items.DIAMOND_PICKAXE, turtle.internal.hands.get(TurtleSide.LEFT).item, "The left hand's pickaxe")
            helper.setBlock(at.north(), Blocks.STONE)
            assertTrue(HandAction.digScore(turtle.internal, TurtleSide.LEFT, Direction.NORTH) > 0, "The pickaxe digs stone")
        }
    }

    /**
     * The crafting upgrade's grid (#97 P3): items move between the selected slot and the grid, the grid empties back,
     * and without the upgrade there is no grid.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_grid(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle().internal
            turtle.inventory.setItem(0, ItemStack(Items.OAK_PLANKS, 10))
            turtle.inventory.setItem(1, ItemStack(Items.STICK, 1))
            val noGrid = TurtleGridCommand.put(0, 64).execute(turtle)
            assertEquals(TurtleErrorCodes.NO_CRAFTING, noGrid.errorCode, "No grid without the upgrade")

            turtle.upgradeSlots.set(0, ItemStack(Items.CRAFTING_TABLE))
            assertTrue(turtle.crafting.present())
            assertEquals(4, TurtleGridCommand.put(4, 4).execute(turtle).results!![0], "Four planks into the middle")
            assertEquals(6, turtle.inventory.getItem(0).count)
            turtle.selectedSlot = 1
            assertEquals(TurtleErrorCodes.NO_SPACE, TurtleGridCommand.put(4, 64).execute(turtle).errorCode, "A stick on planks")
            assertEquals(1, turtle.inventory.getItem(1).count, "The stick stays")

            turtle.selectedSlot = 2
            assertEquals(3, TurtleGridCommand.take(4, 3).execute(turtle).results!![0], "Three back into slot 2")
            assertEquals(3, turtle.inventory.getItem(2).count)
            assertEquals(1, TurtleGridCommand.clear().execute(turtle).results!![0], "The last one back")
            assertTrue(turtle.crafting.grid().isEmpty)
            assertTrue(TurtleGridCommand.clear().execute(turtle).isNothing, "Nothing to clear")
            assertEquals(TurtleErrorCodes.NO_RECIPE, TurtleGridCommand.craft(1).execute(turtle).errorCode, "No recipe in an empty grid")
        }
    }

    /** The crafting upgrade stays in while its grid holds items, and the grid stays with the turtle's item. */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_grid_stays(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            turtle.internal.upgradeSlots.set(0, ItemStack(Items.CRAFTING_TABLE))
            turtle.internal.crafting.grid().setItem(8, ItemStack(Items.DIAMOND, 3))
            assertFalse(turtle.internal.upgradeSlots.set(0, ItemStack.EMPTY), "The upgrade stays while the grid holds items")

            val item = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            item.applyComponents(turtle.collectComponents())
            assertEquals(Items.DIAMOND, item.get(ModRegistry.DataComponents.TURTLE_CRAFTING.get())!!.stream().toList().last().item)

            helper.setBlock(pos, Blocks.AIR)
            val placed = helper.placeTurtle()
            placed.applyComponentsFromItemStack(item)
            assertEquals(3, placed.internal.crafting.grid().getItem(8).count, "The grid came back with the item")

            placed.internal.crafting.grid().clearContent()
            assertTrue(placed.internal.upgradeSlots.set(0, ItemStack.EMPTY), "An empty grid lets the upgrade go")
        }
    }

    /**
     * The turtle screen's crafting page: its grid and result are there only with the crafting upgrade and while the
     * page is shown; the result follows the grid (also when a script changes it), taking it crafts as a crafting table
     * does, and shift-clicking fills the grid first.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val brain = turtle.internal as TurtleBrain
            // The result is the server's: a fake server player, which no player list knows.
            val player = PlatformHelper.get().createFakePlayer(helper.level, GameProfile(UUID.fromString("3e7c1f5a-2b9d-4c8e-a6f1-7d0b5e9c2a14"), "[CC-Polyglot]"))
            val menu = TurtleMenu.ofBrain(0, player.inventory, brain)
            val grid = menu.getSlot(TurtleMenu.GRID_SLOTS)
            val result = menu.getSlot(TurtleMenu.RESULT_SLOT)

            assertTrue(menu.clickMenuButton(player, TurtleMenu.PAGE_CRAFTING))
            assertFalse(grid.isActive, "No grid without the upgrade")
            brain.upgradeSlots.set(0, ItemStack(Items.CRAFTING_TABLE))
            assertTrue(menu.hasCrafting())
            assertTrue(grid.isActive && result.isActive)

            // Player inventory slot 9 + n is the menu's slot MAX_INVENTORY_SIZE + n.
            player.inventory.setItem(9, ItemStack(Items.OAK_LOG, 3))
            menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE)
            assertEquals(3, brain.crafting.grid().getItem(0).count, "The logs into the grid's first slot")
            assertEquals(Items.OAK_PLANKS, result.item.item, "Logs make planks")
            assertEquals(4, result.item.count)

            menu.clicked(TurtleMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player)
            assertEquals(12, player.inventory.countItem(Items.OAK_PLANKS), "Shift-clicking the result crafts until the logs run out")
            assertTrue(brain.crafting.grid().isEmpty)
            assertTrue(result.item.isEmpty, "No logs, no result")

            brain.crafting.grid().setItem(4, ItemStack(Items.OAK_PLANKS, 2))
            brain.crafting.grid().setItem(7, ItemStack(Items.OAK_PLANKS, 2))
            assertEquals(Items.STICK, result.item.item, "The result follows what a script puts into the grid")
            TurtleGridCommand.clear().execute(brain)
            assertTrue(result.item.isEmpty)

            assertTrue(menu.clickMenuButton(player, TurtleMenu.PAGE_TERMINAL))
            assertFalse(grid.isActive, "Hidden on the terminal page")
            menu.removed(player)
            brain.crafting.grid().setItem(0, ItemStack(Items.OAK_LOG))
            assertTrue(result.item.isEmpty, "A closed screen no longer follows the grid")
        }
    }

    /** Another computer reaches the crafting grid through the turtle's device. */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_outside_access(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val chestPos = BlockPos(1, 1, 2)
            helper.setBlock(chestPos, Blocks.CHEST)
            val chest = helper.getBlockEntity(chestPos, BlockEntityType.CHEST)
            chest.setItem(0, ItemStack(Items.STICK, 5))

            val device = TurtlePeripheral(turtle)
            val other = NeighbourAccess(99, mapOf("chest" to BlockTargetPeripheral(chest)))
            assertNull(device.getGrid(), "No grid without the upgrade")
            val error = assertThrows(ScriptException::class.java) { device.pullGrid(other, "chest", 0, 4, Optional.empty()) }
            assertEquals(TurtleErrorCodes.NO_CRAFTING, error.error.code())

            turtle.internal.upgradeSlots.set(0, ItemStack(Items.CRAFTING_TABLE))
            assertEquals(2, device.pullGrid(other, "chest", 0, 4, Optional.of(2)))
            assertEquals(2, turtle.internal.crafting.grid().getItem(4).count)
            assertEquals(9, device.getGrid()!!.size())
            assertEquals(setOf(4), device.getGrid()!!.items().keys, "Only the middle holds items")
            assertEquals(1, device.pushGrid(other, 4, "chest", Optional.of(1), Optional.of(5)))
            assertEquals(1, chest.getItem(5).count)
            assertEquals(1, turtle.internal.crafting.grid().getItem(4).count)
        }
    }

    /**
     * `use` places a block from a hand into the empty space in front, where a player could not (nothing behind it to
     * click): against the block below that space, and with nothing below against the turtle itself.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Hands_place_into_empty_space(helper: GameTestHelper) = helper.sequence {
        // Both stand on the floor (y = 1) and face north; the second floats, with nothing below the space in front.
        val ground = BlockPos(2, 2, 2)
        val high = BlockPos(2, 4, 4)
        fun placeHolding(at: BlockPos, count: Int): TurtleBlockEntity {
            helper.setBlock(at, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val turtle = helper.getBlockEntity(at, ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            turtle.internal.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
            turtle.internal.hands.set(TurtleSide.RIGHT, ItemStack(Items.COBBLESTONE, count))
            return turtle
        }
        fun TurtleBlockEntity.use(name: String) {
            val result = HandCommand.use(InteractDirection.FORWARD, TurtleSide.RIGHT, HandAction.Options.DEFAULT).execute(access)
            assertTrue(result.isSuccess, "$name: ${result.errorMessage}")
        }

        lateinit var low: TurtleBlockEntity
        lateinit var floating: TurtleBlockEntity
        thenExecute {
            low = placeHolding(ground, 2)
            floating = placeHolding(high, 1)
        }
        thenIdle(1)
        thenExecute {
            low.use("On the ground")
            helper.assertBlockPresent(Blocks.COBBLESTONE, ground.north())
            assertEquals(1, low.internal.hands.get(TurtleSide.RIGHT).count)

            floating.use("Floating")
            helper.assertBlockPresent(Blocks.COBBLESTONE, high.north())
            assertTrue(floating.internal.hands.get(TurtleSide.RIGHT).isEmpty)
        }
    }

    /**
     * The turtle screen's hand slots, at the top of the side tab: there only while the turtle has hands, they take a
     * stack of anything a hand can hold, and an item that needs aiming is refused.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Hands_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            val brain = turtle.internal as TurtleBrain
            val player = helper.makeMockPlayer(GameType.SURVIVAL)
            val menu = TurtleMenu.ofBrain(0, player.inventory, brain)
            val left = menu.getSlot(TurtleMenu.HAND_SLOTS)
            val right = menu.getSlot(TurtleMenu.HAND_SLOTS + 1)

            assertFalse(menu.hasHands())
            assertFalse(left.isActive, "No hand slots without hands")
            assertFalse(left.mayPlace(ItemStack(Items.TORCH)))

            brain.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
            assertTrue(menu.hasHands())
            assertTrue(left.isActive)
            assertTrue(right.isActive)
            assertTrue(left.mayPlace(ItemStack(Items.TORCH, 64)))
            assertFalse(right.mayPlace(ItemStack(Items.CROSSBOW)), "A crossbow needs aiming")

            left.set(ItemStack(Items.TORCH, 64))
            assertEquals(64, brain.hands.get(TurtleSide.LEFT).count, "A stack goes into a hand")
            menu.quickMoveStack(player, TurtleMenu.HAND_SLOTS)
            assertTrue(brain.hands.get(TurtleSide.LEFT).isEmpty, "Shift-clicking a hand empties it")
            assertEquals(64, player.inventory.countItem(Items.TORCH))
        }
    }

    /**
     * The hand slots show on the client once the turtle has the hand upgrade, with what the hands hold, and are hidden
     * without it.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Hand_slots_render(helper: GameTestHelper) = helper.sequence {
        lateinit var turtle: TurtleBlockEntity
        thenExecute {
            turtle = helper.placeTurtle(advanced = true)
            turtle.internal.upgradeSlots.set(0, ItemStack(ModRegistry.Items.MECHANICAL_HAND.get()))
            turtle.internal.hands.set(TurtleSide.LEFT, ItemStack(Items.DIAMOND_PICKAXE))
            turtle.internal.hands.set(TurtleSide.RIGHT, ItemStack(Items.TORCH, 16))
            helper.positionAt(BlockPos(2, 1, 1))
            helper.useBlock(pos, helper.level.randomPlayer!!)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            assertTrue(menu.hasHands(), "The client knows the turtle has hands")
            val left = menu.getSlot(TurtleMenu.HAND_SLOTS + HandsContainer.LEFT)
            val right = menu.getSlot(TurtleMenu.HAND_SLOTS + HandsContainer.RIGHT)
            assertTrue(left.isActive && right.isActive, "The hand slots are shown")
            assertEquals(Items.DIAMOND_PICKAXE, left.item.item, "The left hand")
            assertEquals(16, right.item.count, "The right hand's torches")
        }
        thenScreenshot(showGui = true)
        thenExecute {
            turtle.internal.hands.set(TurtleSide.LEFT, ItemStack.EMPTY)
            turtle.internal.hands.set(TurtleSide.RIGHT, ItemStack.EMPTY)
            turtle.internal.upgradeSlots.set(0, ItemStack.EMPTY)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            assertFalse(menu.hasHands(), "No hands without the upgrade")
            assertFalse(menu.getSlot(TurtleMenu.HAND_SLOTS).isActive, "The hand slots are hidden")
            minecraft.screen?.onClose()
        }
    }

    /**
     * The turtle's screen draws both pages: opened on the terminal, switched to "Modules & Upgrades" and back by its
     * tabs, with the server told each time. Takes a screenshot of the modules page.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Modules_page_renders(helper: GameTestHelper) = helper.sequence {
        fun serverPage() = (helper.level.randomPlayer!!.containerMenu as TurtleMenu).page

        thenExecute {
            val turtle = helper.placeTurtle(advanced = true)
            turtle.internal.upgradeSlots.set(0, ItemStack(Items.AMETHYST_SHARD))
            turtle.internal.modules.set(0, TurtleModules.moduleOf(helper.level.registryAccess(), ItemStack(Items.COMPASS)))
            helper.positionAt(BlockPos(2, 1, 1))
            helper.useBlock(pos, helper.level.randomPlayer!!)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            assertEquals(TurtleMenu.PAGE_TERMINAL, menu.page, "The screen opens on the terminal")
            // Client classes only inside the client tasks: this class is loaded on the dedicated server too.
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Modules & Upgrades" }.onPress()
            assertEquals(TurtleMenu.PAGE_MODULES, menu.page)
        }
        thenIdle(5)
        thenExecute { assertEquals(TurtleMenu.PAGE_MODULES, serverPage(), "The server knows the page") }
        thenScreenshot(showGui = true)
        thenOnClient {
            assertEquals(3, getOpenMenu(ModRegistry.Menus.TURTLE.get()).moduleSlots, "Two module slots and the shard's")
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Terminal" }.onPress()
        }
        thenIdle(5)
        thenExecute { assertEquals(TurtleMenu.PAGE_TERMINAL, serverPage()) }
        thenOnClient { minecraft.screen?.onClose() }
    }

    /**
     * A turtle's inventory by its tier: 9 slots (3 × 3) on a normal turtle, 16 (4 × 4) on an advanced one. The menu
     * has the largest tier's slots either way; a normal turtle's last ones are inactive and take nothing.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Inventory_size(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GameProfile(UUID.fromString("3e7c1f5a-2b9d-4c8e-a6f1-7d0b5e9c2a14"), "[CC-Polyglot]"))
            for ((tier, width) in listOf(CarrierTier.BASIC to 3, CarrierTier.ADVANCED to 4, CarrierTier.NETHERITE to 5)) {
                val turtle = helper.placeTurtle(tier)
                assertEquals(width * width, turtle.containerSize, "The inventory's size")
                val menu = TurtleMenu.ofBrain(0, player.inventory, turtle.internal as TurtleBrain)
                assertEquals(width, menu.inventoryWidth)
                assertEquals(if (width > 4) 18 else 0, menu.growth, "Only the 5 x 5 widens the window")
                for (slot in 0 until CarrierTier.MAX_INVENTORY_SIZE) {
                    val menuSlot = menu.getSlot(slot)
                    assertEquals(slot < width * width, menuSlot.isActive, "Slot $slot is shown")
                    assertEquals(slot < width * width, menuSlot.mayPlace(ItemStack(Items.DIRT)), "Slot $slot takes items")
                }
                // Shift-clicking from the player's inventory fills only the turtle's real slots.
                val stacks = width * width + 2
                for (i in 0 until stacks) player.inventory.setItem(9 + i, ItemStack(Items.DIRT, 64))
                for (i in 0 until stacks) menu.quickMoveStack(player, CarrierTier.MAX_INVENTORY_SIZE + i)
                assertEquals(width * width, (0 until turtle.containerSize).count { !turtle.getItem(it).isEmpty }, "Every slot is filled")
                player.inventory.clearContent()
            }
        }
    }

    /** A normal turtle's screen shows its 3 × 3 inventory. Takes a screenshot. */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Inventory_renders_normal(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle()
            turtle.setItem(0, ItemStack(Items.DIRT, 3))
            turtle.setItem(8, ItemStack(Items.DIAMOND))
            helper.positionAt(BlockPos(2, 1, 1))
            helper.useBlock(pos, helper.level.randomPlayer!!)
        }
        thenIdle(5)
        thenOnClient { assertEquals(9, getOpenMenu(ModRegistry.Menus.TURTLE.get()).inventorySize) }
        thenScreenshot(showGui = true)
        thenOnClient { minecraft.screen?.onClose() }
    }

    /** The netherite turtle's 5 × 5, in a window 18 px wider and taller, the side tab moved right (Q10). */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Inventory_renders_netherite(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle(CarrierTier.NETHERITE)
            turtle.setItem(0, ItemStack(Items.DIRT, 3))
            turtle.setItem(24, ItemStack(Items.DIAMOND))
            (turtle.internal as TurtleBrain).burner.setItem(ItemStack(Items.COAL, 4))
            helper.positionAt(BlockPos(2, 1, 1))
            helper.useBlock(pos, helper.level.randomPlayer!!)
        }
        thenIdle(5)
        thenOnClient { assertEquals(25, getOpenMenu(ModRegistry.Menus.TURTLE.get()).inventorySize) }
        thenScreenshot(showGui = true)
        thenOnClient { minecraft.screen?.onClose() }
    }

    /** Smithing an advanced turtle into a netherite one keeps every component: id, label, parts and energy (Q14). */
    @GameTest(template = Structures.DEFAULT)
    fun Netherite_smithing_keeps_contents(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val base = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
            base.set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId(42))
            base.set(DataComponents.CUSTOM_NAME, Component.literal("Digger"))
            base.set(ModRegistry.DataComponents.FUEL.get(), 1234)
            base.set(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(Items.DIAMOND))))

            val holder = helper.level.recipeManager
                .byKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_netherite_smithing"))
                .orElseThrow()
            val recipe = holder.value as SmithingRecipe
            val input = SmithingRecipeInput(ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), base, ItemStack(Items.NETHERITE_INGOT))
            assertTrue(recipe.matches(input, helper.level), "An advanced turtle can be smithed")
            val result = recipe.assemble(input, helper.level.registryAccess())
            assertEquals(ModRegistry.Items.TURTLE_NETHERITE.get(), result.item)
            assertEquals(base.componentsPatch, result.componentsPatch, "Every component comes along")
            assertEquals(CarrierTier.NETHERITE, (result.item as TurtleItem).tier)

            val normal = SmithingRecipeInput(ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), ItemStack(ModRegistry.Items.TURTLE_NORMAL.get()), ItemStack(Items.NETHERITE_INGOT))
            assertFalse(recipe.matches(normal, helper.level), "A normal turtle cannot")
        }
    }

    /** A netherite turtle survives lava as an item, an advanced one burns. */
    @GameTest(template = Structures.DEFAULT)
    fun Netherite_fireproof(helper: GameTestHelper) = helper.sequence {
        lateinit var netherite: ItemEntity
        lateinit var advanced: ItemEntity
        thenExecute {
            helper.setBlock(BlockPos(1, 1, 1), Blocks.LAVA)
            helper.setBlock(BlockPos(3, 1, 3), Blocks.LAVA)
            netherite = helper.spawnItem(ModRegistry.Items.TURTLE_NETHERITE.get(), 1.5f, 1.5f, 1.5f)
            advanced = helper.spawnItem(ModRegistry.Items.TURTLE_ADVANCED.get(), 3.5f, 1.5f, 3.5f)
        }
        thenIdle(60)
        thenExecute {
            assertTrue(netherite.isAlive, "The netherite turtle is fire resistant")
            assertFalse(advanced.isAlive, "The advanced turtle burns")
        }
    }

    /**
     * The turtle's screen has a crafting tab with the crafting upgrade: its page shows the grid and the result. Takes a
     * screenshot of the crafting page.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Crafting_page_renders(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.placeTurtle(advanced = true)
            turtle.internal.upgradeSlots.set(0, ItemStack(Items.CRAFTING_TABLE))
            turtle.internal.crafting.grid().setItem(4, ItemStack(Items.OAK_PLANKS, 2))
            turtle.internal.crafting.grid().setItem(7, ItemStack(Items.OAK_PLANKS, 2))
            helper.positionAt(BlockPos(2, 1, 1))
            helper.useBlock(pos, helper.level.randomPlayer!!)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            assertTrue(menu.hasCrafting(), "The turtle has the crafting upgrade")
            // Client classes only inside the client tasks: this class is loaded on the dedicated server too.
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Crafting" }.onPress()
            assertEquals(TurtleMenu.PAGE_CRAFTING, menu.page)
        }
        thenIdle(5)
        thenExecute { assertEquals(TurtleMenu.PAGE_CRAFTING, (helper.level.randomPlayer!!.containerMenu as TurtleMenu).page) }
        thenScreenshot(showGui = true)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.TURTLE.get())
            assertEquals(Items.STICK, menu.getSlot(TurtleMenu.RESULT_SLOT).item.item, "The result is synced")
            minecraft.screen?.onClose()
        }
    }
}

/** A computer with the given id that sees only the given devices, by name. */
private class NeighbourAccess(private val id: Int, private val devices: Map<String, IPeripheral>) : IComputerAccess {
    override fun getAvailablePeripherals(): Map<String, IPeripheral> = devices
    override fun getAvailablePeripheral(name: String): IPeripheral? = devices[name]
    override fun mount(desiredLocation: String, mount: Mount, driveName: String): String = throw UnsupportedOperationException()
    override fun mountWritable(desiredLocation: String, mount: WritableMount, driveName: String): String = throw UnsupportedOperationException()
    override fun unmount(location: String?) = throw UnsupportedOperationException()
    override fun getID(): Int = id
    override fun queueEvent(event: String, vararg arguments: Any?) = Unit
    override fun getAttachmentName(): String = "top"
    override fun getMainThreadMonitor(): WorkMonitor = throw UnsupportedOperationException()
}

/** A device whose target is a block entity, as an inventory device's is. */
private class BlockTargetPeripheral(private val target: BlockEntity) : IPeripheral {
    override fun getType(): String = "inventory"
    override fun equals(other: IPeripheral?): Boolean = other === this
    override fun getTarget(): Any = target
}
