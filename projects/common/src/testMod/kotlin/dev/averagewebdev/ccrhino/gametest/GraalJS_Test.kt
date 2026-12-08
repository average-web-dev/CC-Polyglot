// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.gametest

import dev.averagewebdev.ccrhino.api.CCRhinoAPI
import dev.averagewebdev.ccrhino.gametest.api.TestTags
import dev.averagewebdev.ccrhino.gametest.api.Timeouts
import dev.averagewebdev.ccrhino.gametest.api.sequence
import dev.averagewebdev.ccrhino.shared.ModRegistry
import dev.averagewebdev.ccrhino.shared.computer.blocks.ComputerBlockEntity
import dev.averagewebdev.ccrhino.shared.computer.core.ServerComputer
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestGenerator
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.TestFunction
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files

/**
 * GraalJS in the real mod (Phase 18.2): a computer boots the GraalJS bios, which runs `/startup.js` as a process of its
 * own. Only registered with the tag `graaljs` (the `gametestGraal` run, which also sets `-Dcc-rhino.engine=graaljs`).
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
            val dir = helper.level.server.getWorldPath(LevelResource(CCRhinoAPI.MOD_ID)).resolve("computer/${computer.id}")
            Files.createDirectories(dir)
            Files.writeString(
                dir.resolve("startup.js"),
                """
                const system = require('internal/system');
                console.log('hello from startup.js on computer', system.getComputerID(), 'as process', process.pid);
                setTimeout(() => { process.exitCode = 7; }, 100);
                """.trimIndent(),
            )
            computer.turnOn()
        }
        thenWaitUntil {
            val screen = screen(computer)
            if (!screen.contains("/startup.js finished") && !screen.contains("rror")) helper.fail("Still booting:\n$screen")
        }
        thenExecute {
            val screen = screen(computer)
            for (expected in listOf(
                "CC: Rhino on GraalJS",
                "hello from startup.js on computer ${computer.id} as process 1",
                "/startup.js finished (exit code 7)",
            )) {
                if (!screen.contains(expected)) helper.fail("Expected '$expected' on the screen:\n$screen")
            }
        }
    }

    private fun screen(computer: ServerComputer): String {
        val terminal = computer.terminalState.create()
        return (0 until terminal.height).joinToString("\n") { terminal.getLine(it).toString().trimEnd() }
    }

    companion object {
        const val TAG = "graaljs"
    }
}
