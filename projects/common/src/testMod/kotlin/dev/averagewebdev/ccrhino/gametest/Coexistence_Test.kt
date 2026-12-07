// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.gametest

import dev.averagewebdev.ccrhino.api.CCRhinoAPI
import dev.averagewebdev.ccrhino.gametest.api.sequence
import dev.averagewebdev.ccrhino.gametest.api.thenComputerOk
import dev.averagewebdev.ccrhino.shared.platform.PlatformHelper
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.BeforeBatch
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path

/**
 * Checks CC: Rhino runs next to CC: Tweaked (#76). Only registered when CC: Tweaked is installed, which the
 * `runGametestWithCCTweaked` tasks do.
 */
class Coexistence_Test {
    @BeforeBatch(batch = BATCH)
    fun writeCCTweakedStartup(level: ServerLevel) {
        // CC: Tweaked's computer 0 writes a file from its own storage, in Lua.
        val dir = computerDir(level, CC_TWEAKED, 0)
        Files.createDirectories(dir)
        Files.deleteIfExists(dir.resolve("ran.txt"))
        Files.writeString(dir.resolve("startup.lua"), "local f = fs.open(\"ran.txt\", \"w\") f.write(\"CC: Tweaked\") f.close()\n")
    }

    /**
     * Both mods' computers, with the same id, run in one world and keep their files apart.
     */
    @GameTest(batch = BATCH)
    fun Both_computers_run(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            assertBlockEntityOf(helper, BlockPos(1, 2, 2), CCRhinoAPI.MOD_ID)
            assertBlockEntityOf(helper, BlockPos(3, 2, 2), CC_TWEAKED)
        }
        thenComputerOk()
        thenWaitUntil {
            if (!Files.exists(computerDir(helper.level, CC_TWEAKED, 0).resolve("ran.txt"))) {
                throw GameTestAssertException("CC: Tweaked's computer has not run yet")
            }
        }
        thenExecute {
            val ours = computerDir(helper.level, CCRhinoAPI.MOD_ID, 0)
            val theirs = computerDir(helper.level, CC_TWEAKED, 0)
            assertContents(ours.resolve("ran.txt"), "CC: Rhino")
            assertContents(theirs.resolve("ran.txt"), "CC: Tweaked")
            if (Files.exists(ours.resolve("startup.lua"))) throw GameTestAssertException("CC: Tweaked's file is in CC: Rhino's storage")
            if (Files.exists(theirs.resolve("startup.js"))) throw GameTestAssertException("CC: Rhino's file is in CC: Tweaked's storage")
        }
    }

    companion object {
        private const val BATCH = "coexistence"
        private const val CC_TWEAKED = "computercraft"

        /** Whether CC: Tweaked is installed next to us. */
        fun isCCTweakedInstalled() = PlatformHelper.get().isModLoaded(CC_TWEAKED)

        private fun computerDir(level: ServerLevel, mod: String, id: Int): Path =
            level.server.getWorldPath(LevelResource(mod)).resolve("computer").resolve(id.toString())

        private fun assertBlockEntityOf(helper: GameTestHelper, pos: BlockPos, mod: String) {
            val blockEntity = helper.getBlockEntity<BlockEntity>(pos)
            val type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.type)
            if (type?.namespace != mod) throw GameTestAssertException("Expected a $mod block entity at $pos, got $type")
        }

        private fun assertContents(file: Path, expected: String) {
            if (!Files.exists(file)) throw GameTestAssertException("$file does not exist")
            val actual = Files.readString(file)
            if (actual != expected) throw GameTestAssertException("$file contains \"$actual\", expected \"$expected\"")
        }
    }
}
