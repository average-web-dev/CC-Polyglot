// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/**
 * The programs of M6 that are not turtle ones: `eject`, `umount` and the command computer's `commands` / `exec`. The
 * test programs are in `ts/computer/tests/devices_test.*.ts` (Lua ones in `lua/computer/tests/`).
 */
class Devices_Test {
    /** `umount` removes the mount until the disk changes, `eject` drops the disk. */
    @GameTest(timeoutTicks = LONG)
    fun Eject_umount(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenWaitUntil { helper.assertItemEntityPresent(ModRegistry.Items.DISK.get(), BlockPos(2, 2, 1), 1.0) }
    }

    /** `commands` and `exec` on a command computer. */
    @GameTest(timeoutTicks = LONG)
    fun Exec(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }

    /** [Exec] for a Lua program: `commands`, `commands/async` and `spawn` (`lua/computer/tests/devices_test.exec_lua.lua`). */
    @GameTest(timeoutTicks = LONG)
    fun Exec_lua(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }

    /** CC's commands API in CraftOS (20.3 E; `lua/computer/tests/devices_test.craftos_commands.lua`). */
    @GameTest(timeoutTicks = LONG)
    fun Craftos_commands(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }
}

/** Programs start a cold ROM and run many turtle moves: far more ticks than the engine tests need. */
private const val LONG: Int = Timeouts.SECOND * 120
