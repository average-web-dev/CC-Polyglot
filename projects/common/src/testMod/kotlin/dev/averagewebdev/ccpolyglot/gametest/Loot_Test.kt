// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.GameTest
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChestBlockEntity
import net.minecraft.world.level.storage.loot.BuiltInLootTables

class Loot_Test {
    /**
     * Test that the loot tables will spawn in treasure disks.
     */
    @GameTest(template = Structures.DEFAULT, required = false) // FIXME: We may need to inject this as a datapack instead
    fun Chest_contains_disk(context: GameTestHelper) = context.sequence {
        thenExecute {
            val pos = BlockPos(2, 1, 2)

            context.setBlock(pos, Blocks.CHEST)
            val chest = context.getBlockEntity(pos, ChestBlockEntity::class.java)
            chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 123)
            chest.unpackLootTable(null)

            context.assertContainerContains(pos, ModRegistry.Items.TREASURE_DISK.get())
        }
    }
}
