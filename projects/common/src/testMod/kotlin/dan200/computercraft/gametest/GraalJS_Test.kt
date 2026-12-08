// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest

import dan200.computercraft.gametest.api.TestTags
import dan200.computercraft.gametest.api.Timeouts
import dan200.computercraft.gametest.api.sequence
import dan200.computercraft.shared.ModRegistry
import dan200.computercraft.shared.computer.blocks.ComputerBlockEntity
import dan200.computercraft.shared.computer.core.ServerComputer
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestGenerator
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.TestFunction
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files

/**
 * The GraalJS prototype (#83): a computer in the real mod boots the GraalJS bios and runs `/startup.js`. Only
 * registered with the tag `graaljs` (the `gametestGraal` run, which also sets `-Dcc-rhino.engine=graaljs`).
 */
class GraalJS_Test {
    @GameTestGenerator
    fun Boots(): List<TestFunction> {
        if (!TestTags.isEnabled(TAG)) return listOf()
        val name = "graaljs_test.boots"
        return listOf(TestFunction(name, name, "default", Timeouts.DEFAULT * 6, 0, true) { boots(it) })
    }

    private fun boots(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 2, 2)
        lateinit var computer: ServerComputer
        thenExecute {
            helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
            computer = (helper.getBlockEntity<ComputerBlockEntity>(pos)).createServerComputer()
            val dir = helper.level.server.getWorldPath(LevelResource("computercraft")).resolve("computer/${computer.id}")
            Files.createDirectories(dir)
            Files.writeString(
                dir.resolve("startup.js"),
                "const system = require('internal/system');\n" +
                    "console.log('hello from startup.js on computer', system.getComputerID());\n",
            )
            computer.turnOn()
        }
        thenWaitUntil {
            val screen = screen(computer)
            if (!screen.contains("/startup.js finished") && !screen.contains("rror")) helper.fail("Still booting:\n$screen")
        }
        thenExecute {
            val screen = screen(computer)
            for (expected in listOf("CC: Rhino on GraalJS", "hello from startup.js on computer ${computer.id}")) {
                if (!screen.contains(expected)) helper.fail("Expected '$expected' on the screen:\n$screen")
            }
        }
    }

    private fun screen(computer: ServerComputer): String {
        val terminal = computer.terminalState?.create() ?: return ""
        return (0 until terminal.height).joinToString("\n") { terminal.getLine(it).toString().trimEnd() }
    }

    companion object {
        const val TAG = "graaljs"
    }
}
