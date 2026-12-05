// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.*
import dan200.computercraft.shared.ModRegistry
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/**
 * The programs of M6 that are not turtle ones: `eject`, `umount` and the command computer's `commands` / `exec`. The
 * test programs are in `ts/computer/tests/devices_test.*.ts`.
 */
class Devices_Test {
    /** `umount` removes the mount until the disk changes, `eject` drops the disk. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Eject_umount(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenWaitUntil { helper.assertItemEntityPresent(ModRegistry.Items.DISK.get(), BlockPos(2, 2, 1), 1.0) }
    }

    /** `commands` and `exec` on a command computer. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Exec(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }
}
