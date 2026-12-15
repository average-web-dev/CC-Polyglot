// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries
import dev.averagewebdev.ccpolyglot.api.scripting.ObjectArguments
import dev.averagewebdev.ccpolyglot.core.apis.PeripheralAPI
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.api.assertContainerExactly
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenComputerOk
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnComputer
import dev.averagewebdev.ccpolyglot.test.core.assertArrayEquals
import dev.averagewebdev.ccpolyglot.test.core.computer.getApi
import net.minecraft.core.BlockPos
import net.minecraft.core.NonNullList
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.world.LockCode
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.CustomData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class Inventory_Test {
    /**
     * Ensures inventory methods check an item is valid before moving it.
     *
     * @see <https://github.com/cc-tweaked/cc-restitched/issues/121>
     */
    @GameTest
    fun Checks_valid_item(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            getApi<PeripheralAPI>().call(
                context,
                ObjectArguments(findPeripheral("minecraft:barrel")!!, "pushItems", findPeripheral("minecraft:shulker_box")!!, 0),
            ).await().assertArrayEquals(0, message = "Does not move items")
        }
        thenExecute {
            helper.assertContainerExactly(BlockPos(1, 2, 2), listOf())
            helper.assertContainerExactly(BlockPos(3, 2, 2), listOf(ItemStack(Items.SHULKER_BOX)))
        }
    }

    /**
     * Ensures inventory methods check an item is valid before moving it.
     *
     * @see <https://github.com/cc-tweaked/cc-restitched/issues/122>
     */
    @GameTest
    fun Fails_on_full(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            getApi<PeripheralAPI>().call(
                context,
                ObjectArguments(findPeripheral("minecraft:furnace")!!, "pushItems", findPeripheral("minecraft:barrel")!!, 0),
            ).await().assertArrayEquals(0, message = "Does not move items")
        }
        thenExecute {
            helper.assertContainerExactly(BlockPos(1, 2, 2), listOf(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.IRON_INGOT)))
            helper.assertContainerExactly(BlockPos(3, 2, 2), NonNullList.withSize(27, ItemStack(Items.POLISHED_ANDESITE)))
        }
    }

    /**
     * Ensures inventory methods see a complete double chest
     *
     * @see <https://github.com/cc-tweaked/CC-Tweaked/issues/1279>
     */
    @GameTest
    fun Double_chest_size(helper: GameTestHelper) = helper.sequence {
        // FIXME: There's several ticks at the start of this test, where the chest sends block updates, which causes the
        //  peripheral to be (re)created. Wait for those to expire. A main-thread call that lands while the peripheral is
        //  being recreated returns null (GuardedContext), so two ticks were not always enough on slower CI runners.
        thenIdle(5)

        thenOnComputer {
            getApi<PeripheralAPI>().call(context, ObjectArguments("left", "size")).await()
                .assertArrayEquals(54, message = "Has 54 slots")
            getApi<PeripheralAPI>().call(context, ObjectArguments("left", "pushItems", getApi<PeripheralAPI>().getDeviceOn("right")!!, 0)).await()
                .assertArrayEquals(32, message = "Moved 32 items into a double chest")
        }
    }

    /**
     * The generic fluid_storage and energy_storage devices work on both loaders and move any amount of fluid (#81).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Fluid_and_energy_storage(helper: GameTestHelper) = helper.sequence {
        // As in Double_chest_size: wait for the block updates which recreate the peripherals.
        thenIdle(5)
        thenComputerOk()
    }

    /**
     * CraftOS shows item and fluid details in CC's form (20.3 C): slots and tanks from 1, CC's `nbt` hash, mB.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Craftos_details(helper: GameTestHelper) = helper.sequence {
        thenIdle(5)
        thenComputerOk()
    }

    /**
     * The detailed information of an item shows its components, except those in
     * `cc_polyglot:hidden_item_components` (loaded from the mod's data): custom data and a lock stay hidden.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Item_components(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val stack = ItemStack(Items.DIAMOND_SWORD)
            stack.set(DataComponents.DAMAGE, 5)
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Edge"))
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(CompoundTag().also { it.putString("secret", "x") }))
            stack.set(DataComponents.LOCK, LockCode("key"))

            val details = VanillaDetailRegistries.ITEM_STACK.getDetails(stack)
            val components = details["components"] as Map<*, *>
            assertEquals(5, components["minecraft:damage"], "The damage")
            assertTrue(components.containsKey("minecraft:custom_name"), "The name")
            assertFalse(components.containsKey("minecraft:custom_data"), "Custom data is hidden")
            assertFalse(components.containsKey("minecraft:lock"), "A lock is hidden")
            assertFalse(details.containsKey("componentsOmitted"), "Hidden components are not named")
        }
    }

}
