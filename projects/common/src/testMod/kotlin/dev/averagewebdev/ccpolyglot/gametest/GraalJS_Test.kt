// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProviders
import dev.averagewebdev.ccpolyglot.gametest.api.GameTest
import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.ComputerBlockEntity
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files

/**
 * GraalJS in the real mod: a computer boots the firmware, init and ROM (Phase 18.4) into bash, where every
 * command is a process with a context of its own (Phase 18.5).
 */
class GraalJS_Test {
    // Each test is a batch of its own, as on 1.21.1 (TestFunction's batch name): their computers boot the whole OS.
    /**
     * The mod loader finds the built-in languages, JavaScript and Lua (Phase 20), through `ServiceLoader` (19.1): on
     * Forge, core's services file is in the jar.
     */
    @GameTest(template = "default", timeoutTicks = Timeouts.DEFAULT, batch = "graaljs_test.languages")
    fun Languages(helper: GameTestHelper) {
        val ids = LanguageProviders.installed().map { it.id() }
        if (ids != listOf("js", "lua")) helper.fail("Expected the languages [js, lua], got $ids")
        helper.succeed()
    }

    /** Place a computer with `program` as its `/<file>` and turn it on. */
    private fun start(helper: GameTestHelper, program: String, file: String = "program.js"): ServerComputer {
        val pos = BlockPos(2, 1, 2)
        helper.setBlock(pos, ModRegistry.Blocks.COMPUTER_ADVANCED.get())
        val computer = helper.getBlockEntity(pos, ComputerBlockEntity::class.java).createServerComputer()
        val dir = helper.level.server.getWorldPath(LevelResource(CCPolyglotAPI.MOD_ID)).resolve("computer/${computer.id}")
        Files.createDirectories(dir)
        Files.writeString(dir.resolve(file), program)
        computer.turnOn()
        return computer
    }

    /** Type `line` into the visible console and press Enter. */
    private fun enter(computer: ServerComputer, line: String) {
        val input = computer.createComputerInput()
        for (c in line) input.charTyped(c.code.toByte())
        input.keyDown(KEY_ENTER)
        input.keyUp(KEY_ENTER)
    }

    private fun GameTestHelper.waitForText(computer: ServerComputer, text: String) {
        val screen = screen(computer)
        if (!screen.contains(text)) fail("Expected '$text' on the screen:\n$screen")
    }

    @GameTest(template = "default", timeoutTicks = Timeouts.DEFAULT * 6, batch = "graaljs_test.boots")
    fun Boots(helper: GameTestHelper) = helper.sequence {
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
                console.log('hello from computer', getComputerID(), 'as process', process.pid > 0);
                const romIsEsm = /^export /m.test(fs.readFile('/rom/lib/timers.js', 'utf8'));
                console.log('rom is esm', romIsEsm, EventEmitter.once === once);
                await new Promise(resolve => setTimeout(resolve, 50));
                console.log('top-level await done', getComputerID === system.getComputerID);
                setTimeout(() => { process.exitCode = 7; }, 100);
                """.trimIndent(),
            )
        }
        thenWaitUntil { helper.waitForText(computer, "/ $") }
        thenExecute { enter(computer, "/program.js; echo status $?") }
        thenWaitUntil { helper.waitForText(computer, "status 7") }
        thenExecute {
            for (expected in listOf(
                "hello from computer ${computer.id} as process true",
                "rom is esm true true",
                "top-level await done true",
            )) {
                helper.waitForText(computer, expected)
            }
        }
    }

    /**
     * A Lua program (Phase 20) runs from bash: Cobalt from the mod jar, in its own class loader (`IsolatedLoader`).
     * A CC program runs in CraftOS (`craftos -s`): CC's ROM from `/rom/craftos`, a native module through its `require`.
     */
    @GameTest(template = "default", timeoutTicks = Timeouts.DEFAULT * 6, batch = "graaljs_test.lua")
    fun Lua(helper: GameTestHelper) = helper.sequence {
        lateinit var computer: ServerComputer
        thenExecute {
            computer = start(
                helper,
                """
                local fs = require("internal/fs")
                print("lua " .. _VERSION .. " " .. table.concat({...}, ",") .. " " .. tostring(fs.exists("/program.lua")))
                fs.writeFile("/cc.lua", [[
                local native = require("internal/fs")
                print("cc " .. tostring(native.exists("/cc.lua")) .. " " .. textutils.serialise({ fs.exists("rom/programs/shell.lua") }, { compact = true }))
                error("five", 0)
                ]])
                process.exitCode = 5
                """.trimIndent(),
                "program.lua",
            )
        }
        thenWaitUntil { helper.waitForText(computer, "/ $") }
        thenExecute { enter(computer, "/program.lua a b; echo status $?") }
        thenWaitUntil { helper.waitForText(computer, "status 5") }
        thenExecute {
            helper.waitForText(computer, "lua Lua 5.2 a,b true")
            enter(computer, "craftos -s /cc.lua; echo craftos $?")
        }
        thenWaitUntil { helper.waitForText(computer, "craftos 1") }
        thenExecute {
            helper.waitForText(computer, "cc true {true,}")
            helper.waitForText(computer, "five")
        }
    }

    /** The terminate button (Ctrl+C) interrupts a program: SIGINT, exit code 130. */
    @GameTest(template = "default", timeoutTicks = Timeouts.DEFAULT * 6, batch = "graaljs_test.interrupt")
    fun Interrupt(helper: GameTestHelper) = helper.sequence {
        lateinit var computer: ServerComputer
        thenExecute { computer = start(helper, "console.log('running'); setInterval(() => {}, 1000);") }
        thenWaitUntil { helper.waitForText(computer, "/ $") }
        thenExecute { enter(computer, "/program.js") }
        thenWaitUntil { helper.waitForText(computer, "running") }
        thenExecute { computer.terminate() }
        thenWaitUntil {
            val prompts = screen(computer).split("/ $").size - 1
            if (prompts < 2) helper.fail("Not interrupted:\n${screen(computer)}")
        }
        thenExecute { enter(computer, "echo status $?") }
        thenWaitUntil { helper.waitForText(computer, "status 130") }
    }

    private fun screen(computer: ServerComputer): String {
        val terminal = computer.terminalState.create()
        return (0 until terminal.height).joinToString("\n") { terminal.getLine(it).toString().trimEnd() }
    }

    companion object {
        private const val KEY_ENTER = 257
    }
}
