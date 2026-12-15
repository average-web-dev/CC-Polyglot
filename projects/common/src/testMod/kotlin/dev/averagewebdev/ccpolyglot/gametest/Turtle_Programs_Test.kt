// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.gametest.core.EnergyDrillItem
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.Container
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

/**
 * The turtle programs of `/rom/bin/turtle` (`go`, `turn`, `refuel`, `tunnel`, `excavate`, `craft`, `dance`). The test
 * programs run them as a shell would and check the exit codes and messages, see `ts/computer/tests/turtle_programs_test.*.ts`;
 * these tests check what ended up in the world. Structure coordinates have the floor at y = 0, the world's at y = 1.
 */
class Turtle_Programs_Test {
    private val turtle = ModRegistry.Blocks.TURTLE_NORMAL.get()

    /** A structure position as the test world's. */
    private fun at(x: Int, y: Int, z: Int) = BlockPos(x, y + 1, z)

    @GameTest(timeoutTicks = LONG)
    fun Go_and_turn(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(turtle, at(1, 2, 2)) }
    }

    /**
     * `refuel` lights coal in the burner and waits for it; a coal burns in a tick here (`turtle_programs_test.refuel.ts`).
     * In a batch of its own, as the burn rate applies to every turtle.
     */
    @GameTest(timeoutTicks = LONG, batch = "turtle_programs_refuel")
    fun Refuel(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleBurnRate, 1600 * Config.turtleFuelToEnergyFactor) }
        thenComputerOk()
    }

    /**
     * `refuel` discharges energy items of the inventory into the turtle in its burner (a battery, a stack of cells one by
     * one) and puts them back; `energy` prints the level (`turtle_programs_test.refuel_energy.ts`). The items are charged
     * here, before the program runs: a turtle has no way to charge an item to an amount since #133.
     */
    @GameTest(timeoutTicks = LONG)
    fun Refuel_energy(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val inventory = helper.getBlockEntity(at(2, 1, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access.inventory
            EnergyDrillItem.energy.set(inventory.getItem(0), 1000)
            EnergyDrillItem.energy.set(inventory.getItem(1), 300)
            val battery = inventory.getItem(0).copy()
            EnergyDrillItem.energy.set(battery, 1500)
            inventory.setItem(6, battery)
        }
        thenComputerOk()
    }

    @GameTest(timeoutTicks = LONG)
    fun Dance(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(turtle, at(2, 1, 2)) }
    }

    @GameTest(timeoutTicks = LONG)
    fun Craft(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }

    /** `tunnel 6`: 1 wide and 2 high, the walls are intact. */
    @GameTest(timeoutTicks = LONG)
    fun Tunnel(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            for (z in 1..5) {
                helper.assertBlockPresent(Blocks.AIR, at(2, 1, z))
                helper.assertBlockPresent(Blocks.AIR, at(2, 2, z))
                helper.assertBlockPresent(Blocks.STONE, at(1, 1, z))
                helper.assertBlockPresent(Blocks.STONE, at(3, 2, z))
                helper.assertBlockPresent(Blocks.STONE, at(2, 3, z))
            }
            helper.assertBlockPresent(Blocks.AIR, at(2, 2, 6))
            helper.assertBlockPresent(turtle, at(2, 1, 6))
            helper.assertBlockPresent(Blocks.STONE, at(2, 1, 7))
        }
    }

    /** `tunnel 8 -t` places a torch in the tunnel, behind the turtle (which then digs one more block). */
    @GameTest(timeoutTicks = LONG)
    fun Tunnel_torches(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(Blocks.TORCH, at(2, 1, 6))
            helper.assertBlockPresent(turtle, at(2, 1, 9))
        }
    }

    @GameTest(timeoutTicks = LONG)
    fun Tunnel_bedrock(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(2, 1, 3))
            helper.assertBlockPresent(Blocks.BEDROCK, at(2, 1, 4))
        }
    }

    @GameTest(timeoutTicks = LONG)
    fun Tunnel_low_fuel(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(turtle, at(2, 1, 2)) }
    }

    @GameTest(timeoutTicks = LONG)
    fun Tunnel_full(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(turtle, at(2, 1, 1)) }
    }

    /** `excavate 3`: three layers of stone, then bedrock; everything is in the chest and the turtle is back. */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            for (x in 2..4) for (z in 1..3) for (y in 2..4) helper.assertBlockPresent(Blocks.AIR, at(x, y, z))
            // The pit is 3 × 3: its surroundings and the bedrock are untouched.
            helper.assertBlockPresent(Blocks.STONE, at(1, 3, 2))
            helper.assertBlockPresent(Blocks.STONE, at(3, 3, 4))
            helper.assertBlockPresent(Blocks.BEDROCK, at(3, 1, 2))
            helper.assertBlockPresent(turtle, at(4, 5, 1))
            helper.assertContainerExactly(at(4, 5, 0), listOf(ItemStack(Items.COBBLESTONE, 27)))
        }
    }

    /**
     * `excavate 3` with a shulker box in the inventory (#86): the turtle plugs it into a free module slot, digs into it
     * and empties it into the chest at the end; the box stays a module, empty.
     */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate_shulker(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertContainerExactly(at(4, 5, 0), listOf(ItemStack(Items.COBBLESTONE, 27)))
            val access = helper.getBlockEntity(at(4, 5, 1), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            val box = (access as TurtleAccessInternal).modules.get(0)?.handle()?.item
            assertEquals(Items.WHITE_SHULKER_BOX, box?.item, "The box is a module")
            val contents = box?.get(DataComponents.CONTAINER)
            assertEquals(0, contents?.nonEmptyItems()?.count() ?: 0, "The box is empty")
        }
    }

    /** Too little fuel for a layer: back at the start with what it dug. */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate_low_fuel(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(4, 5, 1))
            assertEquals(Items.COBBLESTONE, helper.getContainerAt(at(4, 5, 0)).getItem(0).item, "Dug stone is in the chest")
        }
    }

    /** A full inventory is emptied into the chest on the way; all the stone and the old items end up there. */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate_full(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(4, 5, 1))
            val chest = helper.getContainerAt(at(4, 5, 0))
            assertEquals(4, count(chest, Items.COBBLESTONE), "A 2 × 2 layer of stone")
            assertEquals(1, count(chest, Items.DIAMOND), "The inventory was emptied into the chest")
            assertEquals(1, count(chest, Items.DIRT), "The inventory was emptied into the chest")
        }
    }

    /**
     * `equip` / `unequip` plug a module in and take it out by name and by slot, and fill and empty a hand: afterwards
     * the turtle has no module and empty hands.
     */
    @GameTest(timeoutTicks = LONG)
    fun Equip_unequip(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val access = helper.getBlockEntity(at(2, 1, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            assertEquals(0, (access as TurtleAccessInternal).modules.usedSlots(), "No module left")
            assertTrue(access.hands.isEmpty, "Empty hands")
            val inventory = helper.getContainerAt(at(2, 1, 2))
            assertEquals(1, count(inventory, ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), "The modem is back in the inventory")
            assertEquals(1, count(inventory, Items.DIAMOND_PICKAXE), "The pickaxe stayed in the inventory")
        }
    }

    @GameTest(timeoutTicks = LONG)
    fun Energy_helpers(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }

    /** Gravel above the tunnel falls into the hole after the dig: the tunnel is 2 high all the same. */
    @GameTest(timeoutTicks = LONG)
    fun Tunnel_gravel(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            for (z in 1..5) helper.assertBlockPresent(Blocks.AIR, at(2, 2, z))
            helper.assertBlockPresent(turtle, at(2, 1, 5))
        }
    }

    /** A stopped tunnel leaves the turtle in the tunnel, short of its goal. */
    @GameTest(timeoutTicks = LONG)
    fun Tunnel_interrupt(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(Blocks.STONE, at(2, 1, 10)) }
    }

    /** Odd diameter, bedrock in the third layer: home through the finished layer, 9 + 9 + 4 blocks in the chest. */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate_uneven(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(4, 5, 1))
            assertEquals(22, count(helper.getContainerAt(at(4, 5, 0)), Items.COBBLESTONE), "Dug stone is in the chest")
        }
    }

    /** Even diameter, several layers, bedrock in the third: 4 + 4 + 2 blocks. */
    @GameTest(timeoutTicks = LONG * 2)
    fun Excavate_even(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(4, 5, 1))
            assertEquals(10, count(helper.getContainerAt(at(4, 5, 0)), Items.COBBLESTONE), "Dug stone is in the chest")
        }
    }

    /**
     * `stripmine --length 4 --tunnels 2`, killed in the middle and resumed: two tunnels (the second two to the right and
     * two up), the iron beside the first and the vein behind it in the chest, the dirt from its path thrown away.
     */
    @GameTest(timeoutTicks = LONG * 3)
    fun Stripmine(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(turtle, at(6, 2, 1))
            for (z in 2..5) {
                helper.assertBlockPresent(Blocks.AIR, at(6, 2, z))
                helper.assertBlockPresent(Blocks.AIR, at(4, 4, z))
                helper.assertBlockPresent(Blocks.STONE, at(5, 3, z))
            }
            helper.assertBlockPresent(Blocks.STONE, at(6, 2, 6))
            for (ore in listOf(at(7, 2, 3), at(5, 2, 4), at(5, 1, 4))) helper.assertBlockPresent(Blocks.AIR, ore)
            val chest = helper.getContainerAt(at(6, 2, 0))
            assertEquals(3, count(chest, Items.RAW_IRON), "The iron is in the chest")
            assertEquals(0, count(chest, Items.COBBLESTONE), "No junk in the chest")
            assertEquals(0, count(chest, Items.DIRT), "No junk in the chest")
        }
    }

    private fun count(container: Container, item: net.minecraft.world.item.Item) =
        (0 until container.containerSize).map { container.getItem(it) }.filter { it.`is`(item) }.sumOf { it.count }
}

/** Programs start a cold ROM and run many turtle moves: far more ticks than the engine tests need. */
private const val LONG: Int = Timeouts.SECOND * 120
