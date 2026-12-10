// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.junit.jupiter.api.Assertions.assertEquals

/**
 * Test our detail providers ([VanillaDetailRegistries]).
 */
class Details_Test {
    /**
     * Assert that items have their creative tabs availab.e
     */
    @GameTest(template = Structures.DEFAULT)
    fun Has_item_groups(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val details = VanillaDetailRegistries.ITEM_STACK.getDetails(ItemStack(Items.DIRT))
            assertEquals(
                listOf(
                    mapOf(
                        "displayName" to "Natural Blocks",
                        "id" to "minecraft:natural_blocks",
                    ),
                ),
                details["itemGroups"],
            )
        }
    }
}
