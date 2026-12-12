// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries
import dev.averagewebdev.ccpolyglot.gametest.api.GameTest
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails
import net.minecraft.gametest.framework.GameTest
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
            val details = VanillaDetailRegistries.ITEM_STACK.getDetails(helper.level.registryAccess(), ItemStack(Items.DIRT))
            assertEquals(
                listOf(ItemDetails.ItemGroup("minecraft:natural_blocks", "Natural Blocks")),
                details["itemGroups"],
            )
        }
    }
}
