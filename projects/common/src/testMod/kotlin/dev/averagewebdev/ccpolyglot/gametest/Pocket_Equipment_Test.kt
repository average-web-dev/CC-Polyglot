// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketEquipmentCarrier
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.pocket.recipes.PocketComputerUpgradeRecipe
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.level.material.Fluids
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.UUID

/**
 * Items that hold items, fluids or energy on the back of a pocket computer (#104 P2).
 */
class Pocket_Equipment_Test {
    /**
     * A pocket computer equips a shulker box, keeping its contents through the device, unequipping and its own item;
     * one energy cell of a stack; never a bucket, a turtle or another pocket computer.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Equip_and_unequip(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val box = ItemStack(Items.RED_SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIAMOND, 5))))
            player.inventory.setItem(1, box)
            player.inventory.setItem(2, ItemStack(item("energy_cell"), 3))
            val pocket = Pocket(player)

            assertTrue(PocketAPI(pocket.brain).equipBack().value() == true, "Equip the box")
            val device = pocket.device()
            assertEquals("minecraft:shulker_box", device.type, "The placed block's type")
            assertTrue(device.additionalTypes.containsAll(listOf(PocketEquipmentCarrier.TYPE, EquipmentPeripheral.INVENTORY)))
            assertEquals(5, device.items()!!.getItem(0).count, "The box's diamonds")
            assertTrue(player.inventory.getItem(1).isEmpty, "The box left the inventory")

            pocket.tick()
            val stored = PocketComputerItem.getUpgradeWithData(pocket.stack)!!.getUpgradeItem()
            assertEquals(5, stored.get(DataComponents.CONTAINER)?.nonEmptyItems()?.sumOf { it.count }, "The pocket computer's item keeps the box's diamonds")

            assertTrue(PocketAPI(pocket.brain).equipBack().value() == true, "Swap the box for an energy cell")
            assertEquals(2, player.inventory.getItem(2).count, "One cell of the stack is equipped")
            val cell = pocket.device()
            assertEquals("cctest:energy_cell", cell.type)
            assertTrue(cell.additionalTypes.contains(EquipmentPeripheral.ENERGY_STORAGE))
            val returned = player.inventory.getItem(1)
            assertEquals(Items.RED_SHULKER_BOX, returned.item, "The box came back")
            assertEquals(5, returned.get(DataComponents.CONTAINER)?.nonEmptyItems()?.sumOf { it.count }, "The box keeps its diamonds")

            val registries = helper.level.registryAccess()
            for (excluded in listOf(ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())) {
                assertNull(PocketUpgrades.instance().get(registries, ItemStack(excluded)), "$excluded is not pocket equipment")
            }
            assertEquals(
                ModRegistry.PocketUpgradeTypes.EQUIPMENT.get(),
                PocketUpgrades.instance().get(registries, ItemStack(ModRegistry.Items.TANK.get()))?.upgrade()?.type,
                "A tank is",
            )
            assertEquals(
                ModRegistry.PocketUpgradeTypes.EQUIPMENT.get(),
                PocketUpgrades.instance().get(registries, ItemStack(Items.WATER_BUCKET))?.upgrade()?.type,
                "A bucket is",
            )
        }
    }

    /**
     * A bucket is a tank of 1000 mB that stays the same device when filling it swaps the item, and one created again
     * (as after a reload) has the same type and id.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Bucket(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(1, ItemStack(Items.BUCKET))
            val pocket = Pocket(player)
            PocketAPI(pocket.brain).equipBack()

            val computer = pocket.brain.computer()
            val device = pocket.device()
            assertEquals(EquipmentPeripheral.BUCKET, device.type)
            val types = device.additionalTypes
            val id = computer.deviceId(ComputerSide.BACK, device)

            val fluids = device.fluids()!!
            assertEquals(0L, fluids.insert(Fluids.WATER, 250, false), "A part of a bucket is refused")
            assertEquals(1000L, fluids.insert(Fluids.WATER, 1000, false), "Fill the bucket")
            assertEquals(Items.WATER_BUCKET, pocket.brain.upgradeHandle!!.item.item, "The item is a water bucket now")
            pocket.tick()
            assertSame(device, computer.getPeripheral(ComputerSide.BACK), "The device was not replaced")
            assertEquals(id, computer.deviceId(ComputerSide.BACK, device), "The same id")

            pocket.brain.invalidatePeripheral()
            val again = pocket.device()
            assertEquals(EquipmentPeripheral.BUCKET, again.type, "A water bucket has the type of every bucket")
            assertEquals(types, again.additionalTypes)
            assertEquals(id, computer.deviceId(ComputerSide.BACK, again), "The id is kept")
            assertEquals(1000L, again.fluids()!!.extract(null, 1000, false).amount(), "Empty it")
            assertEquals(Items.BUCKET, pocket.brain.upgradeHandle!!.item.item)
        }
    }

    /**
     * Crafting a shulker box onto a pocket computer keeps its contents.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafted_keeps_contents(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val box = ItemStack(Items.SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT, 12))))

            val recipe = PocketComputerUpgradeRecipe(CraftingBookCategory.MISC)
            val input = CraftingInput.of(1, 2, listOf(box, ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())))
            val pocket = recipe.assemble(input, helper.level.registryAccess())

            val upgrade = checkNotNull(PocketComputerItem.getUpgradeWithData(pocket)) { "The pocket computer has an upgrade" }
            assertEquals(ModRegistry.PocketUpgradeTypes.EQUIPMENT.get(), upgrade.upgrade().type, "The equipment upgrade")
            assertEquals(12, upgrade.getUpgradeItem().get(DataComponents.CONTAINER)?.nonEmptyItems()?.sumOf { it.count }, "The box keeps its dirt")
        }
    }

    /**
     * A pocket computer carrying a battery is an energy item: a charger puts energy into the equipped battery, the
     * running computer sees it, and the unequipped battery keeps it.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Energy_item(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(1, ItemStack(item("battery")))
            val pocket = Pocket(player)
            val slot = PocketSlot(player)
            assertNull(PlatformHelper.get().getEnergyStorage(slot), "Without a battery the pocket computer holds no energy")

            PocketAPI(pocket.brain).equipBack()
            pocket.tick()
            val device = pocket.device()
            val pocketEnergy = checkNotNull(PlatformHelper.get().getEnergyStorage(slot)) { "The pocket computer holds energy" }
            assertEquals(2_500, pocketEnergy.receiveEnergy(2_500, false), "A charger charges it")
            assertEquals(2_500L, pocketEnergy.energyStored)
            pocket.tick()
            assertEquals(2_500L, device.energy()!!.energyStored, "The running computer sees the charge")
            assertSame(device, pocket.brain.computer().getPeripheral(ComputerSide.BACK), "The device was not replaced")

            assertEquals(1_000, pocketEnergy.extractEnergy(1_000, false), "A charger empties it")
            pocket.tick()
            assertEquals(1_500L, device.energy()!!.energyStored)

            PocketAPI(pocket.brain).unequipBack()
            val unequipped = (0 until player.inventory.containerSize).map { player.inventory.getItem(it) }
                .firstOrNull { it.`is`(item("battery")) && playerEnergy(it) == 1_500 }
            assertNotNull(unequipped, "The unequipped battery keeps its charge")
        }
    }

    private class Pocket(val player: ServerPlayer) {
        val holder: PocketHolder
        val brain: PocketBrain

        // The stack in the slot now: Fabric's item transfers exchange it for a new one, as the game ticks what is there.
        val stack: ItemStack get() = player.inventory.getItem(0)

        init {
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            player.inventory.setItem(0, stack)
            holder = PocketHolder.PlayerHolder(player, 0)
            brain = (stack.item as PocketComputerItem).getOrCreateBrain(holder, stack)
        }

        fun device() = brain.computer().getPeripheral(ComputerSide.BACK) as EquipmentPeripheral

        fun tick() = (stack.item as PocketComputerItem).tick(stack, holder, brain)
    }

    private class PocketSlot(val player: ServerPlayer) : PlatformHelper.ItemReference {
        override fun get(): ItemStack = player.inventory.getItem(0)
        override fun set(stack: ItemStack) = player.inventory.setItem(0, stack)
    }

    companion object {
        private val GAME_PROFILE = GameProfile(UUID.fromString("5a4b7ba2-7a8e-4a2c-9b35-36f5ff0e4a10"), "[CC-Polyglot]")

        private fun item(name: String) = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", name))

        private fun playerEnergy(stack: ItemStack) =
            PlatformHelper.get().getEnergyStorage(PlatformHelper.ItemReference.readOnly(stack))?.energyStored?.toInt() ?: 0
    }
}
