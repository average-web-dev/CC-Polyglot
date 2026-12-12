// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import org.junit.jupiter.api.Assertions.assertTrue

class Pocket_Programs_Test {
    /**
     * `equip` and `unequip` on a pocket computer: the player holds a pocket computer without an upgrade and a speaker;
     * `equip` puts the speaker on the pocket computer, `unequip` gives it back. The program is
     * `ts/computer/tests/pocket_programs_test.equip_unequip.ts`; it is a client test as it needs a player.
     */
    @GameTest(template = Structures.DEFAULT, timeoutTicks = LONG, tag = TestTags.CLIENT)
    fun Equip_unequip(context: GameTestHelper) = context.sequence {
        thenExecute {
            context.positionAt(BlockPos(2, 1, 2))
            val player = context.level.randomPlayer!!
            player.inventory.clearContent()

            val pocket = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            pocket.set(DataComponents.CUSTOM_NAME, Component.literal("pocket_programs_test.equip_unequip"))
            pocket.set(ModRegistry.DataComponents.ON.get(), true)
            // Computer 0 holds the test programs (not 1, the Kotlin-driven one), so that the JS test program runs.
            pocket.set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId.Computer(0))
            player.inventory.setItem(0, pocket)
            player.inventory.setItem(1, ItemStack(ModRegistry.Items.SPEAKER.get()))
        }
        thenComputerOk()
        thenExecute {
            val player = context.level.randomPlayer!!
            val speakers = (0 until player.inventory.containerSize).map { player.inventory.getItem(it) }
                .filter { it.`is`(ModRegistry.Items.SPEAKER.get()) }
            assertTrue(speakers.size == 1, "The speaker is back in the inventory after unequip")
        }
    }
}

/** Programs start a cold ROM and run many turtle moves: far more ticks than the engine tests need. */
private const val LONG: Int = Timeouts.SECOND * 120
