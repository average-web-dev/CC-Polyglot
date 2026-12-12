// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.mojang.authlib.GameProfile
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData
import dev.averagewebdev.ccpolyglot.client.pocket.ClientPocketComputers
import dev.averagewebdev.ccpolyglot.core.apis.tty.ScreenAPI
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades
import dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestHelperAccessor
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerState
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlock
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlockEntity
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import dev.averagewebdev.ccpolyglot.test.core.computer.getApi
import dev.averagewebdev.ccpolyglot.test.shared.ItemStackMatcher.isStack
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.GameTestSequence
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LecternBlock
import org.hamcrest.MatcherAssert.assertThat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import java.util.*
import kotlin.random.Random

class Pocket_Computer_Test {
    /**
     * Ticking a pocket computer in the inventory turns it on, with its upgrade's peripheral on the back: the peripheral
     * is made once the instance id is on the stack.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Turns_on_in_inventory(context: GameTestHelper) = context.sequence {
        val player = PlatformHelper.get().createFakePlayer(context.level, GAME_PROFILE)
        val upgrade = UpgradeData.ofDefault(
            context.level.registryAccess().lookupOrThrow(IPocketUpgrade.REGISTRY)
                .get(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "wireless_modem_normal")).orElseThrow(),
        )

        thenExecute {
            val stack = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            stack.set(ModRegistry.DataComponents.BACK_POCKET_UPGRADE.get(), upgrade)
            stack.set(ModRegistry.DataComponents.ON.get(), true)
            player.setItemInHand(InteractionHand.MAIN_HAND, stack)
        }
        thenWaitUntil {
            player.inventory.tick()

            val stack = player.getItemInHand(InteractionHand.MAIN_HAND)
            val instance = checkNotNull(stack.get(ModRegistry.DataComponents.COMPUTER.get())) { "Pocket computer should have an instance" }

            val computer = instance.get(ServerContext.get(context.level.server).registry()) as PocketServerComputer
            val actual = checkNotNull(computer.brain.getUpgrade(PocketSide.BACK)) { "Upgrade should be set" }
            assertEquals(upgrade.holder(), actual.holder(), "Upgrade should be set")
            // The modem stores its device id in the upgrade's data, which needs a valid holder.
            context.assertFalse(actual.data().isEmpty, "The modem stored its device id")
            assertNotNull(computer.getPeripheral(ComputerSide.BACK), "The upgrade's peripheral is on the back")
            context.assertTrue(computer.isOn, "Pocket computer should be on")
        }
    }

    /**
     * Checks pocket computer state is synced to the holding player.
     */
    @GameTest(template = Structures.DEFAULT, tag = TestTags.CLIENT)
    fun Sync_state(context: GameTestHelper) = context.sequence {
        // We use a unique label for each test run as computers from previous runs may not have been disposed yet.
        val unique = java.lang.Long.toHexString(Random.nextLong())

        // Give the player a pocket computer.
        thenExecute {
            context.positionAt(BlockPos(2, 1, 2))
            context.givePocketComputer(unique)
        }
        // Write some text to the computer.
        thenOnComputer(unique) { getApi<ScreenAPI>().terminal.write("Hello, world!") }
        // And ensure its synced to the client.
        thenIdle(4)
        thenOnClient {
            val pocketComputer = ClientPocketComputers.get(minecraft.player!!.mainHandItem)!!
            assertEquals(ComputerState.ON, pocketComputer.state)

            val term = pocketComputer.terminal!!
            assertEquals("Hello, world!", term.getLine(0).toString().trim(), "Terminal contents is synced")
        }
        // Update the terminal contents again.
        thenOnComputer(unique) {
            val term = getApi<ScreenAPI>().terminal
            term.setCursorPos(1, 1)
            term.cursorBlink = true
            term.write("Updated text :)")
        }
        // And ensure the new computer state and terminal are sent.
        thenIdle(4)
        thenOnClient {
            val pocketComputer = ClientPocketComputers.get(minecraft.player!!.mainHandItem)!!
            assertEquals(ComputerState.BLINKING, pocketComputer.state)

            val term = pocketComputer.terminal!!
            assertEquals("Updated text :)", term.getLine(0).toString().trim(), "Terminal contents is synced")
        }
    }

    /**
     * Checks pocket computers are rendered when being held like a map.
     */
    @GameTest(template = Structures.DEFAULT, tag = TestTags.CLIENT)
    fun Renders_map_view(context: GameTestHelper) = context.sequence {
        // We use a unique label for each test run as computers from previous runs may not have been disposed yet.
        val unique = java.lang.Long.toHexString(Random.nextLong())

        // Give the player a pocket computer.
        thenExecute {
            context.positionAt(BlockPos(2, 1, 2), xRot = 90.0f)
            context.givePocketComputer(unique)
        }
        thenOnComputer(unique) {
            val terminal = getApi<ScreenAPI>().terminal
            terminal.write("Hello, world!")
            terminal.setCursorPos(1, 2)
            terminal.textColour = 2
            terminal.backgroundColour = 3
            terminal.write("Some coloured text")
        }
        thenIdle(4)
        thenScreenshot(showGui = true)
    }

    /**
     * Give the current player a pocket computer, suitable to be controlled by [GameTestSequence.thenOnComputer].
     */
    private fun GameTestHelper.givePocketComputer(name: String? = null) {
        val player = level.randomPlayer!!
        player.inventory.clearContent()

        val label = (this as GameTestHelperAccessor).testInfo.getComputerLabel(name)

        val item = ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
        item.set(DataComponents.CUSTOM_NAME, Component.literal(label))
        item.set(ModRegistry.DataComponents.ON.get(), true)
        player.inventory.setItem(0, item)
    }

