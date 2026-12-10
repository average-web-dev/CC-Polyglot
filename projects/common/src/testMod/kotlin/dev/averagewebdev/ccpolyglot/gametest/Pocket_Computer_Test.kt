// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData
import dev.averagewebdev.ccpolyglot.client.pocket.ClientPocketComputers
import dev.averagewebdev.ccpolyglot.core.apis.tty.ScreenAPI
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestHelperAccessor
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerState
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlock
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import dev.averagewebdev.ccpolyglot.test.core.computer.getApi
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.gametest.framework.GameTestSequence
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LecternBlock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import kotlin.random.Random

class Pocket_Computer_Test {
    /**
     * Checks pocket computer state is synced to the holding player.
     */
    @ClientGameTest(template = Structures.DEFAULT)
    fun Sync_state(context: GameTestHelper) = context.sequence {
        // We use a unique label for each test run as computers from previous runs may not have been disposed yet.
        val unique = java.lang.Long.toHexString(Random.nextLong())

        // Give the player a pocket computer.
        thenExecute {
            context.positionAt(BlockPos(2, 2, 2))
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
    @ClientGameTest(template = Structures.DEFAULT)
    fun Renders_map_view(context: GameTestHelper) = context.sequence {
        // We use a unique label for each test run as computers from previous runs may not have been disposed yet.
        val unique = java.lang.Long.toHexString(Random.nextLong())

        // Give the player a pocket computer.
        thenExecute {
            context.positionAt(BlockPos(2, 2, 2), xRot = 90.0f)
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

        val testName = (this as GameTestHelperAccessor).testInfo.testName
        val label = testName + (if (name == null) "" else ".$name")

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
        val pos = BlockPos(2, 2, 2)
        thenExecute {
            helper.setBlock(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH))
            CustomLecternBlock.tryPlaceItem(
                helper.makeMockPlayer(GameType.SURVIVAL), helper.level, helper.absolutePos(pos), helper.getBlockState(pos),
                ItemStack(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()),
            )
        }
        thenIdle(2)
        thenExecute {
            val lectern = helper.getBlockEntity(pos, ModRegistry.BlockEntities.LECTERN.get())
            val brain = (lectern.item.item as PocketComputerItem).getBrain(PocketHolder.LecternHolder(lectern), lectern.item)!!
            val pocket = PocketAPI(brain)

            val error = assertThrows(ScriptException::class.java) { pocket.facing }
            assertEquals(CompassPeripheral.ERR_NO_COMPASS, error.properties["code"], "Error code")

            val compass = UpgradeData.ofDefault(
                helper.level.registryAccess().registryOrThrow(IPocketUpgrade.REGISTRY)
                    .getHolder(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "compass")).orElseThrow(),
            )
            brain.setUpgrade(compass)
            // The lectern faces south, so its reader looks north.
            assertEquals(PocketAPI.PocketFacing(0.0, 0.0, -1.0, -180.0, 0.0), pocket.facing)

            val target = checkNotNull((compass.upgrade().createPeripheral(brain) as CompassPeripheral).compassTarget) {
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
            val upgrade = helper.level.registryAccess().registryOrThrow(IPocketUpgrade.REGISTRY)
                .getHolder(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "wireless_modem_normal"))
                .orElseThrow()

            helper.assertContainerExactly(
                BlockPos(2, 2, 2),
                listOf(
                    ItemStack(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get()).also {
                        DataComponentUtil.setCustomName(it, "Test")
                        it.applyComponents(
                            DataComponentPatch.builder()
                                .set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId(123))
                                .set(ModRegistry.DataComponents.POCKET_UPGRADE.get(), UpgradeData.ofDefault(upgrade))
                                .build(),
                        )
                    },
                ),
            )
        }
    }
}
