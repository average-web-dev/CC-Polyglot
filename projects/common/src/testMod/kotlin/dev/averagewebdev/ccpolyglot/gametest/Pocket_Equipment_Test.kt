// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.overrideConfig
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.core.EnergyDrillItem
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentInventoryMethods
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PlayerAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerAccess
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketEquipmentCarrier
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketInventoryExtras
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketInventoryMenu
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketTankExtras
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.pocket.recipes.PocketComputerUpgradeRecipe
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.Optional
import java.util.UUID

/**
 * Items that hold items, fluids or energy on a pocket computer, its two slots and the charger (#104).
 */
class Pocket_Equipment_Test {
    /**
     * A pocket computer equips a shulker box, keeping its contents through the device, unequipping and its own item;
     * one energy cell of a stack; a bucket; never a turtle or another pocket computer.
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

            assertTrue(PocketAPI(pocket.brain).equipModule(Optional.empty()).value()!!.isNotEmpty(), "Equip the box")
            val device = pocket.device()
            assertEquals("minecraft:shulker_box", device.type, "The placed block's type")
            assertTrue(device.additionalTypes.containsAll(listOf(PocketEquipmentCarrier.TYPE, EquipmentPeripheral.INVENTORY)))
            assertEquals(5, device.items()!!.getItem(0).count, "The box's diamonds")
            assertTrue(player.inventory.getItem(1).isEmpty, "The box left the inventory")

            pocket.tick()
            val stored = PocketComputerItem.getUpgradeWithData(pocket.stack)!!.getUpgradeItem()
            assertEquals(5, stored.get(DataComponents.CONTAINER)?.nonEmptyItems()?.sumOf { it.count }, "The pocket computer's item keeps the box's diamonds")

            assertTrue(PocketAPI(pocket.brain).equipModule(Optional.of(0)).value()!!.isNotEmpty(), "Swap the box for an energy cell")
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
            PocketAPI(pocket.brain).equipModule(Optional.empty())

            val computer = pocket.brain.computer()
            val device = pocket.device()
            assertEquals(EquipmentPeripheral.BUCKET, device.type)
            val types = device.additionalTypes
            val id = pocket.brain.slot(0).deviceId()

            val fluids = device.fluids()!!
            assertEquals(0L, fluids.insert(Fluids.WATER, 250, false), "A part of a bucket is refused")
            assertEquals(1000L, fluids.insert(Fluids.WATER, 1000, false), "Fill the bucket")
            assertEquals(Items.WATER_BUCKET, pocket.brain.upgradeHandle!!.item.item, "The item is a water bucket now")
            pocket.tick()
            assertSame(device, pocket.brain.slot(0).device(), "The device was not replaced")
            assertEquals(id, pocket.brain.slot(0).deviceId(), "The same id")

            pocket.brain.invalidatePeripheral()
            val again = pocket.device()
            assertEquals(EquipmentPeripheral.BUCKET, again.type, "A water bucket has the type of every bucket")
            assertEquals(types, again.additionalTypes)
            assertEquals(id, pocket.brain.slot(0).deviceId(), "The id is kept")
            assertEquals(1000L, again.fluids()!!.extract(null, 1000, false).amount(), "Empty it")
            assertEquals(Items.BUCKET, pocket.brain.upgradeHandle!!.item.item)
        }
    }

    /**
     * An equipped box moving items into itself keeps them (#124), named by its side or by its id, also in the item
     * that is saved; as on a turtle (`Turtle_Test.Equipment_moves_into_itself`).
     */
    @GameTest(template = Structures.DEFAULT)
    fun Equipment_moves_into_itself(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val box = ItemStack(Items.SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT, 32))))
            player.inventory.setItem(1, box)
            val pocket = Pocket(player)
            PocketAPI(pocket.brain).equipModule(Optional.empty())

            val device = pocket.device()
            val id = pocket.brain.slot(0).deviceId()!!
            val computer = DeviceAccess(mapOf("top" to device, id to device))
            val methods = EquipmentInventoryMethods()
            fun counts() = device.items()!!.let { items -> (0 until 3).map { items.getItem(it).count } }

            methods.pullItems(device.item(), computer, "top", 0, Optional.of(5), Optional.empty())
            assertEquals(listOf(32, 0, 0), counts(), "Pulling from its own side")
            methods.pullItems(device.item(), computer, id, 0, Optional.of(5), Optional.empty())
            assertEquals(listOf(32, 0, 0), counts(), "Pulling from its own id")
            assertEquals(5, methods.pushItems(device.item(), computer, "top", 0, Optional.of(5), Optional.of(1)), "Pushing into another slot of itself")
            assertEquals(listOf(27, 5, 0), counts())

            pocket.tick()
            val saved = PocketModuleContents.of(pocket.stack).get(0)!!.getUpgradeItem().get(DataComponents.CONTAINER)
            assertEquals(32, saved?.nonEmptyItems()?.sumOf { it.count }, "The saved box holds all the dirt")
        }
    }

    /**
     * A pocket computer's target is what its player looks at (#104 P4): `player.inspect()` sees the floor through a
     * water source and a cow as an entity; an equipped tank pumps the water and pours it back as a bucket would, only
     * with the pocket computer in a hand and where the player may build, and pumps nothing with a cow in the way.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Target_pump_pour(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val water = BlockPos(2, 2, 2)
            helper.setBlock(water, Blocks.WATER)
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val eye = helper.absoluteVec(Vec3(2.5, 4.0, 2.5))
            player.moveTo(eye.x, eye.y, eye.z, 0.0f, 90.0f) // straight down
            player.inventory.selected = 0
            player.inventory.setItem(1, ItemStack(ModRegistry.Items.TANK.get()))
            val pocket = Pocket(player)
            PocketAPI(pocket.brain).equipModule(Optional.empty())
            val tank = PocketTankExtras(pocket.device().item(), PocketEquipmentCarrier(pocket.brain))
            val look = PlayerAPI(pocket.brain)

            val floor = look.inspect() ?: throw GameTestAssertException("Nothing in reach")
            assertEquals("block", floor.kind, "A block")
            assertEquals("minecraft:polished_andesite", floor.block?.fields()?.name(), "The floor under the water")
            assertEquals("up", floor.face, "Its top")

            assertEquals(1000, tank.pump(Optional.empty()), "Pumps the source")
            helper.assertBlockPresent(Blocks.AIR, water)
            assertEquals(1000, tank.pour(Optional.empty(), Optional.of("minecraft:water")), "Pours it back")
            helper.assertBlockPresent(Blocks.WATER, water)

            player.inventory.selected = 3
            val notHeld = assertThrows(ScriptException::class.java) { tank.pump(Optional.empty()) }
            assertEquals(PocketAPI.NOT_HELD, notHeld.error.code(), "Not in a hand")
            player.inventory.selected = 0

            player.abilities.mayBuild = false
            val protected = assertThrows(ScriptException::class.java) { tank.pump(Optional.empty()) }
            assertEquals(PocketAPI.PROTECTED, protected.error.code(), "The player may not build")
            player.abilities.mayBuild = true

            helper.setBlock(water, Blocks.AIR)
            val cow = helper.spawnWithNoFreeWill(EntityType.COW, water)
            val target = look.inspect() ?: throw GameTestAssertException("The cow is not seen")
            assertEquals("entity", target.kind, "An entity")
            assertEquals("minecraft:cow", target.entity?.fields()?.name(), "The cow")
            assertEquals(0, tank.pump(Optional.empty()), "Nothing to pump with the cow in the way")
            cow.discard()
        }
    }

    /**
     * `openInventory()` opens an equipped box for the player carrying the pocket computer (P8): not over another
     * screen (EBUSY); items moved in go into the equipped box and are saved with the pocket computer; the pocket
     * computer's slot cannot be clicked, swapped or thrown; the box closes when the pocket computer leaves the inventory.
     * Fake players open no screens, so the test makes the menu through the same checks ([PocketInventoryExtras.menu]).
     */
    @GameTest(template = Structures.DEFAULT)
    fun Open_inventory(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val box = ItemStack(Items.SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT, 32))))
            player.inventory.setItem(1, box)
            player.inventory.setItem(2, ItemStack(Items.DIRT, 10))
            val pocket = Pocket(player)
            PocketAPI(pocket.brain).equipModule(Optional.empty())
            val device = pocket.device()
            val extras = PocketInventoryExtras(device.item(), PocketEquipmentCarrier(pocket.brain))

            player.containerMenu = ChestMenu.threeRows(1, player.inventory)
            val busy = assertThrows(ScriptException::class.java) { extras.menu() }
            assertEquals("EBUSY", busy.error.code(), "Another screen is open")
            player.containerMenu = player.inventoryMenu

            val menu = extras.menu().createMenu(2, player.inventory, player) as PocketInventoryMenu
            player.containerMenu = menu
            // The box's 27 slots, the inventory's 27, then the hotbar.
            val hotbar = 2 * ShulkerBoxBlockEntity.CONTAINER_SIZE
            menu.clicked(hotbar + 2, 0, ClickType.QUICK_MOVE, player)
            assertTrue(player.inventory.getItem(2).isEmpty, "The dirt left the inventory")
            assertEquals(42, device.items()!!.contents().asSequence().sumOf { it.count }, "and went into the equipped box")

            menu.clicked(hotbar, 0, ClickType.PICKUP, player)
            menu.clicked(hotbar, 0, ClickType.THROW, player)
            menu.clicked(0, 0, ClickType.SWAP, player)
            assertTrue(menu.carried.isEmpty, "Nothing picked up")
            assertTrue(PocketComputerItem.isServerComputer(pocket.brain.computer(), player.inventory.getItem(0)), "The pocket computer stays in its slot")
            assertTrue(menu.stillValid(player), "The box stays open")

            pocket.tick()
            val saved = PocketModuleContents.of(pocket.stack).get(0)!!.getUpgradeItem().get(DataComponents.CONTAINER)
            assertEquals(42, saved?.nonEmptyItems()?.sumOf { it.count }, "The pocket computer's item holds the dirt")

            player.inventory.setItem(0, ItemStack.EMPTY)
            assertFalse(menu.stillValid(player), "The box closes when the pocket computer leaves the inventory")
            player.containerMenu = player.inventoryMenu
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

            PocketAPI(pocket.brain).equipModule(Optional.empty())
            pocket.tick()
            val device = pocket.device()
            val pocketEnergy = checkNotNull(PlatformHelper.get().getEnergyStorage(slot)) { "The pocket computer holds energy" }
            assertEquals(2_500, pocketEnergy.receiveEnergy(2_500, false), "A charger charges it")
            assertEquals(2_500L, pocketEnergy.energyStored)
            pocket.tick()
            assertEquals(2_500L, device.energy()!!.energyStored, "The running computer sees the charge")
            assertSame(device, pocket.brain.slot(0).device(), "The device was not replaced")

            assertEquals(1_000, pocketEnergy.extractEnergy(1_000, false), "A charger empties it")
            pocket.tick()
            assertEquals(1_500L, device.energy()!!.energyStored)

            PocketAPI(pocket.brain).unequipModule(0)
            val unequipped = (0 until player.inventory.containerSize).map { player.inventory.getItem(it) }
                .firstOrNull { it.`is`(item("battery")) && playerEnergy(it) == 1_500 }
            assertNotNull(unequipped, "The unequipped battery keeps its charge")
        }
    }

    /**
     * A pocket computer has two module slots, each module's device attached on no side under an id of its own; an
     * upgrade adds a third, and cannot leave while the third is in use. Crafting fills the first free module slot; a
     * battery makes the pocket computer an energy item.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Module_slots(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(1, ItemStack(Items.SHULKER_BOX))
            player.inventory.setItem(2, ItemStack(item("battery")))
            val pocket = Pocket(player)
            val api = PocketAPI(pocket.brain)

            val boxName = api.equipModule(Optional.of(1)).value()!!
            val batteryName = api.equipModule(Optional.empty()).value()!!
            val box = pocket.device(1)
            val battery = pocket.device(0)
            assertEquals("minecraft:shulker_box", box.type)
            assertEquals("cctest:battery", battery.type)
            assertEquals(boxName, pocket.brain.slot(1).deviceId())
            assertNotEquals(boxName, batteryName, "An id each")
            val computer = pocket.brain.computer()
            assertTrue(ComputerSide.entries.all { computer.getPeripheral(it) == null }, "No module is on a side")
            assertEquals(listOf(0, 1), api.modules.map { it.slot() })

            player.inventory.setItem(3, ItemStack(Items.COMPASS))
            val full = assertThrows(ScriptException::class.java) { api.equipModule(Optional.empty()) }
            assertEquals(PocketAPI.NO_SPACE, full.error.code(), "Both module slots are taken")
            assertTrue(pocket.brain.upgrades().set(0, ItemStack(Items.LAPIS_LAZULI)), "cctest:pocket_only adds a module slot")
            assertEquals(3, pocket.brain.moduleSlots())
            assertTrue(api.equipModule(Optional.empty()).value()!!.isNotEmpty(), "The compass goes into the third slot")
            assertFalse(pocket.brain.upgrades().set(0, ItemStack.EMPTY), "The upgrade stays while the third slot is in use")
            assertTrue(api.unequipModule(2).value() == true)
            assertTrue(pocket.brain.upgrades().set(0, ItemStack.EMPTY), "Now it may leave")

            pocket.tick()
            val pocketEnergy = checkNotNull(PlatformHelper.get().getEnergyStorage(PocketSlot(player))) { "The battery makes it an energy item" }
            assertEquals(700, pocketEnergy.receiveEnergy(700, false))
            pocket.tick()
            assertEquals(700L, battery.energy()!!.energyStored, "The battery took it")

            assertTrue(api.unequipModule(batteryName).value() == true, "Unequip the battery by its name")
            assertNull(pocket.brain.slot(0).device())
            assertSame(box, pocket.brain.slot(1).device(), "The other device stays")
            assertTrue(api.unequipModule(1).value() == true, "Unequip the box by its slot")
            assertTrue(api.unequipModule(1).value() == false, "Nothing left")

            // Crafting: the first free module slot, then nothing.
            val recipe = PocketComputerUpgradeRecipe(CraftingBookCategory.MISC)
            val registries = helper.level.registryAccess()
            fun craft(onto: ItemStack, upgrade: ItemStack) = recipe.assemble(CraftingInput.of(1, 2, listOf(upgrade, onto)), registries)
            val once = craft(ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()), ItemStack(Items.SHULKER_BOX))
            val twice = craft(once, ItemStack(Items.COMPASS))
            assertEquals(ModRegistry.PocketUpgradeTypes.EQUIPMENT.get(), PocketModuleContents.of(twice).get(0)?.upgrade()?.type)
            assertEquals(ModRegistry.PocketUpgradeTypes.COMPASS.get(), PocketModuleContents.of(twice).get(1)?.upgrade()?.type)
            assertTrue(craft(twice, ItemStack(ModRegistry.Items.SPEAKER.get())).isEmpty, "Both module slots are taken")
        }
    }

    /**
     * The charger upgrade charges the player's items from the batteries among the modules, by slot or in their hands
     * every tick; without it the calls fail with ERR_NO_CHARGER, without a battery with ERR_NO_ENERGY, and with player
     * access off with EPERM. Removing it switches auto charging off.
     */
    @GameTest(template = Structures.DEFAULT, batch = "pocket_player_access")
    fun Charger(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(2, charged(ItemStack(item("battery")), 10_000))
            player.inventory.setItem(3, ItemStack(item("battery")))
            player.inventory.setItem(Inventory.SLOT_OFFHAND, ItemStack(item("battery")))
            val pocket = Pocket(player)
            val api = PocketAPI(pocket.brain)
            val access = PlayerAPI(pocket.brain)

            val noCharger = assertThrows(ScriptException::class.java) { access.chargeItem(3, Optional.empty()) }
            assertEquals(PlayerAccess.NO_CHARGER, noCharger.error.code(), "No charger upgrade")
            assertTrue(pocket.brain.upgrades().set(0, ItemStack(ModRegistry.Items.POCKET_CHARGER.get())), "The charger is an upgrade")
            val noEnergy = assertThrows(ScriptException::class.java) { access.chargeItem(3, Optional.empty()) }
            assertEquals(PlayerAccess.NO_ENERGY, noEnergy.error.code(), "No battery among the modules")

            assertTrue(api.equipModule(Optional.empty()).value()!!.isNotEmpty(), "The charged battery is a module")
            val battery = pocket.device(0)
            assertEquals(1000, access.chargeItem(3, Optional.of(1000)), "Charge the battery in slot 3")
            assertEquals(400, access.dischargeItem(3, Optional.of(400)), "Take some back")
            assertEquals(0, access.chargeItem(0, Optional.empty()), "Not the pocket computer itself")
            assertEquals(0, access.chargeItem(5, Optional.empty()), "Nothing in an empty slot")
            assertEquals(9_400L, battery.energy()!!.energyStored, "The module battery")

            access.setAutoCharge(true)
            pocket.tick()
            assertEquals(9_400, playerEnergy(player.inventory.getItem(Inventory.SLOT_OFFHAND)), "Auto charging fills the offhand")
            assertEquals(0L, battery.energy()!!.energyStored, "from the module battery")
            assertEquals(600, playerEnergy(player.inventory.getItem(3)), "but not the other slots")

            assertTrue(pocket.brain.upgrades().set(0, ItemStack.EMPTY))
            assertFalse(access.isAutoCharge(), "Removing the charger switches auto charging off")
            assertTrue(pocket.brain.upgrades().set(0, ItemStack(ModRegistry.Items.POCKET_CHARGER.get())))

            helper.overrideConfig(Config::pocketPlayerAccess, PlayerAccessLevel.OFF)
            val denied = assertThrows(ScriptException::class.java) { access.chargeItem(3, Optional.empty()) }
            assertEquals("EPERM", denied.error.code(), "The server does not let it reach into the player")
            assertEquals("EPERM", assertThrows(ScriptException::class.java) { access.setAutoCharge(true) }.error.code())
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

        fun device(slot: Int = 0) = brain.slot(slot).device() as EquipmentPeripheral

        fun tick() = (stack.item as PocketComputerItem).tick(stack, holder, brain)
    }

    private class PocketSlot(val player: ServerPlayer) : PlatformHelper.ItemReference {
        override fun get(): ItemStack = player.inventory.getItem(0)
        override fun set(stack: ItemStack) = player.inventory.setItem(0, stack)
    }

    companion object {
        private val GAME_PROFILE = GameProfile(UUID.fromString("5a4b7ba2-7a8e-4a2c-9b35-36f5ff0e4a10"), "[CC-Polyglot]")

        private fun item(name: String) = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", name))

        private fun charged(stack: ItemStack, energy: Int): ItemStack {
            val reference = PocketStackReference(stack)
            assertEquals(energy, PlatformHelper.get().getEnergyStorage(reference)!!.receiveEnergy(energy, false))
            return reference.stack
        }

        private fun playerEnergy(stack: ItemStack) =
            PlatformHelper.get().getEnergyStorage(PlatformHelper.ItemReference.readOnly(stack))?.energyStored?.toInt() ?: 0
    }
}

