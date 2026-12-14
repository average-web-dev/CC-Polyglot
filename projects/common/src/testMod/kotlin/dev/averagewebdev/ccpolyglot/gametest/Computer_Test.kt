// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.client.gui.AbstractComputerScreen
import dev.averagewebdev.ccpolyglot.core.apis.RedstoneAPI
import dev.averagewebdev.ccpolyglot.core.apis.tty.ScreenAPI
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.AbstractComputerBlockEntity
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer
import dev.averagewebdev.ccpolyglot.test.core.assertArrayEquals
import dev.averagewebdev.ccpolyglot.test.core.computer.getApi
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LeverBlock
import net.minecraft.world.level.block.RedstoneLampBlock
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertThrows
import org.lwjgl.glfw.GLFW
import java.nio.file.Files
import kotlin.time.Duration.Companion.milliseconds

class Computer_Test {
    /**
     * Ensures redstone signals do not travel through computers.
     *
     * @see [#548](https://github.com/cc-tweaked/CC-Tweaked/issues/548)
     */
    @GameTest
    fun No_through_signal(context: GameTestHelper) = context.sequence {
        val lamp = BlockPos(2, 2, 4)
        val lever = BlockPos(2, 2, 0)
        thenExecute {
            context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should not be lit")
            context.modifyBlock(lever) { x -> x.setValue(LeverBlock.POWERED, true) }
        }
        thenIdle(3)
        thenExecute { context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should still not be lit") }
    }

    /**
     * Similar to the above, but with a repeater before the computer
     */
    @GameTest
    fun No_through_signal_reverse(context: GameTestHelper) = context.sequence {
        val lamp = BlockPos(2, 2, 4)
        val lever = BlockPos(2, 2, 0)
        thenExecute {
            context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should not be lit")
            context.modifyBlock(lever) { x -> x.setValue(LeverBlock.POWERED, true) }
        }
        thenIdle(3)
        thenExecute { context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should still not be lit") }
    }

    /**
     * Check computers propagate redstone to surrounding blocks.
     */
    @GameTest
    fun Set_and_destroy(context: GameTestHelper) = context.sequence {
        val lamp = BlockPos(2, 2, 3)

        thenOnComputer { getApi<RedstoneAPI>().setOutput(ComputerSide.BACK, true) }
        thenIdle(3)
        thenExecute { context.assertBlockHas(lamp, RedstoneLampBlock.LIT, true, "Lamp should be lit") }
        thenExecute { context.setBlock(BlockPos(2, 2, 2), Blocks.AIR) }
        thenIdle(4)
        thenExecute { context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should not be lit") }
    }

    /**
     * Check computers pick up propagated redstone to surrounding blocks.
     *
     * @see [#1520](https://github.com/cc-tweaked/CC-Tweaked/issues/1520)
     */
    @GameTest
    fun Self_output_update(context: GameTestHelper) = context.sequence {
        thenOnComputer {
            getApi<RedstoneAPI>().setOutput(ComputerSide.BACK, true)
            sleep(100.milliseconds)
            assertEquals(true, getApi<RedstoneAPI>().getInput(ComputerSide.BACK), "Input should be on")

            getApi<RedstoneAPI>().setOutput(ComputerSide.BACK, false)
            sleep(100.milliseconds)
            assertEquals(false, getApi<RedstoneAPI>().getInput(ComputerSide.BACK), "Input should be off")
        }
    }

    /**
     * Check chest peripherals are reattached with a new size.
     */
    @GameTest
    fun Chest_resizes_on_change(context: GameTestHelper) = context.sequence {
        thenOnComputer { callPeripheral("right", "size").assertArrayEquals(27) }
        thenExecute { context.placeItemAt(ItemStack(Items.CHEST), BlockPos(2, 2, 2), Direction.WEST) }
        thenIdle(1)
        thenOnComputer { callPeripheral("right", "size").assertArrayEquals(54) }
    }

    /**
     * Tests a computer item is dropped on explosion.
     */
    @GameTest
    fun Drops_on_explosion(context: GameTestHelper) = context.sequence {
        thenExecute {
            val explosionPos = Vec3.atCenterOf(context.absolutePos(BlockPos(2, 2, 2)))
            context.level.explode(null, explosionPos.x, explosionPos.y, explosionPos.z, 2.0f, Level.ExplosionInteraction.TNT)

            context.assertItemEntityCountIs(ModRegistry.Items.COMPUTER_NORMAL.get(), 1)
        }
    }

    /**
     * Check the client can open the computer UI and interact with it.
     */
    @ClientGameTest
    fun Open_on_client(context: GameTestHelper) = context.sequence {
        // Write "Hello, world!" and then print each event to the terminal.
        thenOnComputer { getApi<ScreenAPI>().terminal.write("Hello, world!") }
        thenStartComputer {
            val term = getApi<ScreenAPI>().terminal
            while (true) {
                val event = pullEvent()
                if (term.cursorY >= term.height) {
                    term.scroll(1)
                    term.setCursorPos(0, term.height)
                } else {
                    term.setCursorPos(0, term.cursorY + 1)
                }

                term.write(event.contentToString())
            }
        }
        // Teleport the player to the computer and then open it.
        thenExecute {
            context.positionAt(BlockPos(2, 2, 1))
            context.useBlock(BlockPos(2, 2, 2), context.level.randomPlayer!!)
        }
        // Assert the terminal is synced to the client.
        thenIdle(2)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.COMPUTER.get())
            val term = menu.terminal
            assertEquals("Hello, world!", term.getLine(0).toString().trim(), "Terminal contents is synced")
            assertTrue(menu.isOn, "Computer is on")
        }
        // Press a key on the client
        thenOnClient {
            val screen = minecraft.screen as AbstractComputerScreen<*>
            screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0)
            screen.keyReleased(GLFW.GLFW_KEY_A, 0, 0)
        }
        // And assert it is handled and sent back to the client
        thenIdle(2)
        thenOnClient {
            val term = getOpenMenu(ModRegistry.Menus.COMPUTER.get()).terminal
            assertEquals(
                "[key, ${GLFW.GLFW_KEY_A}, false]",
                term.getLine(1).toString().trim(),
                "Terminal contents is synced",
            )
            assertEquals(
                "[key_up, ${GLFW.GLFW_KEY_A}]",
                term.getLine(2).toString().trim(),
                "Terminal contents is synced",
            )
        }
    }

