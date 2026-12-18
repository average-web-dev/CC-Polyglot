// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.client.pocket.PocketModuleIcons
import dev.averagewebdev.ccpolyglot.gametest.api.ClientGameTest
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.positionAt
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnClient
import dev.averagewebdev.ccpolyglot.gametest.api.thenScreenshot
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily
import dev.averagewebdev.ccpolyglot.shared.integration.UpgradeRecipeGenerator
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlock
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents
import dev.averagewebdev.ccpolyglot.shared.pocket.inventory.PocketComputerMenu
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.pocket.recipes.PocketComputerUpgradeRecipe
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.InteractionHand
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.SmithingRecipe
import net.minecraft.world.item.crafting.SmithingRecipeInput
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LecternBlock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.UUID

/** A pocket computer's upgrade slots from the player's side: its screen's page and crafting (#97 P4). */
class Pocket_Upgrade_Test {
    /**
     * The pocket computer's "Modules & Upgrades" page: its slots and the player's inventory are there only while the
     * page is shown; shift-clicking fills the upgrade and module slots first; an upgrade whose module slots hold modules
     * cannot be taken; the pocket computer's own slot is locked.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Modules_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            player.inventory.setItem(0, stack)
            val brain = (stack.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), stack)
            val menu = PocketComputerMenu.ofBrain(0, player.inventory, { true }, brain, 0)
            // Player inventory slot 9 + n is the menu's slot n, hotbar slot n the menu's slot 27 + n.
            player.inventory.setItem(9, ItemStack(Items.LAPIS_LAZULI, 2))
            player.inventory.setItem(10, ItemStack(Items.COMPASS))
            player.inventory.setItem(11, ItemStack(Items.STONE))
            val upgrade = menu.getSlot(PocketComputerMenu.UPGRADE_SLOTS)
            val module = menu.getSlot(PocketComputerMenu.MODULE_SLOTS)

            assertFalse(upgrade.isActive, "Hidden on the terminal page")
            assertFalse(menu.getSlot(0).isActive, "and so is the player's inventory")
            menu.clicked(0, 0, ClickType.QUICK_MOVE, player)
            assertEquals(2, player.inventory.getItem(9).count, "A hidden slot cannot be clicked")

            assertTrue(menu.clickMenuButton(player, PocketComputerMenu.PAGE_MODULES))
            assertTrue(upgrade.isActive)
            assertEquals(1, menu.upgradeSlots, "A normal pocket computer has one upgrade slot")
            assertEquals(2, menu.moduleSlots)
            assertFalse(menu.getSlot(PocketComputerMenu.UPGRADE_SLOTS + 1).isActive)
            assertFalse(upgrade.mayPlace(ItemStack(Items.STONE)), "Stone is no upgrade")
            assertFalse(module.mayPlace(ItemStack(Items.STONE)), "nor a module")
            assertFalse(module.mayPlace(ItemStack(Items.LAPIS_LAZULI)), "An upgrade is no module")

            menu.clicked(0, 0, ClickType.QUICK_MOVE, player)
            assertEquals(Items.LAPIS_LAZULI, brain.upgrades().get(0).item, "One lapis into the upgrade slot")
            assertEquals(1, player.inventory.countItem(Items.LAPIS_LAZULI), "the other stays with the player")
            assertEquals(3, menu.moduleSlots, "cctest:pocket_only adds a module slot")

            menu.clicked(1, 0, ClickType.QUICK_MOVE, player)
            assertEquals(Items.COMPASS, brain.slot(0).upgrade?.upgradeItem?.item, "The compass into the first module slot")
            assertNotNull(brain.slot(0).deviceId(), "with its device")
            menu.clicked(2, 0, ClickType.QUICK_MOVE, player)
            assertNull(brain.slot(1).upgrade, "Stone is no module")

            menu.clicked(PocketComputerMenu.MODULE_SLOTS, 0, ClickType.QUICK_MOVE, player)
            assertNull(brain.slot(0).upgrade, "Shift-clicking a module takes it out")
            assertEquals(1, player.inventory.countItem(Items.COMPASS))

            brain.slot(2).setUpgrade(PocketUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.COMPASS)))
            assertFalse(upgrade.mayPickup(player), "The lapis's module slot holds a module")
            menu.clicked(PocketComputerMenu.UPGRADE_SLOTS, 0, ClickType.QUICK_MOVE, player)
            assertEquals(Items.LAPIS_LAZULI, brain.upgrades().get(0).item)

            // The pocket computer's own slot, hotbar slot 0: neither picked up nor swapped away.
            menu.clicked(27, 0, ClickType.PICKUP, player)
            assertTrue(menu.carried.isEmpty, "The pocket computer stays in its slot")
            menu.clicked(2, 0, ClickType.SWAP, player)
            assertTrue(player.inventory.getItem(0).item is PocketComputerItem, "and is not swapped with the hovered slot")

            assertTrue(menu.clickMenuButton(player, PocketComputerMenu.PAGE_TERMINAL))
            menu.clicked(PocketComputerMenu.MODULE_SLOTS + 2, 0, ClickType.QUICK_MOVE, player)
            assertNotNull(brain.slot(2).upgrade, "A hidden slot cannot be clicked")
        }
    }

    /**
     * Crafting an upgrade onto a pocket computer puts it into the first free upgrade slot (a module goes into a module
     * slot instead); the recipe mods show both ways.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Upgrade_crafting(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val registries = helper.level.registryAccess()
            val recipe = PocketComputerUpgradeRecipe(CraftingBookCategory.MISC)
            fun craft(onto: ItemStack, part: ItemStack) = recipe.assemble(CraftingInput.of(1, 2, listOf(part, onto)), registries)
            fun upgrades(stack: ItemStack) =
                stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY).nonEmptyItems().map { it.item }

            val charger = ItemStack(ModRegistry.Items.POCKET_CHARGER.get())
            val normal = craft(ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()), charger)
            assertEquals(listOf(ModRegistry.Items.POCKET_CHARGER.get()), upgrades(normal), "The charger into the upgrade slot")
            assertTrue(PocketModuleContents.of(normal).modules().isEmpty(), "not a module slot")
            assertTrue(craft(normal, ItemStack(Items.ARMOR_STAND)).isEmpty, "A normal pocket computer has one upgrade slot")

            val advanced = craft(craft(ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get()), charger), ItemStack(Items.ARMOR_STAND))
            assertEquals(listOf(ModRegistry.Items.POCKET_CHARGER.get(), Items.ARMOR_STAND), upgrades(advanced), "An advanced one has four")
            assertTrue(craft(advanced, ItemStack(Items.DIRT)).isEmpty, "Dirt is neither")

            val generator = UpgradeRecipeGenerator({ it }, registries)
            assertTrue(generator.isUpgrade(charger), "The recipe mods know the charger")
            val usages = generator.findRecipesWithInput(charger).map { it.getResultItem(registries) }
            assertEquals(3, usages.size, "A normal, an advanced and a netherite pocket computer with the charger")
            assertTrue(usages.all { upgrades(it) == listOf(ModRegistry.Items.POCKET_CHARGER.get()) })
            val ways = generator.findRecipesWithOutput(advanced)
            assertEquals(1, ways.size, "The armour stand was crafted on last")
            assertEquals(listOf(ModRegistry.Items.POCKET_CHARGER.get()), upgrades(ways.single().ingredients[1].items.single()))
        }
    }

    /**
     * The pocket computer's screen draws both pages: opened on the terminal, switched to "Modules & Upgrades" and back
     * by its tabs, with the server told each time. Takes a screenshot of the modules page.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Modules_page_renders(helper: GameTestHelper) = helper.sequence {
        fun serverPage() = (helper.level.randomPlayer!!.containerMenu as PocketComputerMenu).page

        thenExecute {
            val player = helper.level.randomPlayer!!
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            PocketModuleContents.set(stack, 0, PocketUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.COMPASS)))
            stack.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(ModRegistry.Items.POCKET_CHARGER.get()))))
            player.inventory.selected = 0
            player.inventory.setItem(0, stack)
            player.inventory.setItem(9, ItemStack(Items.ARMOR_STAND))
            stack.use(helper.level, player, InteractionHand.MAIN_HAND)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.POCKET_COMPUTER.get())
            assertEquals(PocketComputerMenu.PAGE_TERMINAL, menu.page, "The screen opens on the terminal")
            // Client classes only inside the client tasks: this class is loaded on the dedicated server too.
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Modules & Upgrades" }.onPress()
            assertEquals(PocketComputerMenu.PAGE_MODULES, menu.page)
        }
        thenIdle(5)
        thenExecute { assertEquals(PocketComputerMenu.PAGE_MODULES, serverPage(), "The server knows the page") }
        thenScreenshot(showGui = true)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.POCKET_COMPUTER.get())
            assertEquals(4, menu.upgradeSlots, "An advanced pocket computer has four upgrade slots")
            assertEquals(2, menu.moduleSlots)
            assertEquals(Items.COMPASS, menu.getSlot(PocketComputerMenu.MODULE_SLOTS).item.item, "The compass is shown")
            assertEquals(ModRegistry.Items.POCKET_CHARGER.get(), menu.getSlot(PocketComputerMenu.UPGRADE_SLOTS).item.item, "and the charger")
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Terminal" }.onPress()
        }
        thenIdle(5)
        thenExecute { assertEquals(PocketComputerMenu.PAGE_TERMINAL, serverPage()) }
        thenOnClient { minecraft.screen?.onClose() }
    }

    /**
     * A pocket computer's modules as icons in its bottom bar, left of the light (#97 P6): held in both hands, then on a
     * lectern.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Module_icons(helper: GameTestHelper) = helper.sequence {
        val lecternPos = BlockPos(2, 2, 2)
        lateinit var stack: ItemStack
        thenExecute {
            val registries = helper.level.registryAccess()
            stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            PocketModuleContents.set(stack, 0, PocketUpgrades.instance().get(registries, ItemStack(Items.COMPASS)))
            PocketModuleContents.set(stack, 1, PocketUpgrades.instance().get(registries, ItemStack(ModRegistry.Items.SPEAKER.get())))

            // Looking down with the offhand empty, the pocket computer is held in both hands.
            helper.positionAt(BlockPos(2, 2, 0), xRot = 90.0f)
            val player = helper.level.randomPlayer!!
            player.inventory.selected = 0
            player.inventory.setItem(0, stack.copy())
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY)
        }
        thenIdle(5)
        thenOnClient {
            val held = minecraft.player!!.mainHandItem
            assertEquals(
                listOf(Items.COMPASS, ModRegistry.Items.SPEAKER.get()), PocketModuleIcons.items(held).map { it.item },
                "The client draws both modules, in slot order",
            )
            // The other tests' chat lines would cover the bottom bar.
            minecraft.gui.chat.clearMessages(false)
        }
        thenScreenshot(showGui = true)
        thenExecute {
            helper.level.randomPlayer!!.inventory.setItem(0, ItemStack.EMPTY)
            helper.setBlock(lecternPos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH))
            CustomLecternBlock.tryPlaceItem(
                helper.makeMockPlayer(GameType.SURVIVAL), helper.level, helper.absolutePos(lecternPos), helper.getBlockState(lecternPos), stack,
            )
            helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 45.0f)
        }
        thenIdle(5)
        thenScreenshot("lectern")
    }

    /** The netherite pocket computer (#97 P3): eight upgrade slots, two module slots, fire resistant. */
    @GameTest(template = Structures.DEFAULT)
    fun Netherite_slots(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get())
            player.inventory.setItem(0, stack)
            val brain = (stack.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), stack)
            assertEquals(CarrierTier.NETHERITE, brain.tier())
            assertEquals(ComputerFamily.ADVANCED, brain.computer().family, "The family stays advanced")

            val menu = PocketComputerMenu.ofBrain(0, player.inventory, { true }, brain, 0)
            assertTrue(menu.clickMenuButton(player, PocketComputerMenu.PAGE_MODULES))
            assertEquals(CarrierTier.NETHERITE, menu.tier)
            assertEquals(8, menu.upgradeSlots, "A netherite pocket computer has eight upgrade slots")
            assertEquals(2, menu.moduleSlots)
            assertTrue(menu.getSlot(PocketComputerMenu.UPGRADE_SLOTS + 7).isActive)
            assertTrue(stack.has(DataComponents.FIRE_RESISTANT), "It is fire resistant")
        }
    }

    /**
     * Smithing an advanced pocket computer into a netherite one keeps every component. Its running computer is
     * replaced by one with the netherite tier, with the same id.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Netherite_smithing(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val base = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            base.set(DataComponents.CUSTOM_NAME, Component.literal("Scout"))
            base.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(ModRegistry.Items.POCKET_CHARGER.get()))))
            player.inventory.setItem(0, base)
            val old = (base.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), base)
            assertEquals(CarrierTier.ADVANCED, old.tier())

            val recipe = helper.level.recipeManager
                .byKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "pocket_computer_netherite_smithing"))
                .orElseThrow().value as SmithingRecipe
            val input = SmithingRecipeInput(ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), base, ItemStack(Items.NETHERITE_INGOT))
            assertTrue(recipe.matches(input, helper.level), "An advanced pocket computer can be smithed")
            val result = recipe.assemble(input, helper.level.registryAccess())
            assertEquals(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get(), result.item)
            assertEquals(base.componentsPatch, result.componentsPatch, "Every component comes along")

            result.onCraftedBy(helper.level, player, 1)
            assertFalse(result.has(ModRegistry.DataComponents.COMPUTER.get()), "The advanced computer is dropped")
            player.inventory.setItem(0, result)
            val brain = (result.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), result)
            assertEquals(CarrierTier.NETHERITE, brain.tier())
            assertEquals(old.computer().id, brain.computer().id, "with the same id")
            assertEquals(8, brain.upgrades().size())
            assertEquals(ModRegistry.Items.POCKET_CHARGER.get(), brain.upgrades().get(0).item, "and the upgrades")

            val normal = SmithingRecipeInput(
                ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()), ItemStack(Items.NETHERITE_INGOT),
            )
            assertFalse(recipe.matches(normal, helper.level), "A normal pocket computer cannot")
        }
    }

    /** The netherite pocket computer's screen (its frame, tabs and panel) and its look on a lectern. */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Netherite_renders(helper: GameTestHelper) = helper.sequence {
        val lecternPos = BlockPos(2, 2, 2)
        thenExecute {
            val player = helper.level.randomPlayer!!
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get())
            stack.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(ModRegistry.Items.POCKET_CHARGER.get()))))
            player.inventory.selected = 0
            player.inventory.setItem(0, stack)
            stack.use(helper.level, player, InteractionHand.MAIN_HAND)
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.POCKET_COMPUTER.get())
            assertEquals(CarrierTier.NETHERITE, menu.tier, "The client knows the tier")
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Modules & Upgrades" }.onPress()
        }
        thenIdle(5)
        thenOnClient { assertEquals(8, getOpenMenu(ModRegistry.Menus.POCKET_COMPUTER.get()).upgradeSlots) }
        thenScreenshot("screen", showGui = true)
        thenOnClient { minecraft.screen?.onClose() }
        thenExecute {
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get())
            helper.level.randomPlayer!!.inventory.setItem(0, ItemStack.EMPTY)
            helper.setBlock(lecternPos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH))
            CustomLecternBlock.tryPlaceItem(
                helper.makeMockPlayer(GameType.SURVIVAL), helper.level, helper.absolutePos(lecternPos), helper.getBlockState(lecternPos), stack,
            )
            helper.positionAt(BlockPos(2, 2, 0), yRot = 0.0f, xRot = 45.0f)
        }
        thenIdle(5)
        thenScreenshot("lectern")
    }

    /**
     * The crafting upgrade on a pocket computer (#97 P3): its crafting page shows the grid, a result slot and the
     * player's inventory; shift-click moves ingredients into the grid and crafts from the result into the inventory.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            player.inventory.setItem(0, stack)
            val brain = (stack.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), stack)
            val menu = PocketComputerMenu.ofBrain(0, player.inventory, { true }, brain, 0)
            val grid = menu.getSlot(PocketComputerMenu.GRID_SLOTS)
            val result = menu.getSlot(PocketComputerMenu.RESULT_SLOT)

            assertTrue(menu.clickMenuButton(player, PocketComputerMenu.PAGE_CRAFTING))
            assertFalse(grid.isActive, "No grid without the upgrade")
            assertFalse(menu.getSlot(0).isActive, "nor the player's inventory")
            assertTrue(brain.upgrades().set(0, ItemStack(Items.CRAFTING_TABLE)), "The crafting table is a pocket upgrade")
            assertTrue(menu.hasCrafting())
            assertTrue(grid.isActive && result.isActive && menu.getSlot(0).isActive)

            // Player inventory slot 9 + n is the menu's slot n.
            player.inventory.setItem(9, ItemStack(Items.OAK_LOG, 3))
            menu.quickMoveStack(player, 0)
            assertEquals(3, brain.crafting().grid().getItem(0).count, "The logs into the grid's first slot")
            assertEquals(Items.OAK_PLANKS, result.item.item, "Logs make planks")

            menu.clicked(PocketComputerMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player)
            assertEquals(12, player.inventory.countItem(Items.OAK_PLANKS), "Shift-clicking the result crafts until the logs run out")
            assertTrue(brain.crafting().grid().isEmpty)
            assertTrue(result.item.isEmpty, "No logs, no result")

            assertTrue(menu.clickMenuButton(player, PocketComputerMenu.PAGE_TERMINAL))
            assertFalse(grid.isActive, "Hidden on the terminal page")
            menu.removed(player)
        }
    }

    /**
     * What the grid holds stays: in the item when the computer writes it back, and the upgrade cannot be taken out
     * while the grid is not empty.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_grid_stays(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            stack.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(Items.CRAFTING_TABLE))))
            player.inventory.setItem(0, stack)
            val brain = (stack.item as PocketComputerItem).getOrCreateBrain(PocketHolder.PlayerHolder(player, 0), stack)
            assertTrue(brain.crafting().present())

            brain.crafting().grid().setItem(4, ItemStack(Items.DIAMOND))
            assertFalse(brain.upgrades().keepsContents(0, ItemStack.EMPTY), "The upgrade stays while the grid holds items")
            assertTrue(brain.updateItem(stack))
            assertEquals(Items.DIAMOND, stack.get(ModRegistry.DataComponents.POCKET_CRAFTING.get())!!.nonEmptyItems().single().item, "The item keeps the grid")

            brain.crafting().grid().removeItemNoUpdate(4)
            assertTrue(brain.upgrades().keepsContents(0, ItemStack.EMPTY), "An empty grid lets it go")
        }
    }

    /** The pocket computer's crafting page, with planks in the grid and sticks as the result. */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Crafting_page_renders(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = helper.level.randomPlayer!!
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            stack.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(listOf(ItemStack(Items.CRAFTING_TABLE))))
            stack.set(
                ModRegistry.DataComponents.POCKET_CRAFTING.get(),
                ItemContainerContents.fromItems(listOf(ItemStack.EMPTY, ItemStack(Items.OAK_PLANKS, 2), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.OAK_PLANKS, 2))),
            )
            player.inventory.selected = 0
            player.inventory.setItem(0, stack)
            stack.use(helper.level, player, InteractionHand.MAIN_HAND)
        }
        thenIdle(5)
        thenOnClient {
            minecraft.screen!!.children().filterIsInstance<AbstractButton>().single { it.message.string == "Crafting" }.onPress()
        }
        thenIdle(5)
        thenOnClient {
            val menu = getOpenMenu(ModRegistry.Menus.POCKET_COMPUTER.get())
            assertEquals(PocketComputerMenu.PAGE_CRAFTING, menu.page)
            assertEquals(Items.STICK, menu.getSlot(PocketComputerMenu.RESULT_SLOT).item.item, "Planks make sticks")
        }
        thenScreenshot(showGui = true)
        thenOnClient { minecraft.screen?.onClose() }
    }

    companion object {
        private val GAME_PROFILE = GameProfile(UUID.fromString("0f6b1c7e-3d2a-4f5b-9a8c-6e1d2b3c4a5f"), "[CC-Polyglot]")
    }
}
