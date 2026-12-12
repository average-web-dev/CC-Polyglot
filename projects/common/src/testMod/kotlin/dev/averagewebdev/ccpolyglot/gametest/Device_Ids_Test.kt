// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlockEntity
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponentMap
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import org.junit.jupiter.api.Assertions.*

/**
 * Device ids (#89) are stored with the devices: in the block entity (a data attachment), or in a turtle's upgrade data.
 */
class Device_Ids_Test {
    private fun GameTestHelper.ids() = ServerContext.get(level.server).deviceIds()

    private fun GameTestHelper.blockEntity(pos: BlockPos): BlockEntity = level.getBlockEntity(absolutePos(pos))!!

    /** Save a block entity and load it again, as when its chunk is saved and loaded. */
    private fun GameTestHelper.reload(entity: BlockEntity): BlockEntity {
        val tag = entity.saveWithFullMetadata(level.registryAccess())
        return BlockEntity.loadStatic(entity.blockPos, entity.blockState, tag, level.registryAccess())!!
    }

    /**
     * The id of our own block and of another mod's (vanilla) block is saved with the block, and a block that is broken
     * and placed again gets a new id.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Ids_stay_with_the_block(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            for ((block, type) in listOf(ModRegistry.Blocks.SPEAKER.get() to "speaker", Blocks.CHEST to "inventory")) {
                val pos = BlockPos(2, 1, 1)
                helper.setBlock(pos, block)
                val id = helper.ids().blockId(helper.blockEntity(pos), type)
                assertTrue(id.startsWith(type + "_"), "$id is a $type")
                assertEquals(id, helper.ids().blockId(helper.blockEntity(pos), type), "The same id every time")

                val stored = PlatformHelper.get().getDeviceIds(helper.blockEntity(pos))!![type]!!
                assertEquals(id, stored.id)
                val loaded = helper.reload(helper.blockEntity(pos))
                assertEquals(mapOf(type to stored), PlatformHelper.get().getDeviceIds(loaded), "$type: id and UUID are saved")

                helper.setBlock(pos, Blocks.AIR)
                helper.setBlock(pos, block)
                assertNotEquals(id, helper.ids().blockId(helper.blockEntity(pos), type), "$type: a new block, a new id")
                helper.setBlock(pos, Blocks.AIR)
            }
        }
    }

    /**
     * A monitor's id is kept by its origin. When it splits, the part with the origin keeps the id; when monitors merge,
     * the biggest keeps its id; when the origin is removed, the rest keeps it.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Monitor_ids_follow_merge_and_split(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            fun monitorAt(x: Int) =
                helper.getBlockEntity(BlockPos(x, 1, 2), MonitorBlockEntity::class.java)

            fun idOf(x: Int) = helper.ids().blockId(DeviceIds.holderOf(monitorAt(x))!!, "monitor")

            fun placeMonitor(x: Int) {
                val pos = BlockPos(x, 1, 2)
                helper.setBlock(pos, ModRegistry.Blocks.MONITOR_ADVANCED.get())
                ModRegistry.Blocks.MONITOR_ADVANCED.get().setPlacedBy(
                    helper.level, helper.absolutePos(pos), helper.getBlockState(pos),
                    EntityType.COW.create(helper.level, EntitySpawnReason.COMMAND), ItemStack.EMPTY,
                )
            }

            // The origin is the block at x = 3.
            val id = idOf(1)
            assertEquals(id, idOf(3), "Every block of a monitor has its id")
            assertEquals(id, PlatformHelper.get().getDeviceIds(monitorAt(3))!!["monitor"]!!.id, "The origin has it")
            assertNull(PlatformHelper.get().getDeviceIds(monitorAt(1)), "The other blocks have none")

            // Split: the part with the origin keeps the id.
            helper.setBlock(BlockPos(2, 1, 2), Blocks.AIR)
            assertEquals(id, idOf(3), "The origin's part keeps the id")
            val other = idOf(1)
            assertNotEquals(id, other, "The other part gets a new id")

            // Merge again: the first of the two biggest old monitors, the origin's, keeps its id.
            placeMonitor(2)
            assertEquals(3, monitorAt(1).width, "One monitor again")
            for (x in 1..3) assertEquals(id, idOf(x), "Block $x has the kept id")
            for (x in 1..2) assertNull(PlatformHelper.get().getDeviceIds(monitorAt(x)), "Only the origin holds an id")

            // Remove the origin: the remaining monitor takes the id over.
            helper.setBlock(BlockPos(3, 1, 2), Blocks.AIR)
            assertEquals(2, monitorAt(1).width, "The rest is one monitor")
            assertEquals(id, idOf(1), "The rest keeps the id")
        }
    }

    /**
     * A turtle upgrade's id is kept in the upgrade data of its side, so it goes with the turtle's item and comes back
     * when the turtle is placed again.
     */
    @GameTest(template = "monitor_test.creates_terminal")
    fun Upgrade_ids_stay_with_the_turtle(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val pos = BlockPos(2, 1, 0)
            helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val turtle = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            val speaker = helper.level.registryAccess().lookupOrThrow(ITurtleUpgrade.REGISTRY)
                .getOrThrow(ResourceKey.create(ITurtleUpgrade.REGISTRY, Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "speaker")))
            turtle.access.setUpgrade(TurtleSide.LEFT, UpgradeData.ofDefault(speaker))

            val computer = turtle.createServerComputer()
            val id = computer.deviceId(ComputerSide.LEFT, computer.getPeripheral(ComputerSide.LEFT)!!)
            assertTrue(id.startsWith("speaker_"), "$id is a speaker")
            assertEquals(id, upgradeId(turtle), "The id is in the upgrade data")
            val uuid = turtle.access.getUpgradeData(TurtleSide.LEFT).get(DataComponentMap.EMPTY, ModRegistry.DataComponents.DEVICE_ID.get())!!.uuid
            assertEquals(uuid, computer.deviceUuid(id), "and its UUID, which the computer reports")

            // Break the turtle and place its item again.
            val item = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            item.applyComponents(turtle.collectComponents())
            helper.setBlock(pos, Blocks.AIR)
            helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
            val placed = helper.getBlockEntity(pos, TurtleBlockEntity::class.java)
            placed.applyComponentsFromItemStack(item)

            assertEquals(id, upgradeId(placed), "The item carried the id")
            val placedComputer = placed.createServerComputer()
            assertEquals(id, placedComputer.deviceId(ComputerSide.LEFT, placedComputer.getPeripheral(ComputerSide.LEFT)!!))
            assertEquals(uuid, placedComputer.deviceUuid(id), "The UUID came along")

            // Unequipped and equipped again, the upgrade is a new device.
            placed.access.setUpgrade(TurtleSide.LEFT, null)
            placed.access.setUpgrade(TurtleSide.LEFT, UpgradeData.ofDefault(speaker))
            assertNotEquals(id, upgradeId(placed), "A new id after unequipping")
            helper.setBlock(pos, Blocks.AIR)
        }
    }

    private fun upgradeId(turtle: TurtleBlockEntity): String? =
        turtle.access.getUpgradeData(TurtleSide.LEFT).get(DataComponentMap.EMPTY, ModRegistry.DataComponents.DEVICE_ID.get())?.id
}
