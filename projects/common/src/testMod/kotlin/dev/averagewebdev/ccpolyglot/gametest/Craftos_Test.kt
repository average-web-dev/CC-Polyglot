// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import java.util.UUID
import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.core.EnergyDrillItem
import dev.averagewebdev.ccpolyglot.gametest.api.assertBlockHas
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
import dev.averagewebdev.ccpolyglot.gametest.api.overrideConfig
import dev.averagewebdev.ccpolyglot.gametest.api.removeWirelessModemsAtEnd
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenComputerOk
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.config.Config
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.RedstoneLampBlock
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity

/**
 * Typical CC scripts under `craftos -s` in a real world (20.9). Each test's Lua program (`lua/computer/tests/`) writes
 * a CC script and runs it in CraftOS; the CraftOS monitor script is `Monitor_Test.Craftos_monitor`.
 */
class Craftos_Test {
    /** A redstone script waiting with `parallel` for a signal: the lamp behind lights up, a block in front answers. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Redstone_and_parallel(helper: GameTestHelper) = helper.sequence {
        val lamp = BlockPos(2, 2, 3)
        thenWaitUntil { helper.assertBlockHas(lamp, RedstoneLampBlock.LIT, true) }
        thenExecute { helper.setBlock(BlockPos(2, 2, 1), Blocks.REDSTONE_BLOCK) }
        thenComputerOk()
        thenWaitUntil { helper.assertBlockHas(lamp, RedstoneLampBlock.LIT, false) }
    }

    /** An inventory script over a wired network: items move by network name, breaking the barrel detaches it. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Wired_network(helper: GameTestHelper) = helper.sequence {
        val box = BlockPos(1, 2, 2)
        thenWaitUntil {
            val entity = helper.getBlockEntity(box) as ShulkerBoxBlockEntity
            if (entity.getItem(0).item != Items.DIAMOND) helper.fail("The diamonds have not moved")
        }
        thenExecute { helper.setBlock(BlockPos(3, 2, 2), Blocks.AIR) }
        thenComputerOk()
    }

    /** CC's turtle API over the hands: the cobblestone it dug is placed where the stone was, the chest is empty again. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Turtle(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(Blocks.COBBLESTONE, BlockPos(2, 2, 2))
            helper.assertContainerEmpty(BlockPos(2, 2, 3))
        }
    }

    /**
     * CC's refuel over the burner: coal, a lava bucket and a charged battery. A coal burns in a tick here; in a batch of
     * its own, as the burn rate applies to every turtle.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "craftos_refuel")
    fun Refuel(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtleBurnRate, 1600 * Config.turtleFuelToEnergyFactor)
            val inventory = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access.inventory
            EnergyDrillItem.energy.set(inventory.getItem(3), 1000)
        }
        thenComputerOk()
    }

    /** A turtle's modules as CC's upgrades on "left" and "right", hiding the chest beside; equipLeft / equipRight. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Modules(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /**
     * CC's pocket API: a fake player holds the pocket computer (computer 0, the test programs) and a wireless modem,
     * which equipBack puts on its back and unequipBack gives back.
     */
    @GameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Pocket(helper: GameTestHelper) = helper.sequence {
        val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
        thenExecute {
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("craftos_test.pocket"))
            stack.set(ModRegistry.DataComponents.ON.get(), true)
            stack.set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId(0))
            player.inventory.setItem(0, stack)
            player.inventory.setItem(1, ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()))
            helper.onEachTick { player.inventory.tick() }
        }
        thenComputerOk()
        thenExecute {
            helper.assertTrue(
                player.inventory.getItem(1).`is`(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()),
                "The modem is back in the player's inventory",
            )
        }
    }

    /**
     * CC's own turtle programs: refuel, tunnel 3 (two rows of the stone, 3 wide and 2 high, the third row stays), go
     * back 2. In the refuel batch, for its fast burn rate; tunnel sleeps half a second after each of its 12 digs.
     */
    @GameTest(timeoutTicks = Timeouts.SECOND * 60, batch = "craftos_refuel")
    fun Turtle_programs(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleBurnRate, 1600 * Config.turtleFuelToEnergyFactor) }
        thenComputerOk()
        thenExecute {
            for (x in 1..3) for (y in 2..3) {
                for (z in 1..2) helper.assertBlockPresent(Blocks.AIR, BlockPos(x, y, z))
                helper.assertBlockPresent(Blocks.STONE, BlockPos(x, y, 3))
            }
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 0))
        }
    }

    /**
     * CC's gps and rednet in CraftOS over wireless modems (20.7): four CraftOS computers run `gps host`, the client finds
     * its position with `gps.locate` and talks to the first host with rednet (lookup, send / receive, broadcast). In a
     * batch of its own, as every wireless GPS test: their hosts would answer each other's clients (and they lose their
     * modems at the end, for the same reason).
     */
    @GameTest(timeoutTicks = CRAFTOS_NETWORK, batch = "craftos_network")
    fun Network(helper: GameTestHelper) = helper.sequence {
        helper.removeWirelessModemsAtEnd()
        thenComputerOk("client")
    }

    /**
     * rednet and gps between CraftOS and the JS OS (20.7): two CraftOS GPS hosts and two JS ones locate a CraftOS client
     * and a JS client; each client finds the other OS's echo host with `rednet.lookup` and exchanges messages with it
     * (number keys stay numbers) and a broadcast. In a batch of its own, as every wireless GPS test.
     */
    @GameTest(timeoutTicks = CRAFTOS_NETWORK, batch = "craftos_mixed_network")
    fun Mixed_network(helper: GameTestHelper) = helper.sequence {
        helper.removeWirelessModemsAtEnd()
        thenComputerOk("cc")
        thenComputerOk("js")
    }

    /**
     * A CraftOS computer and a JS one on separate wired networks talk rednet through the JS repeater (the service
     * rednet-repeat), in both directions (20.7); then the JS one joins CC's own `chat host` with our chat messages.
     */
    @GameTest(timeoutTicks = CRAFTOS_REPEATER)
    fun Mixed_repeater(helper: GameTestHelper) = helper.sequence {
        thenComputerOk("cc")
        thenComputerOk("js")
    }

    /** `craftos -s`'s exit code and arguments. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Exit_code(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }

    private companion object {
        private val GAME_PROFILE = GameProfile(UUID.fromString("5b0e9c2a-7d4f-4c1e-9b3a-2f6d8e1c4a70"), "[CC-Polyglot]")
    }
}

/** About twice the 103 ticks Network and Mixed_network take (both loaders), so that a hang fails soon. */
private const val CRAFTOS_NETWORK: Int = Timeouts.SECOND * 10

/** About twice the 49 ticks Mixed_repeater takes. */
private const val CRAFTOS_REPEATER: Int = Timeouts.SECOND * 5