    /**
     * `/ccpolyglot log` makes a computer write its log: what its console shows and the processes it starts.
     */
    @GameTest(template = "default", timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Log_command(context: GameTestHelper) = context.sequence {
        val pos = BlockPos(2, 2, 2)
        lateinit var computer: ServerComputer
        fun command(text: String) {
            val server = context.level.server
            server.commands.performPrefixedCommand(server.createCommandSourceStack(), text)
        }
        fun log() = computer.logFile().let { if (Files.exists(it)) Files.readString(it) else "" }

        thenExecute {
            context.setBlock(pos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
            computer = (context.getBlockEntity(pos) as AbstractComputerBlockEntity).createServerComputer()
            Files.deleteIfExists(computer.logFile())
            command("ccpolyglot log on @c[instance=${computer.instanceUUID}]")
            assertTrue(computer.isLogging, "the computer logs")
            computer.turnOn()
        }
        thenWaitUntil {
            if (!log().contains("[kernel] pid 1 started (parent 0): bash")) throw GameTestAssertException("The shell has not started yet")
        }
        thenExecute {
            val log = log()
            assertTrue(log.contains("[computer] Turned on"), log)
            assertTrue(log.contains("[tty0] CC: Polyglot"), log)
            command("ccpolyglot log off @c[instance=${computer.instanceUUID}]")
            assertFalse(computer.isLogging, "the computer stopped logging")
            computer.shutdown()
        }
    }

    /**
     * A computer that fails and then shuts down before the server checks it keeps its failure: [thenComputerOk] reports
     * the message, not a timeout (#130).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Fail_survives_shutdown(context: GameTestHelper) = context.sequence {
        val label = "computer_test.fail_survives_shutdown"
        thenWaitUntil {
            if (!ComputerState.hasShutDown(label)) throw GameTestAssertException("Computer '$label' has not shut down yet.")
        }
        thenExecute {
            val state = ComputerState.get(label) ?: throw GameTestAssertException("The state of '$label' is gone.")
            assertTrue(state.isDone(ComputerState.DONE), "the computer reached DONE")
            val error = assertThrows(GameTestAssertException::class.java) { state.check(ComputerState.DONE) }
            assertEquals("the failure before the shutdown", error.message)
        }
    }
}
