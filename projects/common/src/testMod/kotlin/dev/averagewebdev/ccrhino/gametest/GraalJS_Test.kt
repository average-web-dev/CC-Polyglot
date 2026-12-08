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
 * own, over GraalJS's build of the ROM (Phase 18.4). Only registered with the tag `graaljs` (the `gametestGraal` run, which also sets `-Dcc-rhino.engine=graaljs`).
 */
class GraalJS_Test {
    @GameTestGenerator
    fun Boots(): List<TestFunction> {
        if (!TestTags.isEnabled(TAG)) return listOf()
        return listOf(
            TestFunction("graaljs_test.boots", "graaljs_test.boots", "default", Timeouts.DEFAULT * 6, 0, true) { boots(it) },
            TestFunction("graaljs_test.interrupt", "graaljs_test.interrupt", "default", Timeouts.DEFAULT * 6, 0, true) { interrupt(it) },
        )
    }

    /** Place a computer with `startup` as its `/startup.js` and turn it on. */
    private fun start(helper: GameTestHelper, startup: String): ServerComputer {
        val pos = BlockPos(2, 2, 2)
        helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
        val computer = (helper.getBlockEntity<ComputerBlockEntity>(pos)).createServerComputer()
        val dir = helper.level.server.getWorldPath(LevelResource(CCRhinoAPI.MOD_ID)).resolve("computer/${computer.id}")
        Files.createDirectories(dir)
        Files.writeString(dir.resolve("startup.js"), startup)
        computer.turnOn()
        return computer
    }

    private fun boots(helper: GameTestHelper) = helper.sequence {
        lateinit var computer: ServerComputer
        thenExecute {
            computer = start(
                helper,
                """
                // An ES module (Phase 18.3), read from the computer's own drive; the native module through its ES face.
                import system, { getComputerID } from 'internal/system';
                import fs from 'internal/fs';
                // GraalJS's build of the ROM (Phase 18.4): native ES modules; a ROM module's default import is its value.
                import EventEmitter, { once } from 'events';
                console.log('hello from startup.js on computer', getComputerID(), 'as process', process.pid);
                const romIsEsm = /^export /m.test(fs.readFileSync('/rom/lib/timers.js', 'utf8'));
                console.log('rom is esm', romIsEsm, EventEmitter.once === once);
                await new Promise(resolve => setTimeout(resolve, 50));
                console.log('top-level await done', getComputerID === system.getComputerID);
                setTimeout(() => { process.exitCode = 7; }, 100);
                """.trimIndent(),
            )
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
                "rom is esm true true",
                "top-level await done true",
                "/startup.js finished (exit code 7)",
            )) {
                if (!screen.contains(expected)) helper.fail("Expected '$expected' on the screen:\n$screen")
            }
        }
    }

    /** The terminate button (Ctrl+C) interrupts `/startup.js`: SIGINT, exit code 130. */
    private fun interrupt(helper: GameTestHelper) = helper.sequence {
        lateinit var computer: ServerComputer
        thenExecute {
            computer = start(helper, "console.log('running'); setInterval(() => {}, 1000);")
        }
        thenWaitUntil {
            val screen = screen(computer)
            if (!screen.contains("running")) helper.fail("Still booting:\n$screen")
        }
        thenExecute { computer.terminate() }
        thenWaitUntil {
            val screen = screen(computer)
            if (!screen.contains("/startup.js finished (exit code 130, SIGINT)")) helper.fail("Not interrupted:\n$screen")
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