private class PocketStackReference(var stack: ItemStack) : PlatformHelper.ItemReference {
    override fun get(): ItemStack = stack
    override fun set(stack: ItemStack) {
        this.stack = stack
    }
}

/** A computer that sees only the given devices, by name. */
private class DeviceAccess(private val devices: Map<String, IPeripheral>) : IComputerAccess {
    override fun getAvailablePeripherals(): Map<String, IPeripheral> = devices
    override fun getAvailablePeripheral(name: String): IPeripheral? = devices[name]
    override fun mount(desiredLocation: String, mount: Mount, driveName: String): String = throw UnsupportedOperationException()
    override fun mountWritable(desiredLocation: String, mount: WritableMount, driveName: String): String = throw UnsupportedOperationException()
    override fun unmount(location: String?) = throw UnsupportedOperationException()
    override fun getID(): Int = 0
    override fun queueEvent(event: String, vararg arguments: Any?) = Unit
    override fun getAttachmentName(): String = "top"
    override fun getMainThreadMonitor(): WorkMonitor = throw UnsupportedOperationException()

    /**
     * A pocket computer's energy is the sum of its batteries: its capability shares a charge out by capacity, and an
     * energy tool does not count.
     *
     * @see [#133](https://github.com/average-web-dev/CC-Polyglot/issues/133)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Battery_sum(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val registries = helper.level.registryAccess()
            fun item(id: String, energy: Int) = ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", id)))
                .also { EnergyDrillItem.energy.set(it, energy) }

            val pocket = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            PocketModuleContents.set(pocket, 0, PocketUpgrades.instance().get(registries, item("battery", 1000)))
            PocketModuleContents.set(pocket, 1, PocketUpgrades.instance().get(registries, item("battery", 3000)))
            val reference = PocketReference(pocket)
            val energy = PlatformHelper.get().getEnergyStorage(reference)!!
            assertEquals(4000, energy.energyStored, "The sum")
            assertEquals(20_000, energy.maxEnergyStored)

            assertEquals(6000, energy.receiveEnergy(6000, false), "Shared by capacity")
            val stored = (0..1).map { EnergyDrillItem.energy.get(PocketModuleContents.of(reference.stack).get(it)!!.getUpgradeItem()) }
            assertEquals(listOf(4000, 6000), stored)

            val drill = PocketUpgrades.instance().get(registries, item("energy_drill", 5000))
            assertNotNull(drill, "An energy drill is pocket equipment")
            PocketModuleContents.set(reference.stack, 1, drill)
            assertEquals(4000, PlatformHelper.get().getEnergyStorage(reference)!!.energyStored, "The drill does not count")
        }
    }
}

private class PocketReference(var stack: ItemStack) : PlatformHelper.ItemReference {
    override fun get() = stack
    override fun set(stack: ItemStack) {
        this.stack = stack
    }
}
