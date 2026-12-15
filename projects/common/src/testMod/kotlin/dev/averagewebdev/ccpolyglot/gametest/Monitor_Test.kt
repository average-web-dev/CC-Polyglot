// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.terminal.TerminalState
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlock
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorEdgeState
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorRenderer
import net.minecraft.commands.arguments.blocks.BlockInput
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestGenerator
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.TestFunction
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.*

class Monitor_Test {
    @GameTest
    fun Ensures_valid_on_place(context: GameTestHelper) = context.sequence {
        val pos = BlockPos(2, 2, 2)

        thenExecute {
            val tag = CompoundTag()
            tag.putInt("Width", 2)
            tag.putInt("Height", 2)

            val toSet = BlockInput(
                ModRegistry.Blocks.MONITOR_ADVANCED.get().defaultBlockState(),
                emptySet(),
                tag,
            )

            context.setBlock(pos, Blocks.AIR.defaultBlockState())
            context.setBlock(pos, toSet)
        }
        thenIdle(2)
        thenExecute {
            val tile = context.getBlockEntity(pos, ModRegistry.BlockEntities.MONITOR_ADVANCED.get())

            if (tile.width != 1 || tile.height != 1) {
                context.fail("Tile has width and height of ${tile.width}x${tile.height}, but should be 1x1", pos)
            }
        }
    }

