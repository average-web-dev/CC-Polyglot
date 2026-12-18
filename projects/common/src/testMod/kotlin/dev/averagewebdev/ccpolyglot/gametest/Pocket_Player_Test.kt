// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.api.overrideConfig
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenComputerOk
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.network.server.PlayerAttackAirServerMessage
import dev.averagewebdev.ccpolyglot.shared.network.server.PocketActionServerMessage
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PlayerAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerAccess
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerEventHooks
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LeverBlock
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import java.util.Optional
import java.util.UUID

/**
 * The player carrying a pocket computer (#104 P5): reading always, the rest with the player upgrade and the server's
 * `pocket.player_access`.
 */
class Pocket_Player_Test {
    /**
     * The player's items and hands can be read without the upgrade, unless the server turns player access off; the
     * state needs the upgrade, and changes need full access.
     */
    @GameTest(template = Structures.DEFAULT, batch = "pocket_player_gates")
    fun Read_and_gates(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(9, ItemStack(Items.DIRT, 5))
            player.inventory.setItem(38, ItemStack(Items.IRON_CHESTPLATE))
            val pocket = Pocket(player)
            val api = PlayerAPI(pocket.brain)

            assertEquals(setOf(0, 9, 38), api.list().keys, "The pocket computer, the dirt and the chestplate")
            assertEquals(5, api.getItemDetail(9)?.fields()?.count(), "The dirt's details")
            assertNull(api.getItemDetail(10), "An empty slot")
            assertEquals(PlayerAPI.PlayerHands(0, Inventory.SLOT_OFFHAND, 0), api.getHands())

            assertEquals(PlayerAccess.NO_UPGRADE, code { api.getState() }, "The state needs the upgrade")
            assertEquals(PlayerAccess.NO_UPGRADE, code { api.moveItem(9, 10, Optional.empty()) }, "So do changes")

            equipUpgrade(pocket)
            player.igniteForSeconds(5f)
            player.addEffect(MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200))
            val state = api.getState()
            assertTrue(state.onFire, "Burning")
            assertTrue(state.fireTicks > 0, "for a while")
            assertEquals(listOf("minecraft:fire_resistance"), state.effects.map { it.name }, "The effect")
            assertEquals(player.health.toDouble(), state.health, "The health")

            helper.overrideConfig(Config::pocketPlayerAccess, PlayerAccessLevel.READ_ONLY)
            api.getState()
            assertEquals("EPERM", code { api.moveItem(9, 10, Optional.empty()) }, "read_only refuses changes")
            assertEquals("EPERM", code { api.use(Optional.empty(), Optional.empty()) }, "and use")