    /**
     * A pocket computer on a lectern faces the way someone reading it looks, but only knows it with a compass or a
     * wireless modem on its back; the compass then points horizontally towards the world spawn.
     *
     * @see [#93](https://github.com/average-web-dev/CC-Polyglot/issues/93)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Facing_on_lectern(helper: GameTestHelper) = helper.sequence {
        val pos = BlockPos(2, 1, 2)
        thenExecute {
            helper.setBlock(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH))
            CustomLecternBlock.tryPlaceItem(
                helper.makeMockPlayer(GameType.SURVIVAL), helper.level, helper.absolutePos(pos), helper.getBlockState(pos),
                ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()),
            )
        }
        thenIdle(2)
        thenExecute {
            val lectern = helper.getBlockEntity(pos, CustomLecternBlockEntity::class.java)
            val brain = (lectern.item.item as PocketComputerItem).getBrain(PocketHolder.LecternHolder(lectern), lectern.item)!!
            val pocket = PocketAPI(brain)

            val error = assertThrows(ScriptException::class.java) { pocket.facing }
            assertEquals(CompassPeripheral.ERR_NO_COMPASS, error.error.code(), "Error code")

            val compass = UpgradeData.ofDefault(
                helper.level.registryAccess().lookupOrThrow(IPocketUpgrade.REGISTRY)
                    .get(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "compass")).orElseThrow(),
            )
            brain.setUpgrade(PocketSide.BACK, compass)
            // The lectern faces south, so its reader looks north.
            assertEquals(PocketAPI.PocketFacing(0.0, 0.0, -1.0, -180.0, 0.0), pocket.facing)

            // TODO(26.1): pockets have a back and a bottom upgrade now; the brain is no IPocketAccess, so the compass's
            //  peripheral is taken from the back of the computer.
            val target = checkNotNull((brain.computer().getPeripheral(ComputerSide.BACK) as CompassPeripheral).compassTarget) {
                "A compass points at the world spawn"
            }
            assertEquals(0.0, target.y, "A compass points horizontally")
            assertEquals(1.0, Math.hypot(target.x, target.z), 1e-9, "The direction has length 1")
        }
    }

    /**
     * Loads a structure created on an older version of the game, and checks that data fixers have been applied.
     */
    @GameTest
    fun Data_fixers(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val upgrade = helper.level.registryAccess().lookupOrThrow(IPocketUpgrade.REGISTRY)
                .get(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "wireless_modem_normal"))
                .orElseThrow()

            helper.assertContainerExactly(
                BlockPos(2, 1, 2),
                listOf(
                    ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get()).also {
                        DataComponentUtil.setCustomName(it, "Test")
                        it.applyComponents(
                            DataComponentPatch.builder()
                                .set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId.Computer(123))
                                .set(ModRegistry.DataComponents.BACK_POCKET_UPGRADE.get(), UpgradeData.ofDefault(upgrade))
                                .build(),
                        )
                    },
                ),
            )
        }
    }

    /**
     * Test that turtles can be crafted with upgrades.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Can_upgrades_be_crafted(helper: GameTestHelper) = helper.immediate {
        fun pocket(back: UpgradeData<IPocketUpgrade>? = null, bottom: UpgradeData<IPocketUpgrade>? = null): ItemStack {
            val item = ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            item.set(ModRegistry.DataComponents.BACK_POCKET_UPGRADE.get(), back)
            item.set(ModRegistry.DataComponents.BOTTOM_POCKET_UPGRADE.get(), bottom)
            return item
        }

        val registries = helper.level.registryAccess()
        val speaker = PocketUpgrades.instance().get(registries, ItemStack(ModRegistry.Items.SPEAKER.get()))!!
        val modem =
            PocketUpgrades.instance().get(registries, ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()))!!

        // Check we can craft with upgrades
        assertThat(
            "Craft with item below",
            helper.craftItem(
                ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(pocket(bottom = speaker)),
        )
        assertThat(
            "Craft with item above",
            helper.craftItem(
                ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(pocket(back = speaker)),
        )
        assertThat(
            "Craft with two items",
            helper.craftItem(
                ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), ItemStack.EMPTY,
            ),
            isStack(pocket(back = speaker, bottom = modem)),
        )
        assertThat(
            "Maintains upgrades",
            helper.craftItem(
                ItemStack.EMPTY, pocket(back = speaker), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(pocket(back = speaker, bottom = modem)),
        )

        // Cannot craft when already have item
        helper.assertNotCraftable(
            ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
            ItemStack.EMPTY, pocket(back = modem), ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with an invalid upgrade
        helper.assertNotCraftable(
            ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack(Items.DIRT), ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with extra items in the inventory
        helper.assertNotCraftable(
            ItemStack(Items.DIRT), ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
            ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )
        helper.assertNotCraftable(
            ItemStack.EMPTY, ItemStack(ModRegistry.Items.SPEAKER.get()), ItemStack.EMPTY,
            ItemStack.EMPTY, pocket(), ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.DIRT),
        )
    }

    companion object {
        /** A fake player's profile, the turtle's ([dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer]). */
        private val GAME_PROFILE = GameProfile(UUID.fromString("008bb3b8-9763-4afe-bfd8-6b3d906bf160"), "[CC-Polyglot]")
    }
}