    /**
     * When a monitor is destroyed, assert its neighbors correctly contract.
     */
    @GameTest
    fun Contract_on_destroy(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(BlockPos(2, 2, 2), Blocks.AIR.defaultBlockState())
            helper.assertBlockHas(BlockPos(1, 2, 2), MonitorBlock.STATE, MonitorEdgeState.NONE)
            helper.assertBlockHas(BlockPos(3, 2, 2), MonitorBlock.STATE, MonitorEdgeState.NONE)
        }
    }

    /**
     * When a monitor is destroyed and then replaced, the terminal is recreated.
     */
    @GameTest
    fun Creates_terminal(helper: GameTestHelper) = helper.sequence {
        fun monitorAt(x: Int) =
            helper.getBlockEntity(BlockPos(x, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())

        thenExecute {
            for (i in 1..3) {
                assertNull(monitorAt(i).cachedServerMonitor, "Monitor $i starts with no ServerMonitor")
            }

            monitorAt(2).peripheral()
            assertNotNull(monitorAt(1).cachedServerMonitor?.terminal, "Creating a peripheral creates a terminal")

            // Then remove the middle monitor and check it splits into two.
            helper.setBlock(BlockPos(2, 2, 2), Blocks.AIR.defaultBlockState())

            assertNotNull(monitorAt(3).cachedServerMonitor, "Origin retains its monitor")
            assertNull(monitorAt(3).cachedServerMonitor!!.terminal, "Origin deletes the terminal")
            assertNotEquals(monitorAt(1).cachedServerMonitor, monitorAt(3).cachedServerMonitor, "Monitors are different")

            // Then set the monitor, check it rejoins and recreates the terminal.
            val pos = BlockPos(2, 2, 2)
            helper.setBlock(pos, ModRegistry.Blocks.MONITOR_ADVANCED.get())
            ModRegistry.Blocks.MONITOR_ADVANCED.get().setPlacedBy(
                helper.level,
                helper.absolutePos(pos),
                helper.getBlockState(pos),
                EntityType.COW.create(helper.level),
                ItemStack.EMPTY,
            )
            monitorAt(2).peripheral()

            assertNotNull(monitorAt(1).cachedServerMonitor?.terminal, "Recreates the terminal")
        }
    }

    /**
     * A monitor's TTY renders what is written to it (ANSI colours included), and its size follows the monitor.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Tty_renders_output(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val monitor = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
            monitor.peripheral()
            val server = monitor.cachedServerMonitor!!
            val terminal = server.terminal!!
            val tty = server.tty

            assertEquals(terminal.width, tty.columns(), "TTY width follows the monitor")
            assertEquals(terminal.height, tty.rows(), "TTY height follows the monitor")

            tty.stdout().write("\u001b[31mhi\u001b[0m")
        }
        // The monitor shows what its TTY rendered on its next tick.
        thenIdle(2)
        thenExecute {
            val monitor = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
            val terminal = monitor.cachedServerMonitor!!.terminal!!
            assertEquals("hi", terminal.getLine(0).toString().substring(0, 2))
            assertEquals('e', terminal.getTextColourLine(0).toString()[0], "red text")
        }
    }

    /**
     * A program can take a monitor's display as a pixel framebuffer (#91): the monitor shows its pixels (6 × 9 per
     * cell) instead of the TTY, and the TTY again once it is closed. Its hidden text is not sent to players (#57).
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Framebuffer_shows_pixels(helper: GameTestHelper) = helper.sequence {
        var framebuffer: dev.averagewebdev.ccpolyglot.core.tty.Framebuffer? = null
        fun server() = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
            .cachedServerMonitor!!

        thenExecute {
            helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get()).peripheral()
            framebuffer = server().tty.openFramebuffer()
            assertNotNull(framebuffer, "the display is free")
            assertNull(server().tty.openFramebuffer(), "one holder at a time")
            framebuffer!!.fill(0, 0, 6, 9, 14)
        }
        thenIdle(2)
        thenExecute {
            val terminal = server().terminal!!
            val pixels = terminal.pixels
            assertNotNull(pixels, "the monitor shows pixels")
            assertEquals(terminal.width * 6 * terminal.height * 9, pixels!!.size)
            assertEquals(14, pixels[0].toInt(), "the first cell is orange")
            assertEquals(0, pixels[6].toInt(), "the rest is black")
            val textSize = terminal.width * terminal.height * 2
            assertTrue(TerminalState.create(terminal)!!.size() < textSize, "no text in the state sent to players")
            framebuffer!!.close()
        }
        thenIdle(2)
        thenExecute {
            val terminal = server().terminal!!
            assertNull(terminal.pixels, "text again once it is closed")
            assertTrue(TerminalState.create(terminal)!!.size() >= terminal.width * terminal.height * 2, "the text is sent again")
        }
    }

    /**
     * A touch on a monitor reaches its TTY as a mouse press and release: in pixels (6 × 9 per cell) once the program
     * asked for SGR-Pixels ({@code ESC [ ? 1016 h}), in cells otherwise.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Touch_reports_pixels(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        fun monitor() = helper.getBlockEntity(pos, ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
        fun touch() {
            // The middle of the middle block of the 3 × 1 monitor: the middle of its display.
            val absolute = helper.absolutePos(pos)
            val hit = BlockHitResult(Vec3.atCenterOf(absolute), monitor().front, absolute, false)
            helper.getBlockState(pos).useWithoutItem(helper.level, helper.makeMockPlayer(GameType.SURVIVAL), hit)
        }

        thenExecute {
            monitor().peripheral()
            val tty = monitor().cachedServerMonitor!!.tty
            val terminal = monitor().cachedServerMonitor!!.terminal!!
            tty.setRaw(true)
            val x = terminal.width * 6 / 2 + 1
            val y = terminal.height * 9 / 2 + 1

            tty.stdout().write("\u001b[?1000;1016h")
            touch()
            assertEquals("\u001b[<0;$x;${y}M\u001b[<0;$x;${y}m", tty.stdin().read().data(), "pixels, starting at 1")

            tty.stdout().write("\u001b[?1006h")
            touch()
            val column = (x - 1) / 6 + 1
            val row = (y - 1) / 9 + 1
            assertEquals("\u001b[<0;$column;${row}M\u001b[<0;$column;${row}m", tty.stdin().read().data(), "cells")
        }
    }

    /**
     * CraftOS draws on a monitor through CC's monitor methods and runs CC's `monitor` program there; a touch reaches it
     * as CC's monitor_touch (20.5 C, `lua/computer/tests/monitor_test.craftos_monitor.lua`).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Craftos_monitor(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        fun monitor() = helper.getBlockEntity(pos, ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
        // The monitor's terminal exists once the computer has asked for the monitor.
        fun line(y: Int) = monitor().cachedServerMonitor?.terminal?.getLine(y)?.toString() ?: ""

        thenWaitUntil {
            // A program that failed before drawing reports its error rather than the wait.
            ComputerState.get("monitor_test.craftos_monitor")?.takeIf { it.isDone(ComputerState.DONE) }?.check(ComputerState.DONE)
            if (!line(3).startsWith("touch me")) helper.fail("CraftOS has not drawn yet")
        }
        thenExecute {
            val absolute = helper.absolutePos(pos)
            val hit = BlockHitResult(Vec3.atCenterOf(absolute), monitor().front, absolute, false)
            helper.getBlockState(pos).useWithoutItem(helper.level, helper.makeMockPlayer(GameType.SURVIVAL), hit)
        }
        thenComputerOk()
        thenExecute {
            val terminal = monitor().cachedServerMonitor!!.terminal!!
            assertEquals("hello", line(0).substring(0, 5))
            assertEquals("ee", terminal.getTextColourLine(0).toString().substring(0, 2), "red text")
            assertEquals("xy", line(0).substring(terminal.width - 2), "cut at the right edge")
            assertEquals(" ab", line(1).substring(0, 3))
            assertEquals("01", terminal.getTextColourLine(1).toString().substring(1, 3), "blit's colours")
            assertEquals("on monitor", line(2).trimEnd(), "CC's monitor program")
            assertEquals("touched", line(3).trimEnd())
        }
    }

    /**
     * A monitor that grows past its origin (to the left or upwards) keeps its terminal and TTY, so a program drawing
     * on it goes on and sees the new size.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Keeps_tty_when_growing_past_its_origin(helper: GameTestHelper) = helper.sequence {
        fun monitorAt(x: Int) =
            helper.getBlockEntity(BlockPos(x, 2, 2), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())

        thenExecute {
            // Remove the origin: the other two blocks form a monitor of their own, with a new origin.
            helper.setBlock(BlockPos(3, 2, 2), Blocks.AIR.defaultBlockState())
            monitorAt(2).peripheral()
            val server = monitorAt(1).cachedServerMonitor!!
            val tty = server.tty
            val columns = tty.columns()
            tty.stdout().write("hi")

            // Put it back: the monitor grows past its origin and takes the old terminal along.
            val pos = BlockPos(3, 2, 2)
            helper.setBlock(pos, ModRegistry.Blocks.MONITOR_ADVANCED.get())
            ModRegistry.Blocks.MONITOR_ADVANCED.get().setPlacedBy(
                helper.level,
                helper.absolutePos(pos),
                helper.getBlockState(pos),
                EntityType.COW.create(helper.level),
                ItemStack.EMPTY,
            )

            for (x in 1..3) assertSame(server, monitorAt(x).cachedServerMonitor, "Monitor $x shares the old terminal")
            assertEquals(3, monitorAt(3).width, "One monitor of three blocks")
            assertSame(tty, server.tty, "The TTY stays")
            assertTrue(tty.columns() > columns, "The TTY grew from $columns columns to ${tty.columns()}")
            tty.stdout().write("!")
            assertNotNull(server.terminal, "The terminal is still shown")
        }
    }

    /**
     * Test monitors render correctly
     */
    @GameTestGenerator
    fun Render_monitor_tests(): List<TestFunction> {
        val tests = mutableListOf<TestFunction>()

        fun addTest(label: String, renderer: MonitorRenderer, time: Long = Times.NOON, tag: String = TestTags.CLIENT) {
            if (!TestTags.isEnabled(tag)) return

            val className = this::class.java.simpleName.lowercase()
            val testName = "$className.render_monitor"

            tests.add(
                TestFunction(
                    "$testName.$label",
                    "$testName.$label",
                    testName,
                    Timeouts.DEFAULT,
                    0,
                    true,
                ) { renderMonitor(it, renderer, time) },
            )
        }

        addTest("tbo_noon", MonitorRenderer.TBO, Times.NOON)
        addTest("tbo_midnight", MonitorRenderer.TBO, Times.MIDNIGHT)
        addTest("vbo_noon", MonitorRenderer.VBO, Times.NOON)
        addTest("vbo_midnight", MonitorRenderer.VBO, Times.MIDNIGHT)

        addTest("sodium_tbo", MonitorRenderer.TBO, tag = "sodium")
        addTest("sodium_vbo", MonitorRenderer.VBO, tag = "sodium")

        addTest("iris_noon", MonitorRenderer.BEST, Times.NOON, tag = "iris")
        addTest("iris_midnight", MonitorRenderer.BEST, Times.MIDNIGHT, tag = "iris")

        return tests
    }

    private fun renderMonitor(helper: GameTestHelper, renderer: MonitorRenderer, time: Long) = helper.sequence {
        thenExecute {
            Config.monitorRenderer = renderer
            helper.level.dayTime = time
            helper.positionAtArmorStand()

            // Get the monitor and peripheral. This forces us to create a server monitor at this location.
            val monitor = helper.getBlockEntity(BlockPos(2, 2, 3), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
            monitor.peripheral()
        }
        // Let the new monitor show its (empty) TTY first, which would otherwise replace what we write here.
        thenIdle(2)
        thenExecute {
            val monitor = helper.getBlockEntity(BlockPos(2, 2, 3), ModRegistry.BlockEntities.MONITOR_ADVANCED.get())
            val terminal = monitor.cachedServerMonitor!!.terminal!!
            terminal.write("Hello, world!")
            terminal.setCursorPos(1, 2)
            terminal.textColour = 2
            terminal.backgroundColour = 3
            terminal.write("Some coloured text")
        }

        thenScreenshot()

        thenExecute { helper.level.dayTime = Times.NOON }
    }
}