            // Set directly: a second override would restore read_only, not the original value, after the test.
            Config.pocketPlayerAccess = PlayerAccessLevel.OFF
            assertEquals("EPERM", code { api.list() }, "off refuses reading")
            assertEquals("EPERM", code { api.inspect() }, "and the target")
        }
    }

    /**
     * Items move, swap and drop as a player moves them: armour only where it fits, never armour with Curse of Binding,
     * never the pocket computer itself.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Move_swap_drop(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(9, ItemStack(Items.DIRT, 5))
            player.inventory.setItem(20, ItemStack(Items.IRON_CHESTPLATE))
            player.inventory.setItem(21, ItemStack(Items.IRON_HELMET))
            val pocket = Pocket(player)
            equipUpgrade(pocket)
            val api = PlayerAPI(pocket.brain)

            assertEquals(2, api.moveItem(9, 10, Optional.of(2)).value(), "Two moved")
            assertEquals(3, player.inventory.getItem(9).count)
            assertEquals(2, player.inventory.getItem(10).count)
            assertEquals(2, api.moveItem(10, 9, Optional.empty()).value(), "Merged back")
            assertEquals(0, api.moveItem(9, 20, Optional.empty()).value(), "Not onto another item")

            assertEquals(true, api.swapItems(20, 38).value(), "The chestplate put on")
            assertEquals(Items.IRON_CHESTPLATE, player.inventory.getItem(38).item)
            assertEquals(PlayerAccess.SLOT, code { api.swapItems(21, 38) }, "A helmet is no chestplate")
            assertEquals(PlayerAccess.SLOT, code { api.moveItem(9, 39, Optional.empty()) }, "Dirt is no helmet")
            assertEquals(1, api.moveItem(21, 39, Optional.empty()).value(), "The helmet put on")

            val binding = helper.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.BINDING_CURSE)
            player.inventory.getItem(38).enchant(binding, 1)
            assertEquals(PlayerAccess.SLOT, code { api.moveItem(38, 22, Optional.empty()) }, "Bound to the slot")

            assertEquals("EBUSY", code { api.moveItem(0, 5, Optional.empty()) }, "The pocket computer stays")
            assertEquals("EBUSY", code { api.dropItem(0, Optional.empty()) }, "and is not dropped")

            assertEquals(2, api.dropItem(9, Optional.of(2)).value(), "Two thrown")
            assertEquals(3, player.inventory.getItem(9).count)
        }
    }

    /**
     * The crafting grid from a program (#97 P3): with the player upgrade and the crafting upgrade, items move between
     * the player's slots and the grid, and crafting puts the results into the player's inventory.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Crafting_grid(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            player.inventory.setItem(9, ItemStack(Items.OAK_PLANKS, 5))
            val pocket = Pocket(player, ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            equipUpgrade(pocket)
            val api = PlayerAPI(pocket.brain)

            assertEquals(null, api.grid, "No grid without the crafting upgrade")
            assertEquals(PocketAPI.NO_CRAFTING, code { api.toGrid(9, 1, Optional.empty()) })
            assertTrue(pocket.brain.upgrades().set(1, ItemStack(Items.CRAFTING_TABLE)), "The crafting upgrade was fitted")
            assertEquals(mapOf<Int, Any>(), api.grid, "An empty grid")

            assertEquals(1, api.toGrid(9, 1, Optional.of(1)).value())
            assertEquals(1, api.toGrid(9, 4, Optional.of(1)).value())
            assertEquals(setOf(1, 4), api.grid!!.keys)
            assertEquals("EBUSY", code { api.toGrid(0, 0, Optional.empty()) }, "The pocket computer stays")
            assertEquals(true, api.craft(Optional.empty()).value(), "Planks make sticks")
            assertEquals(4, player.inventory.countItem(Items.STICK), "The sticks in the player's inventory")
            assertTrue(pocket.brain.crafting().grid().isEmpty)

            assertEquals(PocketAPI.NO_RECIPE, code { api.craft(Optional.empty()) }, "No recipe in an empty grid")
            assertEquals(1, api.toGrid(9, 0, Optional.of(1)).value())
            assertEquals(1, api.fromGrid(0, Optional.empty(), Optional.of(20)).value(), "Back into slot 20")
            assertEquals(Items.OAK_PLANKS, player.inventory.getItem(20).item)
            assertEquals(1, api.toGrid(20, 8, Optional.empty()).value())
            assertEquals(1, api.toGrid(9, 8, Optional.of(1)).value(), "Stacked onto the same item")
            assertEquals(2, api.clearGrid().value(), "Everything back")
            assertEquals(0, api.clearGrid().value(), "Nothing left")
        }
    }

    /**
     * Items move into and out of an item container in a slot (a shulker box, like a backpack); its contents are saved
     * in the item.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Containers(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val box = ItemStack(Items.SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT, 10))))
            player.inventory.setItem(3, box)
            player.inventory.setItem(9, ItemStack(Items.STONE, 4))
            val pocket = Pocket(player)
            equipUpgrade(pocket)
            val api = PlayerAPI(pocket.brain)

            assertEquals(10, api.listContainer(3)?.get(0)?.fields()?.count(), "The box's dirt")
            assertNull(api.listContainer(9), "Stone holds no items")

            assertEquals(4, api.pullFromContainer(3, 0, Optional.of(4), Optional.of(12)).value(), "Four taken out")
            assertEquals(4, player.inventory.getItem(12).count)
            assertEquals(4, api.pushToContainer(3, 9, Optional.empty(), Optional.empty()).value(), "The stone put in")
            assertTrue(player.inventory.getItem(9).isEmpty)

            val saved = player.inventory.getItem(3).get(DataComponents.CONTAINER)!!.nonEmptyItems().map { it.item to it.count }
            assertEquals(listOf(Items.DIRT to 6, Items.STONE to 4), saved, "Saved in the box")
            assertEquals(PlayerAccess.SLOT, code { api.pushToContainer(3, 3, Optional.empty(), Optional.empty()) }, "Not into itself")
        }
    }

    /**
     * `use` acts as the player on what they look at, with the item of a slot swapped into the free hand: shears shear
     * a sheep, a bucket from a stack milks a cow, the bare hand pulls a lever. Food is refused, and the pocket
     * computer must be in a hand.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Use(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val below = BlockPos(2, 2, 2)
            val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
            val eye = helper.absoluteVec(Vec3(2.5, 4.0, 2.5))
            player.moveTo(eye.x, eye.y, eye.z, 0.0f, 90.0f) // straight down
            player.inventory.setItem(5, ItemStack(Items.SHEARS))
            player.inventory.setItem(6, ItemStack(Items.BUCKET, 3))
            player.inventory.setItem(7, ItemStack(Items.COOKED_BEEF))
            val pocket = Pocket(player)
            equipUpgrade(pocket)
            val api = PlayerAPI(pocket.brain)

            val sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, below)
            assertEquals(true, api.use(Optional.of(5), Optional.empty()).value(), "Sheared")
            assertTrue(sheep.isSheared, "The sheep is shorn")
            assertEquals(Items.SHEARS, player.inventory.getItem(5).item, "The shears are back")
            assertEquals(1, player.inventory.getItem(5).damageValue, "and worn")
            assertTrue(player.offhandItem.isEmpty, "The hand is empty again")
            sheep.discard()

            val cow = helper.spawnWithNoFreeWill(EntityType.COW, below)
            assertEquals(true, api.use(Optional.of(6), Optional.empty()).value(), "Milked")
            assertEquals(2, player.inventory.getItem(6).count, "One bucket used")
            assertTrue(player.inventory.contains(ItemStack(Items.MILK_BUCKET)), "The milk is in the inventory")
            assertTrue(player.offhandItem.isEmpty, "not in the hand")

            assertEquals(PlayerAccess.CANNOT_USE, code { api.use(Optional.of(7), Optional.empty()) }, "Food is eaten over time")
            assertEquals(Items.COOKED_BEEF, player.inventory.getItem(7).item, "The beef stays")
            cow.discard()

            helper.setBlock(below, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR))
            assertEquals(true, api.use(Optional.empty(), Optional.empty()).value(), "The lever pulled by hand")
            assertTrue(helper.getBlockState(below).getValue(LeverBlock.POWERED), "and on")

            player.inventory.selected = 3
            assertEquals(PocketAPI.NOT_HELD, code { api.use(Optional.empty(), Optional.empty()) }, "Not in a hand")
            assertTrue(helper.getBlockState(below).getValue(LeverBlock.POWERED), "The lever stays on")
        }
    }

    /**
     * The player events (#104 P6), read by `pocket_player_test.events.ts`: a click on a block (once, though the item is
     * then used too), a click into the air (not while a block is under the crosshair), inventory changes (one event per
     * tick), burning, an effect, damage; nothing while a program uses an item as the player.
     */
    @GameTest(template = Structures.DEFAULT, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Events(helper: GameTestHelper) = helper.sequence {
        val label = "pocket_player_test.events"
        val player = PlatformHelper.get().createFakePlayer(helper.level, GAME_PROFILE)
        val below = BlockPos(2, 2, 2)
        val eye = helper.absoluteVec(Vec3(2.5, 4.0, 2.5))
        lateinit var computer: PocketServerComputer
        thenExecute {
            helper.setBlock(below, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR))
            player.moveTo(eye.x, eye.y, eye.z, 0.0f, 90.0f) // straight down, at the lever
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(label))
            stack.set(ModRegistry.DataComponents.ON.get(), true)
            // Computer 0 holds the test programs.
            stack.set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId(0))
            player.inventory.setItem(0, stack)
            player.inventory.selected = 1 // an empty main hand
            helper.onEachTick { player.inventory.tick() }
        }
        thenWaitUntil {
            val instance = player.inventory.getItem(0).get(ModRegistry.DataComponents.COMPUTER.get())
                ?: throw GameTestAssertException("The pocket computer has not started yet")
            computer = instance.get(ServerContext.get(helper.level.server).registry()) as PocketServerComputer
            if (computer.actions().active(2) == null) throw GameTestAssertException("The program is not listening yet")
        }
        thenExecute {
            // Before the upgrade, nothing is reported.
            PlayerEventHooks.onUseItem(player, InteractionHand.MAIN_HAND)
            assertTrue(computer.brain.upgrades().set(0, ItemStack(Items.ARMOR_STAND)), "The player upgrade")
        }
        thenIdle(2)
        thenExecute {
            val hit = BlockHitResult(helper.absoluteVec(Vec3(2.5, 2.1, 2.5)), Direction.UP, helper.absolutePos(below), false)
            player.gameMode.useItemOn(player, helper.level, player.mainHandItem, InteractionHand.MAIN_HAND, hit)
            player.gameMode.useItem(player, helper.level, player.mainHandItem, InteractionHand.MAIN_HAND)
            assertTrue(helper.getBlockState(below).getValue(LeverBlock.POWERED), "The lever is on")
            PlayerAttackAirServerMessage().handle { player } // the lever is under the crosshair: no click into the air
        }
        thenIdle(2)
        thenExecute {
            // Straight up, into the air: through the test's barrier ceiling above the structure.
            for (y in 5..10) helper.setBlock(BlockPos(2, y, 2), Blocks.AIR)
            player.xRot = -90.0f
            val crosshair = PocketTarget.crosshair(player)
            assertEquals(HitResult.Type.MISS, crosshair.type, "Nothing above, but ${crosshair.location}")
            PlayerAttackAirServerMessage().handle { player }
            PlayerAttackAirServerMessage().handle { player }
        }
        thenIdle(2)
        thenExecute { player.inventory.setItem(5, ItemStack(Items.DIRT)) }
        thenIdle(2)
        thenExecute {
            player.inventory.setItem(6, ItemStack(Items.DIRT))
            player.inventory.setItem(7, ItemStack(Items.STONE))
        }
        thenIdle(2)
        thenExecute { player.igniteForSeconds(5f) }
        thenIdle(2)
        thenExecute { player.clearFire() }
        thenIdle(2)
        thenExecute { player.addEffect(MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200)) }
        thenIdle(2)
        thenExecute { player.removeEffect(MobEffects.MOVEMENT_SPEED) }
        thenIdle(2)
        thenExecute {
            // A fake player takes no damage: what the loaders' hooks pass on.
            PlayerEventHooks.onDamage(player, helper.level.damageSources().generic(), 2f)

            // A program's own use is not reported: the pocket computer in the main hand pulls the lever back.
            player.xRot = 90.0f
            player.inventory.selected = 0
            assertEquals(true, PlayerAPI(computer.brain).use(Optional.empty(), Optional.empty()).value(), "Used")
            assertTrue(!helper.getBlockState(below).getValue(LeverBlock.POWERED), "The lever is off again")
        }
        thenIdle(2)
        thenExecute { PocketActionServerMessage(2).handle { player } }
        thenComputerOk()
    }

    private class Pocket(val player: ServerPlayer, item: Item = ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()) {
        val holder: PocketHolder
        val brain: PocketBrain

        init {
            val stack = ItemStack(item)
            player.inventory.selected = 0
            player.inventory.setItem(0, stack)
            holder = PocketHolder.PlayerHolder(player, 0)
            brain = (stack.item as PocketComputerItem).getOrCreateBrain(holder, stack)
        }
    }

    companion object {
        private val GAME_PROFILE = GameProfile(UUID.fromString("b8f8a3f4-1f62-4a55-8a6a-2f4f43c0d1e7"), "[CC-Polyglot]")

        /** Fit the player upgrade (an armour stand) into the pocket computer's upgrade slot. */
        private fun equipUpgrade(pocket: Pocket) {
            assertTrue(pocket.brain.upgrades().set(0, ItemStack(Items.ARMOR_STAND)), "The upgrade was fitted")
        }

        private fun code(action: () -> Any?): String? =
            assertThrows(ScriptException::class.java) { action() }.error.code()
    }
}
