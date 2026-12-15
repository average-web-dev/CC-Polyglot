// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.api.assertBlockHas
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenComputerOk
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

    /** `craftos -s`'s exit code and arguments. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Exit_code(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }
}
