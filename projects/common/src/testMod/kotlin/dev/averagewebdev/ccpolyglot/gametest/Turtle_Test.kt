// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags
import dev.averagewebdev.ccpolyglot.api.detail.ComponentDetailProvider
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleToolDurability
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData
import dev.averagewebdev.ccpolyglot.core.apis.PeripheralAPI
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.gametest.core.EnergyDrillItem
import dev.averagewebdev.ccpolyglot.gametest.core.TestHooks
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades
import dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestHelperAccessor
import dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestInfoAccessor
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral
import dev.averagewebdev.ccpolyglot.shared.config.Config
import dev.averagewebdev.ccpolyglot.shared.media.items.PrintoutData
import dev.averagewebdev.ccpolyglot.shared.peripheral.compass.CompassPeripheral
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableBlock
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableModemVariant
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlock
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorEdgeState
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.TurtleAPI
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleCraftCommand
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TimedDig
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.TurtleEquipmentCarrier
import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankContents
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem
import dev.averagewebdev.ccpolyglot.shared.turtle.recipes.TurtleUpgradeRecipe
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleTool
import dev.averagewebdev.ccpolyglot.shared.util.WaterloggableHelpers
import dev.averagewebdev.ccpolyglot.test.core.assertArrayEquals
import dev.averagewebdev.ccpolyglot.test.core.computer.ScriptTaskContext
import dev.averagewebdev.ccpolyglot.test.core.computer.getApi
import dev.averagewebdev.ccpolyglot.test.shared.ItemStackMatcher.isStack
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.GlobalPos
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.animal.Cow
import net.minecraft.world.entity.animal.Sheep
import net.minecraft.world.entity.item.PrimedTnt
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.component.LodestoneTracker
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.GameType
import net.minecraft.world.level.block.BeehiveBlock
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.ComparatorBlock
import net.minecraft.world.level.block.ComposterBlock
import net.minecraft.world.level.block.FenceBlock
import net.minecraft.world.level.block.LeavesBlock
import net.minecraft.world.level.block.StandingSignBlock
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.entity.ComparatorBlockEntity
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.array
import org.hamcrest.Matchers.instanceOf
import org.junit.jupiter.api.Assertions.*
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.math.ceil

class Turtle_Test {
    @GameTest
    fun Unequip_refreshes_peripheral(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertEquals(listOf("modem"), getApi<PeripheralAPI>().getType("right"), "Starts with a modem")
            turtle.equipRight().await()
            assertEquals(listOf("drive"), getApi<PeripheralAPI>().getType("right"), "Unequipping gives a drive")
        }
    }

    /**
     * Checks turtles can sheer sheep (and drop items)
     *
     * @see [#537](https://github.com/cc-tweaked/CC-Tweaked/issues/537)
     */
    @GameTest
    fun Shears_sheep(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(Optional.empty()).awaitValue()
                .assertResult(true, message = "Shears the sheep")

            assertEquals("minecraft:white_wool", getTurtleItemDetail(1)["name"])
        }
    }

    /**
     * Checks turtles can place lava.
     *
     * @see [#518](https://github.com/cc-tweaked/CC-Tweaked/issues/518)
     */
    @GameTest
    fun Place_lava(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(Optional.empty()).awaitValue()
                .assertResult(true, message = "Placed lava")
        }
        thenExecute { helper.assertBlockPresent(Blocks.LAVA, BlockPos(2, 2, 2)) }
    }

    /**
     * Checks turtles place blocks as if looking the way they were asked to (any direction, like a player), and report
     * which way they face.
     *
     * @see [#55](https://github.com/average-web-dev/CC-Polyglot/issues/55)
     */
    @GameTest
    fun Place_looking(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertEquals(TurtleAPI.DirectionVector(0.0, 0.0, -1.0), turtle.getFacing(), "Faces north")
            assertThrows(ScriptException::class.java) {
                turtle.place(Optional.of(TurtleAPI.PlaceOptions(null, TurtleAPI.DirectionVector(0.0, 0.0, 0.0))))
            }
            turtle.place(Optional.of(TurtleAPI.PlaceOptions(null, TurtleAPI.DirectionVector(1.0, 0.0, -1.0))))
                .awaitValue().assertResult(true, message = "Placed sign")
        }
        thenExecute {
            // Looking north-east (yaw -135°): the standing sign turns towards the turtle, rotation step 2 of 16.
            helper.assertBlockHas(BlockPos(2, 2, 1), StandingSignBlock.ROTATION, 2)
        }
    }

    /**
     * A turtle knows which way it faces only with a compass or a wireless modem equipped: without one, getFacing throws
     * `ERR_NO_COMPASS`; with a wireless modem it works and follows the turtle's turns.
     *
     * @see [#93](https://github.com/average-web-dev/CC-Polyglot/issues/93)
     */
    @GameTest
    fun Facing_needs_compass(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            val error = assertThrows(ScriptException::class.java) { turtle.getFacing() }
            assertEquals(CompassPeripheral.ERR_NO_COMPASS, error.error.code(), "Error code")
        }
        thenExecute {
            helper.turtleAt(BlockPos(2, 2, 2)).setUpgrade(TurtleSide.LEFT, helper.turtleUpgrade("wireless_modem_normal"))
        }
        thenOnComputer {
            assertEquals(TurtleAPI.DirectionVector(0.0, 0.0, -1.0), turtle.getFacing(), "Faces north")
            turtle.turnLeft().await()
            assertEquals(TurtleAPI.DirectionVector(-1.0, 0.0, 0.0), turtle.getFacing(), "Faces west after turning left")
        }
    }

    /**
     * `inspectEntity()` describes the entity in front (a sheep), `inspect()` still only blocks; above there is nothing.
     *
     * @see [#104](https://github.com/average-web-dev/CC-Polyglot/issues/104)
     */
    @GameTest
    fun Inspect_entity(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.spawnWithNoFreeWill(EntityType.SHEEP, BlockPos(2, 2, 1)) }
        thenOnComputer {
            assertEquals("minecraft:sheep", turtle.inspectEntity().value()?.fields()?.name(), "The sheep in front")
            assertNull(turtle.inspect().value(), "No block in front")
            assertNull(turtle.inspectEntityUp().value(), "Nothing above")
        }
    }

    /**
     * A compass on a turtle points horizontally towards the world spawn, a lodestone compass straight at its lodestone,
     * and nowhere once the lodestone is gone (the compass then forgets it, as in an inventory).
     *
     * @see [#93](https://github.com/average-web-dev/CC-Polyglot/issues/93)
     */
    @GameTest
    fun Compass_target(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        val lodestonePos = BlockPos(2, 4, 0)
        thenExecute {
            helper.setBlock(lodestonePos, Blocks.LODESTONE)
            helper.turtleAt(turtlePos).setUpgrade(TurtleSide.RIGHT, helper.turtleUpgrade("compass"))
        }
        thenIdle(2)
        thenExecute {
            val turtle = helper.turtleAt(turtlePos)
            fun target() = (turtle.getPeripheral(TurtleSide.RIGHT) as CompassPeripheral).compassTarget

            val spawn = checkNotNull(target()) { "A compass points at the world spawn" }
            assertEquals(0.0, spawn.y, "A compass points horizontally")
            assertEquals(1.0, Math.hypot(spawn.x, spawn.z), 1e-9, "The direction has length 1")

            val lodestone = GlobalPos.of(helper.level.dimension(), helper.absolutePos(lodestonePos))
            turtle.setUpgradeData(
                TurtleSide.RIGHT,
                DataComponentPatch.builder()
                    .set(DataComponents.LODESTONE_TRACKER, LodestoneTracker(Optional.of(lodestone), true)).build(),
            )
            val up = checkNotNull(target()) { "A lodestone compass points at its lodestone" }
            val half = Math.sqrt(0.5)
            assertEquals(0.0, up.x, 1e-9, "x")
            assertEquals(half, up.y, 1e-9, "Two up")
            assertEquals(-half, up.z, 1e-9, "Two north")

            helper.setBlock(lodestonePos, Blocks.AIR)
            assertEquals(null, target(), "The lodestone is gone")
            assertEquals(
                LodestoneTracker(Optional.empty(), true),
                turtle.getUpgradeWithData(TurtleSide.RIGHT)!!.upgradeItem.get(DataComponents.LODESTONE_TRACKER),
                "The compass forgot the lodestone",
            )
        }
    }

    /**
     * Checks turtles can write to signs.
     *
     * @see [#1611](https://github.com/cc-tweaked/CC-Tweaked/issues/1611)
     */
    @GameTest
    fun Place_sign(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.of(TurtleAPI.PlaceOptions("Test\nmessage", null))).awaitValue()
                .assertResult(true, message = "Placed sign")
        }
        thenExecute {
            val sign = helper.getBlockEntity(BlockPos(2, 2, 1), BlockEntityType.SIGN)
            val lines = listOf("", "Test", "message", "")
            for ((i, line) in lines.withIndex()) {
                assertEquals(line, sign.frontText.getMessage(i, false).string, "Line $i")
            }
        }
    }

    /**
     * Checks that turtles can place boats. These are not a [BlockItem], and so behave slightly differently.
     *
     * See [CCPolyglotTags.Items.TURTLE_CAN_PLACE].
     */
    @GameTest
    fun Place_boat(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(Optional.empty()).awaitValue().assertResult(true, message = "Placed boat")
        }
        thenExecute { helper.assertEntityPresent(EntityType.BOAT) }
    }

    /**
     * Checks that turtles can place items into composters.
     *
     * See [CCPolyglotTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_composter(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.empty()).awaitValue().assertResult(true, message = "Placed pumpkin pie")
            assertItem(null, "minecraft:pumpkin_pie", 1)
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 2, 2), ComposterBlock.LEVEL, 2)
        }
    }

    /**
     * Checks that turtles cannot place items into non-adjacent blocks.
     *
     * See [CCPolyglotTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_composter_non_adjacent(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.empty()).awaitValue()
                .assertResult(false, "Cannot place item here", message = "Failed to place item")
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 2, 3), ComposterBlock.LEVEL, 0)
        }
    }

    /**
     * Checks that turtles can place bottles into beehives.
     *
     * See [CCPolyglotTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_into_beehive(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.empty()).awaitValue().assertResult(true, message = "Placed pumpkin pie")
            assertItem(0, "minecraft:glass_bottle", 63)
            assertItem(1, "minecraft:honey_bottle", 1)
        }
        thenExecute {
            helper.assertBlockHas(BlockPos(2, 2, 2), BeehiveBlock.HONEY_LEVEL, 0)
        }
    }

    /**
     * Checks that turtles cannot use arbitrary blocks with `place()`.
     *
     * See [CCPolyglotTags.Blocks.TURTLE_CAN_USE].
     */
    @GameTest
    fun Place_does_not_use(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertFails("ERR_TURTLE_OBSTRUCTED", "Cannot place block here") { turtle.place(Optional.empty()).awaitValue() }
        }
    }

    /**
     * Checks that calling [net.minecraft.world.item.Item.use] will not place blocks too far away.
     *
     * This is caused by items using [net.minecraft.world.item.Item.getPlayerPOVHitResult] to perform a ray trace, which
     * ignores turtle's reduced reach distance.
     *
     * @see [#1497](https://github.com/cc-tweaked/CC-Tweaked/issues/1497)
     */
    @GameTest
    fun Place_use_reach_limit(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(Optional.empty()).awaitValue()
                .assertResult(true, message = "Placed water")
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 2))
            helper.assertBlockHas(BlockPos(2, 5, 2), BlockStateProperties.WATERLOGGED, true)
        }
    }

    /**
     * Checks turtles can place when waterlogged.
     *
     * @see [#385](https://github.com/cc-tweaked/CC-Tweaked/issues/385)
     */
    @GameTest
    fun Place_waterlogged(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.empty()).awaitValue()
                .assertResult(true, message = "Placed oak fence")
        }
        thenExecute {
            helper.assertBlockIs(BlockPos(2, 2, 2)) { it.block == Blocks.OAK_FENCE && it.getValue(FenceBlock.WATERLOGGED) }
        }
    }

    /**
     * Checks turtles can pick up lava
     *
     * @see [#297](https://github.com/cc-tweaked/CC-Tweaked/issues/297)
     */
    @GameTest
    fun Gather_lava(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.placeDown(Optional.empty()).awaitValue()
                .assertResult(true, message = "Picked up lava")

            assertEquals("minecraft:lava_bucket", getTurtleItemDetail()["name"])
        }
        thenExecute { helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 2)) }
    }

    /**
     * Checks turtles can hoe dirt with `use`, and that `dig` only breaks blocks (#81).
     *
     * @see [#258](https://github.com/cc-tweaked/CC-Tweaked/issues/258)
     */
    @GameTest
    fun Hoe_dirt(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this tool") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute { helper.assertBlockPresent(Blocks.DIRT, BlockPos(1, 2, 1)) }
        thenOnComputer { turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(true, message = "Used the hoe") }
        thenExecute { helper.assertBlockPresent(Blocks.FARMLAND, BlockPos(1, 2, 1)) }
    }

    /**
     * Checks turtles can hoe dirt with a block gap below them.
     *
     * @see [#1527](https://github.com/cc-tweaked/CC-Tweaked/issues/1527)
     */
    @GameTest
    fun Hoe_dirt_below(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.useDown(Optional.empty(), Optional.empty()).awaitValue().assertResult(true, message = "Used the hoe") }
        thenExecute { helper.assertBlockPresent(Blocks.FARMLAND, BlockPos(1, 1, 1)) }
    }

    /**
     * Checks turtles cannot hoe dirt with a block gap in front of them.
     */
    @GameTest
    fun Hoe_dirt_distant(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.use(Optional.empty(), Optional.empty()).awaitValue()
                .assertResult(false, "Nothing to use here", message = "Used the hoe")
        }
        thenExecute { helper.assertBlockPresent(Blocks.DIRT, BlockPos(1, 2, 2)) }
    }

    /**
     * Checks turtles break cables in two parts.
     */
    @GameTest
    fun Break_cable(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockIs(BlockPos(2, 2, 3)) {
                it.block == ModRegistry.Blocks.CABLE.get() && !it.getValue(CableBlock.CABLE) && it.getValue(CableBlock.MODEM) == CableModemVariant.DownOff
            }

            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(ModRegistry.Items.CABLE.get())))
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))

            helper.assertContainerExactly(
                BlockPos(2, 2, 2),
                listOf(
                    ItemStack(ModRegistry.Items.CABLE.get()),
                    ItemStack(ModRegistry.Items.WIRED_MODEM.get()),
                ),
            )
        }
    }

    /**
     * Digging using a pickaxe with `{"consumesDurability": "always"}`, consumes durability.
     */
    @GameTest
    fun Dig_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.COBBLESTONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            val upgrade = turtle.getUpgrade(TurtleSide.LEFT)
            assertEquals(
                helper.level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
                    .get(ResourceLocation.fromNamespaceAndPath("cctest", "wooden_pickaxe")),
                upgrade,
                "Upgrade is a wooden pickaxe",
            )

            val item = ItemStack(Items.WOODEN_PICKAXE)
            item.damageValue = 1
            helper.assertUpgradeItem(item, turtle.getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * Digging using a pickaxe with `{"consumesDurability": "always"}` and no durability removes the tool.
     */
    @GameTest
    fun Dig_breaks_tool(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.COBBLESTONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            val upgrade = turtle.getUpgrade(TurtleSide.LEFT)
            assertEquals(null, upgrade, "Upgrade broke")

            helper.assertUpgradeItem(
                ItemStack(Items.WOODEN_PICKAXE),
                UpgradeData.ofDefault(
                    helper.level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
                        .getHolder(ResourceLocation.fromNamespaceAndPath("cctest", "wooden_pickaxe")).orElseThrow(),
                ),
            )
        }
    }

    /**
     * Digging using a silk-touch enchanted pickaxe with `{"consumesDurability": "when_enchanted"}`, consumes durability
     * uses silk touch.
     */
    @GameTest
    fun Dig_enchanted_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).await() }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.STONE)))

            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            val upgrade = turtle.getUpgrade(TurtleSide.LEFT)
            assertEquals(
                helper.level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
                    .get(ResourceLocation.fromNamespaceAndPath("cctest", "netherite_pickaxe")),
                upgrade,
                "Upgrade is a netherite pickaxe",
            )

            val item = ItemStack(Items.NETHERITE_PICKAXE)
            item.damageValue = 1
            item.enchant(
                helper.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.SILK_TOUCH),
                1,
            )

            helper.assertUpgradeItem(item, turtle.getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * With `turtle.tool_durability = always`, digging with a built-in tool (no `consumeDurability` of its own) wears
     * it, and the wear shows in the item details scripts get from `getEquippedLeft`.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_dig")
    fun Dig_config_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.ALWAYS) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.COBBLESTONE)))

            val upgrade = helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!
            val item = ItemStack(Items.DIAMOND_PICKAXE)
            item.damageValue = 1
            helper.assertUpgradeItem(item, upgrade)

            val details = VanillaDetailRegistries.ITEM_STACK.getDetails(upgrade.upgradeItem)
            assertEquals(1, details["damage"], "Damage in the item details")
            assertEquals(Items.DIAMOND_PICKAXE.defaultInstance.maxDamage, details["maxDamage"], "Max damage in the item details")
        }
    }

    /**
     * With `turtle.tool_durability = never`, digging leaves a built-in tool untouched.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_never")
    fun Dig_config_never(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.NEVER) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertUpgradeItem(ItemStack(Items.DIAMOND_PICKAXE), helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * A tool upgrade's own `consumeDurability` (here `never`) wins over `turtle.tool_durability`.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_datapack")
    fun Dig_config_datapack_wins(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.ALWAYS) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertUpgradeItem(ItemStack(Items.STONE_PICKAXE), helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * With `turtle.tool_durability = always`, a tool that breaks while digging is removed from the turtle, the
     * computer gets `turtle_tool_broken`, and the next dig fails.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_breaks")
    fun Dig_config_breaks_tool(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.ALWAYS) }
        thenOnComputer {
            val events = mutableListOf<List<Any?>>()
            awaitRecording(turtle.dig(Optional.empty(), Optional.empty()), events).assertResult(true, message = "Dig with the last durability point")
            assertEquals(
                listOf(listOf("turtle_tool_broken", "left", "minecraft:diamond_pickaxe")),
                events.filter { it[0] == "turtle_tool_broken" },
                "Events while digging",
            )

            assertFails("ERR_TURTLE_TOOL", "No tool to dig with") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 3))
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Items.COBBLESTONE)))
            assertEquals(null, helper.getToolTurtle().getUpgrade(TurtleSide.LEFT), "Upgrade broke")
        }
    }

    /**
     * With `turtle.tool_durability = always`, attacking wears a sword.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_attack")
    fun Attack_config_consume_durability(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.ALWAYS) }
        thenOnComputer { turtle.attack(Optional.empty()).awaitValue().assertResult(true, message = "Attacked entity") }
        thenExecute {
            helper.assertEntityNotPresent(EntityType.SHEEP)
            val item = ItemStack(Items.DIAMOND_SWORD)
            item.damageValue = 1
            helper.assertUpgradeItem(item, helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * With `turtle.tool_durability = always`, a worn tool can be equipped and keeps its damage.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_equip")
    fun Equip_config_damaged(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.ALWAYS) }
        thenOnComputer { turtle.equipLeft().awaitValue().assertResult(true) }
        thenExecute {
            val item = ItemStack(Items.DIAMOND_PICKAXE)
            item.damageValue = 100
            helper.assertUpgradeItem(item, helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * With `turtle.tool_durability = never`, a worn tool cannot be equipped.
     *
     * @see [average-web-dev/CC-Polyglot#80](https://github.com/average-web-dev/CC-Polyglot/issues/80)
     */
    @GameTest(batch = "turtle_tool_durability_equip_never")
    fun Equip_damaged_never(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.NEVER) }
        thenOnComputer { assertFails("ERR_TURTLE_UPGRADE", "Not a valid upgrade") { turtle.equipLeft().awaitValue() } }
        thenExecute { assertEquals(null, helper.getToolTurtle().getUpgrade(TurtleSide.LEFT)) }
    }

    /**
     * A silk-touch pickaxe digs stone as stone. By default (`when_enchanted`) an enchanted tool wears.
     *
     * @see [average-web-dev/CC-Polyglot#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest
    fun Dig_silk_touch(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertContainerExactly(TOOL_TURTLE, listOf(ItemStack(Items.STONE)))
            assertEquals(1, helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!.upgradeItem.damageValue, "Enchanted tool wears")
        }
    }

    /**
     * A Fortune pickaxe gets more than one diamond out of diamond ore. Fortune 255 on three ores, so a single
     * diamond each is practically impossible.
     */
    @GameTest
    fun Dig_fortune(helper: GameTestHelper) = helper.sequence {
        repeat(3) {
            thenExecute { helper.setBlock(TOOL_FRONT, Blocks.DIAMOND_ORE) }
            thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        }
        thenExecute {
            val diamonds = helper.getToolTurtle().inventory.countItem(Items.DIAMOND)
            assertTrue(diamonds > 3, "Fortune gives more than one diamond per ore (got $diamonds)")
        }
    }

    /**
     * Unbreaking 255 spares the tool on 255 of 256 digs. The chance comes from the level's random source, shared with
     * the tests running at the same time, so it cannot be seeded: the tool must not wear on every one of five digs
     * (without Unbreaking it would; with it, that happens once in 10^12 runs).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Dig_unbreaking(helper: GameTestHelper) = helper.sequence {
        repeat(UNBREAKING_DIGS) {
            thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
            thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        }
        thenExecute {
            val damage = helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!.upgradeItem.damageValue
            assertTrue(damage < UNBREAKING_DIGS, "Unbreaking spares the tool (damage $damage after $UNBREAKING_DIGS digs)")
        }
    }

    /**
     * The experience from a dug ore repairs a Mending tool; nothing is left in the world.
     */
    @GameTest
    fun Dig_mending(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.DIAMOND_ORE) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            val damage = helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!.upgradeItem.damageValue
            assertTrue(damage < 50, "Mending repaired the tool (damage $damage)")
            helper.assertEntityNotPresent(EntityType.EXPERIENCE_ORB)
        }
    }

    /**
     * With `turtle.tool_durability = never` the tool's wear is thrown away, so Mending leaves the experience alone.
     */
    @GameTest(batch = "turtle_tool_durability_mending")
    fun Dig_mending_never(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtleToolDurability, TurtleToolDurability.NEVER)
            helper.setBlock(TOOL_FRONT, Blocks.DIAMOND_ORE)
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            assertEquals(50, helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!.upgradeItem.damageValue)
            helper.assertEntityPresent(EntityType.EXPERIENCE_ORB)
        }
    }

    /**
     * An iron pickaxe cannot dig obsidian (it would get no drops), but digs diamond ore.
     */
    @GameTest
    fun Dig_tier_too_low(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.OBSIDIAN) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this tool") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.OBSIDIAN, TOOL_FRONT)
            helper.setBlock(TOOL_FRONT, Blocks.DIAMOND_ORE)
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { helper.assertContainerExactly(TOOL_TURTLE, listOf(ItemStack(Items.DIAMOND))) }
    }

    /**
     * A netherite pickaxe is an upgrade too, and digs obsidian (in about 125 ticks).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Dig_netherite(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.OBSIDIAN) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { helper.assertContainerExactly(TOOL_TURTLE, listOf(ItemStack(Items.OBSIDIAN))) }
    }

    /**
     * Digging takes 3/4 of a player's time, without a minimum: a wooden pickaxe breaks stone in 17 ticks, less than
     * the 23 of a player and more than the swing's 8.
     *
     * The exact time is checked on the server's computation; the dig through the computer is only checked not to be
     * faster, as the computer's round trip adds a varying number of ticks (on CI up to 20).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Dig_takes_time(helper: GameTestHelper) = helper.sequence {
        var start = 0L
        thenExecute {
            helper.setBlock(TOOL_FRONT, Blocks.STONE)

            val player = TurtlePlayer.get(helper.getToolTurtle())
            player.loadInventory(ItemStack(Items.WOODEN_PICKAXE))
            val perTick = TimedDig.progressPerTick(player, helper.level, helper.absolutePos(TOOL_FRONT))
            player.player().inventory.clearContent()
            assertEquals(17, ceil(1 / perTick).toInt(), "Ticks to dig stone with a wooden pickaxe")

            start = helper.level.gameTime
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            val elapsed = helper.level.gameTime - start
            assertTrue(elapsed >= 17, "Digging stone with a wooden pickaxe took $elapsed ticks")
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
            assertEquals(1, helper.getToolTurtle().inventory.countItem(Items.COBBLESTONE), "The stone dropped cobblestone")
        }
    }

    /**
     * With `dig_speed = 0` a turtle breaks even obsidian at once. In a batch of its own, as the option applies to every
     * turtle.
     */
    @GameTest(batch = "turtle_dig_speed")
    fun Dig_speed_zero(helper: GameTestHelper) = helper.sequence {
        var start = 0L
        thenExecute {
            helper.overrideConfig(Config::turtleDigSpeed, 0)
            helper.setBlock(TOOL_FRONT, Blocks.OBSIDIAN)
            start = helper.level.gameTime
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            val elapsed = helper.level.gameTime - start
            assertTrue(elapsed < 20, "Digging obsidian took $elapsed ticks")
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
        }
    }

    /**
     * SIGKILL aborts a long dig of its process: the queue is free at once and the obsidian stays.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Kill_aborts_dig(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(Blocks.OBSIDIAN, TOOL_FRONT) }
    }

    /**
     * An axe does not break stone, which would drop nothing.
     */
    @GameTest
    fun Dig_axe_on_stone(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this tool") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute { helper.assertBlockPresent(Blocks.STONE, TOOL_FRONT) }
    }

    /**
     * An axe strips a log with `use`; `dig` would break it.
     */
    @GameTest
    fun Use_axe_strips(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.OAK_LOG) }
        thenOnComputer { turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, TOOL_FRONT)
            helper.assertContainerEmpty(TOOL_TURTLE)
        }
    }

    /**
     * Looting 255 gives more chicken or feathers than a chicken can drop without it.
     */
    @GameTest
    fun Attack_looting(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.spawn(EntityType.CHICKEN, TOOL_FRONT) }
        thenOnComputer { turtle.attack(Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertEntityNotPresent(EntityType.CHICKEN)
            val inventory = helper.getToolTurtle().inventory
            val chicken = inventory.countItem(Items.CHICKEN)
            val feathers = inventory.countItem(Items.FEATHER)
            assertTrue(chicken > 1 || feathers > 2, "Looting adds drops (chicken $chicken, feathers $feathers)")
        }
    }

    /**
     * Sharpness adds to the damage: a shovel (3 damage on a turtle) with Sharpness I deals 4.
     */
    @GameTest
    fun Attack_sharpness(helper: GameTestHelper) = helper.sequence {
        lateinit var cow: Cow
        thenExecute { cow = helper.spawn(EntityType.COW, TOOL_FRONT) }
        thenOnComputer { turtle.attack(Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { assertEquals(cow.maxHealth - 4.0f, cow.health, 0.01f, "Health after the attack") }
    }

    /**
     * Fire Aspect sets the target on fire, Knockback pushes it away from the turtle.
     */
    @GameTest
    fun Attack_fire_aspect_knockback(helper: GameTestHelper) = helper.sequence {
        lateinit var cow: Cow
        var startZ = 0.0
        thenExecute {
            helper.setBlock(BlockPos(2, 2, 4), Blocks.AIR)
            helper.setBlock(BlockPos(2, 3, 4), Blocks.AIR)
            // Not without AI: such a mob does not move at all.
            cow = helper.spawn(EntityType.COW, TOOL_FRONT)
            startZ = cow.z
        }
        thenOnComputer { turtle.attack(Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { assertTrue(cow.isOnFire, "Cow is on fire") }
        thenWaitUntil { if (cow.z < startZ + 1) helper.fail("Cow was not knocked back (z ${cow.z - startZ})") }
    }

    /**
     * An enchanted tool can be equipped and keeps its enchantments.
     */
    @GameTest
    fun Equip_enchanted(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.equipLeft().awaitValue().assertResult(true) }
        thenExecute {
            val enchantments = helper.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
            val item = ItemStack(Items.GOLDEN_SWORD)
            item.enchant(enchantments.getHolderOrThrow(Enchantments.SHARPNESS), 3)
            item.enchant(enchantments.getHolderOrThrow(Enchantments.LOOTING), 2)
            helper.assertUpgradeItem(item, helper.getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!)
        }
    }

    /**
     * Shears harvest leaves as leaves.
     */
    @GameTest
    fun Shears_dig(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { helper.assertContainerExactly(TOOL_TURTLE, listOf(ItemStack(Items.OAK_LEAVES))) }
    }

    /**
     * Attacking with shears shears a sheep instead of hurting it; a sheared sheep has nothing left to give.
     */
    @GameTest
    fun Shears_attack(helper: GameTestHelper) = helper.sequence {
        lateinit var sheep: Sheep
        thenExecute {
            sheep = helper.spawn(EntityType.SHEEP, TOOL_FRONT)
            sheep.isNoAi = true
        }
        thenOnComputer {
            turtle.attack(Optional.empty()).awaitValue().assertResult(true, message = "Shears the sheep")
            turtle.attack(Optional.empty()).awaitValue().assertResult(false, "Nothing to attack here", "Already sheared")
        }
        thenExecute {
            assertTrue(sheep.isAlive && sheep.isSheared, "Sheep is alive and sheared")
            assertEquals(sheep.maxHealth, sheep.health, "Sheep is unhurt")
            assertTrue(helper.getToolTurtle().inventory.countItem(Items.WHITE_WOOL) >= 1, "Wool in the inventory")
        }
    }

    private fun GameTestHelper.assertUpgradeItem(expected: ItemStack, upgrade: UpgradeData<ITurtleUpgrade>) {
        if (!ItemStack.matches(expected, upgrade.upgradeItem)) {
            fail("Invalid upgrade item\n Expected => ${expected.componentsPatch}\n    Actual => ${upgrade.upgradeItem.componentsPatch}")
        }

        if (!ItemStack.matches(ItemStack(expected.item), upgrade.upgrade().craftingItem)) {
            fail("Original upgrade item has changed (is now ${upgrade.upgrade().craftingItem})")
        }
    }

    /**
     * Checks turtles can place monitors
     *
     * @see [#691](https://github.com/cc-tweaked/CC-Tweaked/issues/691)
     */
    @GameTest
    fun Place_monitor(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.place(Optional.empty()).awaitValue()
                .assertResult(true, message = "Block was placed")
        }
        thenIdle(1)
        thenExecute { helper.assertBlockHas(BlockPos(1, 2, 3), MonitorBlock.STATE, MonitorEdgeState.LR) }
    }

    /**
     * Checks turtles can place into composters. These are non-typical inventories, so
     * worth testing.
     */
    @GameTest
    fun Use_composters(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.dropDown(Optional.empty()).awaitValue()
                .assertResult(true, message = "Item was dropped")
            assertEquals(63, turtle.getItemCount(Optional.of(0)), "Only dropped one item")
        }
    }

    /**
     * Checks turtles can be cleaned in cauldrons.
     */
    @GameTest
    fun Cleaned_with_cauldrons(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            val details = getTurtleItemDetail(0, true)
            turtle.place(Optional.empty()).awaitValue()
                .assertResult(true, message = "Used item on cauldron")
            val newDetails = getTurtleItemDetail(0, true)

            assertEquals("cc_polyglot:turtle_normal", newDetails["name"], "Still a turtle")
            assertNotEquals(details["nbt"], newDetails["nbt"], "Colour should have changed")
        }
    }

    /**
     * Checks turtles can use [VanillaDetailRegistries.ITEM_STACK] by getting details for a printed page.
     */
    @GameTest
    fun Item_detail_provider(helper: GameTestHelper) = helper.sequence {
        // Register a dummy provider for printout items
        thenExecute {
            VanillaDetailRegistries.ITEM_STACK.addProvider(
                object :
                    ComponentDetailProvider<PrintoutData>("printout", ModRegistry.DataComponents.PRINTOUT.get()) {
                    override fun provideComponentDetails(data: MutableMap<in String, Any>, component: PrintoutData) {
                        data["pages"] = component.pages()
                    }
                },
            )
        }
        thenOnComputer {
            val details = getTurtleItemDetail(detailed = true)
            assertEquals(mapOf("pages" to 1), details["printout"]) {
                "Printout information is returned (whole map is $details)"
            }
        }
    }

    /**
     * Advanced turtles resist all explosions but normal ones don't.
     */
    @GameTest
    fun Resists_explosions(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val pos = helper.absolutePos(BlockPos(2, 2, 2))
            val tnt = PrimedTnt(helper.level, pos.x + 0.5, pos.y + 1.0, pos.z + 0.5, null)
            tnt.fuse = 1
            helper.level.addFreshEntity(tnt)
        }
        thenWaitUntil { helper.assertEntityNotPresent(EntityType.TNT) }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_ADVANCED.get(), BlockPos(2, 2, 2))
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 1))
        }
    }

    /**
     * Turtles resist mob explosions
     */
    @GameTest
    fun Resists_entity_explosions(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.getEntity(EntityType.CREEPER).ignite() }
        thenWaitUntil { helper.assertEntityNotPresent(EntityType.CREEPER) }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_ADVANCED.get(), BlockPos(2, 2, 2))
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 1))
        }
    }

    /**
     * Test calling `turtle.drop` into an inventory.
     */
    @GameTest
    fun Drop_into_chest(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        val chest = BlockPos(2, 2, 3)

        thenOnComputer {
            turtle.drop(Optional.of(32)).awaitValue()
                .assertResult(true, message = "Could not drop items")
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Blocks.DIRT, 32), ItemStack.EMPTY, ItemStack(Blocks.DIRT, 32)))
            helper.assertContainerExactly(chest, listOf(ItemStack(Blocks.DIRT, 48)))
        }
    }

    /**
     * Test calling `turtle.drop` into an entity with an inventory
     */
    @GameTest
    fun Drop_into_entity(helper: GameTestHelper) = helper.sequence {
        // When running /test runthis, the previous items pop from the chest. Remove them first!
        thenExecute { for (it in helper.getEntities(EntityType.ITEM)) it.discard() }

        thenOnComputer {
            turtle.drop(Optional.of(32)).awaitValue()
                .assertResult(true, message = "Could not drop items")
        }
        thenExecute {
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(Blocks.DIRT, 32)))
            helper.assertContainerExactly(helper.getEntity(EntityType.CHEST_MINECART), listOf(ItemStack(Blocks.DIRT, 48)))
            helper.assertEntityNotPresent(EntityType.ITEM)
        }
    }

    /**
     * Nothing burns by itself: `turtle.burn()` lights one item from the burner, and its energy comes in over its burn
     * time at the burn rate (a coal: 8000 FE at 50 FE per tick, 160 ticks). The turtle's commands and other computers
     * run meanwhile, and a second item only lights once the first is out.
     *
     * @see [#118](https://github.com/average-web-dev/CC-Polyglot/issues/118)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Burner_burns_over_time(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        var lit = 0L

        thenOnComputer {
            assertEquals(1, fillBurner(1), "One coal into the burner")
            assertEquals(0, turtle.energy)
        }
        thenIdle(10)
        thenOnComputer {
            assertEquals(0, turtle.energy, "Nothing burns unasked")
            val energy = context.executeMainThreadTask {
                lit = helper.level.gameTime
                turtle.burn()
            }.awaitValue()
            assertEquals(COAL_ENERGY.toLong(), (energy as Number).toLong(), "The coal's energy")
            assertFails("ERR_TURTLE_BUSY", "The burner is burning") { burn() }
            turtle.turnLeft().awaitValue().assertResult(true, message = "The turtle's commands run while it burns")
        }
        thenOnComputer("other") {
            turtle.turnLeft().awaitValue().assertResult(true, message = "Other computers run while it burns")
        }
        thenExecute {
            val burner = helper.burnerAt(turtlePos)
            assertNotNull(burner.flame, "Still burning")
            assertTrue(helper.turtleAt(turtlePos).energyLevel in 1..<COAL_ENERGY, "Part of the energy came in")
            assertTrue(burner.item.isEmpty, "The coal left the slot")
        }
        thenWaitUntil {
            if (helper.turtleAt(turtlePos).energyLevel != COAL_ENERGY) throw GameTestAssertException("Still burning")
            val took = helper.level.gameTime - lit
            assertTrue(took in 159..163, "The coal burnt for $took ticks")
            assertNull(helper.burnerAt(turtlePos).flame, "The flame is out")
        }
        thenOnComputer {
            context.executeMainThreadTask { turtle.select(1) }.await()
            assertEquals(1, fillBurner(1))
            assertEquals(BLAZE_ROD_ENERGY.toLong(), burn(), "The blaze rod lights")
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.COAL), ItemStack(Items.BLAZE_ROD)))
        }
    }

    /**
     * A fuel that stays in the burner (like Blood Magic's Lava Crystal) burns again and again: its burn time is asked
     * as a furnace asks (NeoForge: for smelting) once per item, and the item it leaves stays in the burner (#99). Each
     * flame reports `turtle_burnt` when it is out.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Burner_reusable(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        val crystal = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "fuel_crystal"))
        val energy = 200 * Config.turtleFuelToEnergyFactor

        thenOnComputer {
            assertEquals(1, fillBurner(1))
            repeat(3) {
                assertEquals(energy.toLong(), burn(), "Burn ${it + 1}")
                val event = pullEvent("turtle_burnt")
                assertEquals("cctest:fuel_crystal", event[1])
                assertEquals(energy.toLong(), (event[2] as Number).toLong())
                assertEquals("burner", event[3])
            }
            assertEquals(3 * energy, turtle.energy)
        }
        thenExecute {
            assertThat("The crystal stays in the burner", helper.burnerAt(turtlePos).item, isStack(crystal, 1))
            helper.assertContainerExactly(turtlePos, listOf())
        }
        thenOnComputer { assertEquals(1, emptyBurner(), "Take the crystal back") }
        thenExecute { helper.assertContainerExactly(turtlePos, listOf(ItemStack(crystal))) }
    }

    /**
     * The burner takes no item that is neither fuel nor holds energy, and an empty burner does not light.
     */
    @GameTest
    fun Burner_fail(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)

        thenOnComputer {
            assertFails("ERR_TURTLE_NOT_FUEL", "Items not combustible") { fillBurner(null) }
            assertFails("ERR_TURTLE_NOT_FUEL", "The burner is empty") { burn() }
            assertEquals(0, turtle.energy)
        }
        thenExecute {
            helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.DIRT, 32)))
            assertTrue(helper.burnerAt(turtlePos).item.isEmpty)
        }
    }

    /**
     * A bucket of lava burns in the burner and leaves its empty bucket there.
     */
    @GameTest
    fun Burner_container(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)

        thenOnComputer {
            assertEquals(1, fillBurner(null))
            assertEquals(LAVA_BUCKET_ENERGY.toLong(), burn())
        }
        thenExecute {
            assertThat("The empty bucket stays in the burner", helper.burnerAt(turtlePos).item, isStack(Items.BUCKET, 1))
            assertEquals(ResourceLocation.withDefaultNamespace("lava_bucket"), helper.burnerAt(turtlePos).flame?.fuel())
        }
        thenOnComputer { assertEquals(1, emptyBurner()) }
        thenExecute { helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.BUCKET))) }
    }

    /**
     * A broken turtle keeps its burner and the flame in it (as the item, which does not burn, #134), and the flame
     * burns on once the turtle is placed again.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Burner_survives_breaking(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        var item = ItemStack.EMPTY

        thenOnComputer {
            assertEquals(1, fillBurner(null))
            burn()
        }
        thenIdle(20)
        thenExecute {
            val energy = helper.turtleAt(turtlePos).energyLevel
            assertTrue(energy in 1..<COAL_ENERGY, "Part of the coal burnt")
            helper.level.destroyBlock(helper.absolutePos(turtlePos), true)

            val drops = helper.getEntities(EntityType.ITEM).filter { it.item.`is`(ModRegistry.Items.TURTLE_NORMAL.get()) }
            assertEquals(1, drops.size, "The turtle dropped")
            item = drops[0].item.copy()
            for (it in helper.getEntities(EntityType.ITEM)) it.discard()

            val flame = item.get(ModRegistry.DataComponents.TURTLE_BURNER.get())?.flame()?.orElse(null)
            assertNotNull(flame, "The item keeps the flame")
            assertEquals((COAL_ENERGY - energy).toLong(), flame!!.energyLeft(), "The item keeps what is left to burn")
            assertEquals(energy, item.get(ModRegistry.DataComponents.FUEL.get()), "The item keeps the energy")
        }
        thenIdle(10)
        thenExecute {
            helper.placeItemAt(item, BlockPos(2, 0, 2), Direction.UP)
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), turtlePos)
            assertNotNull(helper.burnerAt(turtlePos).flame, "The placed turtle burns on")
        }
        thenWaitUntil {
            if (helper.turtleAt(turtlePos).energyLevel != COAL_ENERGY) throw GameTestAssertException("Still burning")
        }
    }

    /**
     * An item holding energy in the burner is discharged into the turtle or charged from it as the burner's mode says,
     * at the turtle's charge and discharge rates; it does not burn.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "turtle_burner_modes")
    fun Burner_modes(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)

        thenExecute {
            helper.overrideConfig(Config::turtleMaxChargeRate, 1000)
            helper.overrideConfig(Config::turtleMaxDischargeRate, 500)
            val battery = StackReference(ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "battery"))))
            assertEquals(10_000, PlatformHelper.get().getEnergyStorage(battery)!!.receiveEnergy(10_000, false), "Fill the battery")
            helper.turtleAt(turtlePos).inventory.setItem(0, battery.stack)
        }
        thenOnComputer {
            assertEquals(1, fillBurner(null), "A battery goes into the burner")
            assertFails("ERR_TURTLE_NOT_FUEL", "Items not combustible") { burn() }
        }
        thenIdle(5)
        thenExecute { assertEquals(20_000, helper.turtleAt(turtlePos).energyLevel, "Nothing moves while the mode is off") }
        thenOnComputer { setBurnerMode("discharge") }
        thenIdle(3)
        thenExecute {
            val energy = helper.turtleAt(turtlePos).energyLevel
            assertTrue(energy in 21_000..<30_000, "Discharged at the turtle's charge rate (energy $energy)")
        }
        thenWaitUntil { helper.assertValueEqual(helper.turtleAt(turtlePos).energyLevel, 30_000, "energy") }
        thenExecute { assertEquals(0L, helper.burnerEnergy(turtlePos), "The battery is empty") }
        thenOnComputer { setBurnerMode("charge") }
        thenWaitUntil { helper.assertValueEqual(helper.burnerEnergy(turtlePos), 10_000L, "the battery's energy") }
        thenExecute { assertEquals(20_000, helper.turtleAt(turtlePos).energyLevel) }
    }

    /**
     * An equipped tank burns lava in the burner, one flame at a time, or feeds it a millibucket at a time until the
     * turtle is full (`turtle_test.burner_tank_feed.ts`).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "turtle_burner_tank_feed")
    fun Burner_tank_feed(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtleBurnRate, 100)
            helper.overrideConfig(Config::turtleEnergyCapacity, 3000)
        }
        thenComputerOk()
        thenExecute {
            val tank = helper.turtleAt(BlockPos(2, 2, 2)).getUpgradeHandle(TurtleSide.LEFT)!!.item
            assertEquals(1970, tank.get(ModRegistry.DataComponents.TANK_CONTENTS.get())?.amount(), "What the burner did not take")
        }
    }

    /**
     * The turtle's screen: shift-clicking puts fuel into the burner first (the rest and other items into the turtle's
     * inventory) and takes it out into the player's inventory; the menu reports the energy and the flame.
     */
    @GameTest
    fun Burner_screen(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2)) as TurtleBrain
            val player = helper.makeMockPlayer(GameType.SURVIVAL)
            val menu = TurtleMenu.ofBrain(0, player.inventory, turtle)
            // Player inventory slot 9 + n is the menu's slot 16 + n; the burner is the menu's slot 54.
            player.inventory.setItem(9, ItemStack(Items.COAL, 10))
            player.inventory.setItem(10, ItemStack(Items.DIRT, 5))
            player.inventory.setItem(11, ItemStack(Items.COAL, 60))

            menu.quickMoveStack(player, 16)
            assertEquals(Items.COAL, turtle.burner.item.item, "Coal goes into the burner")
            assertEquals(10, turtle.burner.item.count)
            menu.quickMoveStack(player, 17)
            assertEquals(Items.DIRT, turtle.inventory.getItem(0).item, "Dirt goes into the turtle's inventory")
            assertTrue(turtle.burner.item.`is`(Items.COAL), "The burner keeps its coal")
            menu.quickMoveStack(player, 18)
            assertEquals(64, turtle.burner.item.count, "The burner is filled up")
            assertEquals(6, turtle.inventory.getItem(1).count, "The rest goes into the turtle's inventory")
            assertFalse(menu.getSlot(54).mayPlace(ItemStack(Items.DIRT)), "The burner takes no dirt")

            assertEquals(20_000, menu.energy)
            assertEquals(turtle.energyCapacity, menu.energyCapacity)
            assertEquals(0f, menu.flame, "No flame yet")
            assertEquals(COAL_ENERGY.toLong(), turtle.burner.light())
            assertEquals(1f, menu.flame, "A new flame")

            menu.quickMoveStack(player, 54)
            assertTrue(turtle.burner.item.isEmpty, "The burner is emptied into the player's inventory")
            assertEquals(63, player.inventory.countItem(Items.COAL))
        }
    }

    /**
     * Hoppers and pipes reach the turtle's inventory, never its burner.
     */
    @GameTest
    fun Burner_not_from_hopper(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        thenWaitUntil { helper.assertContainerExactly(turtlePos, listOf(ItemStack(Items.COAL))) }
        thenExecute { assertTrue(helper.burnerAt(turtlePos).item.isEmpty, "The burner stays empty") }
    }

    /**
     * Test moving a turtle forwards preserves the turtle's inventory.
     *
     * @see [#1276](https://github.com/cc-tweaked/CC-Tweaked/pull/1276)
     */
    @GameTest
    fun Move_preserves_state(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().awaitValue().assertResult(true, message = "Turtle moved forward") }
        thenExecute {
            helper.assertContainerExactly(BlockPos(2, 2, 3), listOf(ItemStack(Items.DIRT, 32)))

            val turtle = helper.getBlockEntity(BlockPos(2, 2, 3), ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            assertEquals(1, turtle.computerID)
            assertEquals("turtle_test.move_preserves_state", turtle.label)
            assertEquals(48000 - Config.turtleEnergyPerMovement, turtle.access.energyLevel, "One move from the 48,000 FE it started with")

            helper.assertEntityNotPresent(EntityType.ITEM)
        }
    }

    /**
     * Test turtles are not obstructed by plants and instead replace them.
     */
    @GameTest
    fun Move_replace(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().awaitValue().assertResult(true, message = "Turtle moved forward") }
        thenExecute { helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 3)) }
    }

    /**
     * Test turtles become waterlogged when moving through liquid.
     */
    @GameTest
    fun Move_water(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.forward().awaitValue().assertResult(true, message = "Turtle moved forward") }
        thenExecute {
            // Assert we're waterlogged.
            helper.assertBlockHas(BlockPos(2, 2, 2), WaterloggableHelpers.WATERLOGGED, true)
        }
        thenOnComputer { turtle.forward().awaitValue().assertResult(true, message = "Turtle moved forward") }
        thenExecute {
            // Assert we're no longer waterlogged and we've left a source block.
            helper.assertBlockIs(BlockPos(2, 2, 2)) { it.block == Blocks.WATER && it.fluidState.isSource }
            helper.assertBlockHas(BlockPos(2, 2, 3), WaterloggableHelpers.WATERLOGGED, false)
        }
    }

    /**
     * Test turtles can't move through solid blocks.
     */
    @GameTest
    fun Move_obstruct(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { assertFails("ERR_TURTLE_OBSTRUCTED", "Movement obstructed") { turtle.forward().awaitValue() } }
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 2))
            helper.assertBlockPresent(Blocks.DIRT, BlockPos(2, 2, 3))
        }
    }

    /**
     * Test turtles can push entities.
     */
    @GameTest
    fun Move_push_entity(helper: GameTestHelper) = helper.sequence {
        thenOnComputer { turtle.up().awaitValue().assertResult(true) }
        thenIdle(9)
        thenExecute {
            // The turtle has moved up
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 3, 2))

            // As has the villager
            val pos = BlockPos(2, 4, 2)
            helper.assertEntityPresent(EntityType.VILLAGER, pos)

            val villager = helper.getEntity(EntityType.VILLAGER)
            val expectedY = helper.absolutePos(pos).y - 0.125
            if (villager.y < expectedY) helper.fail("Expected villager at y>=$expectedY, but at ${villager.y}", pos)
        }
    }

    /**
     * Test a turtle can attack an entity and capture its drops.
     */
    @GameTest
    fun Attack_entity(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        thenOnComputer {
            turtle.attack(Optional.empty()).awaitValue().assertResult(true, message = "Attacked entity")
        }
        thenExecute {
            helper.assertEntityNotPresent(EntityType.SHEEP)
            val count = helper.getBlockEntity(turtlePos, ModRegistry.BlockEntities.TURTLE_NORMAL.get())
                .countItem(Items.WHITE_WOOL)
            if (count == 0) helper.fail("Expected turtle to have white wool", turtlePos)
        }
    }

    /**
     * Test a turtle can be destroyed while performing an action.
     *
     * @see [#585](https://github.com/cc-tweaked/CC-Tweaked/issues/585)
     */
    @GameTest
    fun Attack_entity_destroy(helper: GameTestHelper) = helper.sequence {
        thenStartComputer { turtle.attack(Optional.empty()) }
        thenWaitUntil { helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 2)) }
    }

    /**
     * Ensure a turtle never sees itself as a peripheral.
     *
     * @see <https://github.com/dan200/ComputerCraft/issues/131>
     */
    @GameTest
    fun No_ghost_peripheral(helper: GameTestHelper) = helper.sequence {
        val events = mutableListOf<String>()
        thenOnComputer {
            for (i in 0 until 3) {
                if ((i % 2) == 0) turtle.up() else turtle.down()

                do {
                    val event = pullEvent()[0] as String
                    events.add(event)
                } while (event != "task_complete")
            }
        }
    }

    /**
     * Ensure a turtle attaches and detaches peripherals as it moves.
     */
    @GameTest
    fun Peripheral_change(helper: GameTestHelper) = helper.sequence {
        val testInfo = (helper as GameTestHelperAccessor).testInfo as GameTestInfoAccessor

        val events = CopyOnWriteArrayList<String>()
        var running = false
        thenStartComputer("listen") {
            running = true
            while (true) {
                val event = pullEvent()
                TestHooks.LOG.info("[{}] Got event {} at tick {}", testInfo, event[0], testInfo.`cc_polyglot$getTick`())
                if (event[0] == "peripheral" || event[0] == "peripheral_detach") {
                    // The device ids are assigned at run time: the old device goes, a new one comes.
                    events.add(event[0] as String)
                }
            }
        }
        thenOnComputer("turtle") {
            while (!running) sleep(10.milliseconds)

            turtle.forward().awaitValue().assertResult(true, message = "Moved turtle forward")
            turtle.back().awaitValue().assertResult(true, message = "Moved turtle forward")
            TestHooks.LOG.info("[{}] Finished turtle at {}", testInfo, testInfo.`cc_polyglot$getTick`())
        }
        thenWaitUntil {
            val expected = listOf("peripheral_detach", "peripheral")

            if (events != expected) helper.fail("Expected $expected, but received $events")
        }
    }

    /**
     * A JS program's `turtle.forward()` suspends until the standard `task_complete` event, and returns a `Result`.
     *
     * @see [average-web-dev/CC-Polyglot#15](https://github.com/average-web-dev/CC-Polyglot/issues/15)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Move_task_complete(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 2))
            helper.assertBlockPresent(Blocks.DIRT, BlockPos(2, 2, 3))
        }
    }

    /**
     * `require('turtle/promises')` returns promises settled through `task_complete`, `async.unwrap`/`async.run` bridge
     * the blocking and the promise style, and the blocking form throws a clear error inside async code without running
     * (the turtle ends where [Move_task_complete] leaves it).
     *
     * @see [average-web-dev/CC-Polyglot#35](https://github.com/average-web-dev/CC-Polyglot/issues/35)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Move_promises(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 2))
            helper.assertBlockPresent(Blocks.DIRT, BlockPos(2, 2, 3))
        }
    }

    /**
     * Timers and redstone events are dispatched to a JS program's listeners while a turtle command waits for a move
     * to finish animating.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Move_dispatches_events(helper: GameTestHelper) = helper.sequence {
        // The turtle has made its first move, and is now waiting for its animation to finish.
        thenComputerOk(marker = "moving")
        thenExecute { helper.setBlock(BlockPos(1, 2, 2), Blocks.REDSTONE_BLOCK) }
        thenComputerOk()
        thenExecute { helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 3)) }
    }

    /**
     * A shulker box equipped on a turtle is a `turtle_equipment` device (an `inventory`) that moves items between the box
     * and the turtle, and keeps its contents (the equipped item) when it is unequipped and equipped again
     * (`turtle_test.storage_push_pull.ts`).
     *
     * @see [#86](https://github.com/average-web-dev/CC-Polyglot/issues/86)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Storage_push_pull(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2))
            assertThat("Pushed into slot 5", turtle.inventory.getItem(4), isStack(Items.DIRT, 10))
            assertThat("Pushed into slot 6", turtle.inventory.getItem(5), isStack(Items.DIRT, 22))

            val contents = turtle.getUpgradeHandle(TurtleSide.LEFT)!!.item.get(DataComponents.CONTAINER)
            assertEquals(0, contents?.nonEmptyItems()?.count() ?: 0, "The box is empty")
        }
    }

    /**
     * A multi-tank equipped on a turtle holds water and lava side by side, burns the lava, fills a bucket with its first fluid and keeps
     * its fluids when it is unequipped (`turtle_test.multi_tank.ts`).
     *
     * @see [#104](https://github.com/average-web-dev/CC-Polyglot/issues/104)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Multi_tank(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val item = helper.turtleAt(BlockPos(2, 2, 2)).getUpgradeHandle(TurtleSide.LEFT)!!.item
            assertEquals(listOf(TankContents.of(Fluids.LAVA, 900)), MultiTankContents.get(item).fluids())
        }
    }

    /**
     * A multi-tank is a fluid container with a tank per fluid on both loaders: up to eight fluids, 8000 mB in all.
     *
     * @see [#104](https://github.com/average-web-dev/CC-Polyglot/issues/104)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Multi_tank_fluid_container(helper: GameTestHelper) = helper.immediate {
        val tank = object : PlatformHelper.ItemReference {
            var item = ItemStack(ModRegistry.Items.MULTI_TANK.get())
            override fun get() = item
            override fun set(stack: ItemStack) {
                item = stack
            }
        }
        val fluids = PlatformHelper.get().getFluidContainer(tank)!!
        assertEquals(8000L, fluids.capacity())
        assertEquals(1000L, fluids.insert(Fluids.WATER, 1000, false))
        assertEquals(7000L, fluids.insert(Fluids.LAVA, 9000, false), "Lava up to the room left")
        assertEquals(0L, fluids.insert(Fluids.WATER, 1, false), "Full")
        assertEquals(
            listOf(FluidContainer.Amount(Fluids.WATER, 1000), FluidContainer.Amount(Fluids.LAVA, 7000)),
            fluids.tanks().filter { !it.isEmpty },
        )

        assertEquals(FluidContainer.Amount(Fluids.LAVA, 500), fluids.extract(Fluids.LAVA, 500, false))
        assertEquals(FluidContainer.Amount(Fluids.WATER, 1000), fluids.extract(null, 2000, false), "Any fluid: the first")
        assertEquals(listOf(TankContents.of(Fluids.LAVA, 6500)), MultiTankContents.get(tank.item).fluids())

        val upgrade = TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(ModRegistry.Items.MULTI_TANK.get()))
        assertEquals(ModRegistry.TurtleUpgradeTypes.EQUIPMENT.get(), upgrade?.upgrade()?.type, "A multi-tank is turtle equipment")
    }

    /**
     * A tank equipped on a turtle is a `turtle_equipment` device (a `fluid_storage`) that pumps and pours fluids from and into the world, a
     * cauldron and buckets, burns lava as fuel, and keeps its fluid (the equipped item) when it is unequipped and
     * equipped again (`turtle_test.tank_pump_pour.ts`).
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT, batch = "turtle_tank_pump_pour")
    fun Tank_pump_pour(helper: GameTestHelper) = helper.sequence {
        // A bucket of lava burns within a tick.
        thenExecute { helper.overrideConfig(Config::turtleBurnRate, 100_000) }
        thenComputerOk()
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2))
            val contents = turtle.getUpgradeHandle(TurtleSide.LEFT)!!.item.get(ModRegistry.DataComponents.TANK_CONTENTS.get())
            assertEquals(Fluids.WATER, contents?.fluid(), "The tank holds water")
            assertEquals(1000, contents?.amount(), "The tank holds a bucket")

            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 1))
            helper.assertBlockPresent(Blocks.CAULDRON, BlockPos(2, 3, 2))
            assertTrue(turtle.energyLevel > 0, "The lava was burnt")
        }
    }

    /**
     * A bucket equipped on a turtle is a tank of 1000 mB that stays the same device when filling it swaps the item:
     * one type and id, no detach / attach, the wrapped device works on.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Bucket_equipment(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2))
            assertEquals(Items.BUCKET, turtle.getUpgradeHandle(TurtleSide.LEFT)!!.item.item, "The bucket is empty again")
            helper.assertBlockPresent(Blocks.WATER, BlockPos(2, 2, 1))
        }
    }

    /**
     * A turtle places a tank like any block item and digs it back: the tank keeps its water both ways, and placed it is
     * a fluid storage.
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest
    fun Tank_place_and_dig(helper: GameTestHelper) = helper.sequence {
        val water = TankContents.of(Fluids.WATER, 3000)
        thenExecute {
            val tank = ItemStack(ModRegistry.Items.TANK.get())
            TankContents.set(tank, water)
            helper.getToolTurtle().inventory.setItem(0, tank)
        }
        thenOnComputer { turtle.place(Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            assertEquals(water, helper.getBlockEntity(TOOL_FRONT, ModRegistry.BlockEntities.TANK.get()).contents, "The placed tank keeps its water")
            val fluids = PlatformHelper.get().getFluidContainer(helper.level, helper.absolutePos(TOOL_FRONT), Direction.UP)
            assertEquals(listOf(FluidContainer.Amount(Fluids.WATER, 3000)), fluids?.tanks(), "The placed tank is a fluid storage")
            assertTrue(helper.getToolTurtle().inventory.getItem(0).isEmpty, "The tank left the inventory")
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
            val item = helper.getToolTurtle().inventory.getItem(0)
            assertEquals(ModRegistry.Items.TANK.get(), item.item, "The tank was dug")
            assertEquals(water, TankContents.get(item), "The dug tank keeps its water")
        }
    }

    /**
     * A bucket fills a placed tank and empties it again, and a comparator reads how full it is.
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Tank_bucket_and_comparator(helper: GameTestHelper) = helper.sequence {
        val tankPos = BlockPos(2, 2, 2)
        val comparatorPos = BlockPos(2, 2, 3)
        val player by lazy { helper.makeMockPlayer(GameType.SURVIVAL) }
        fun useBucket(bucket: ItemStack) {
            player.setItemInHand(InteractionHand.MAIN_HAND, bucket)
            val pos = helper.absolutePos(tankPos)
            helper.getBlockState(tankPos).useItemOn(bucket, helper.level, player, InteractionHand.MAIN_HAND, BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))
        }
        fun comparatorOutput() = helper.getBlockEntity<ComparatorBlockEntity>(comparatorPos).outputSignal

        thenExecute {
            helper.setBlock(tankPos, ModRegistry.Blocks.TANK.get())
            helper.setBlock(comparatorPos, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH))
            useBucket(ItemStack(Items.WATER_BUCKET))
            assertEquals(Items.BUCKET, player.mainHandItem.item, "The bucket was emptied")
            assertEquals(TankContents.of(Fluids.WATER, 1000), helper.getBlockEntity(tankPos, ModRegistry.BlockEntities.TANK.get()).contents, "The tank holds a bucket")
        }
        thenWaitUntil { helper.assertValueEqual(comparatorOutput(), 2, "comparator signal of a tank holding a bucket") }
        thenExecute {
            useBucket(ItemStack(Items.BUCKET))
            assertEquals(Items.WATER_BUCKET, player.mainHandItem.item, "The bucket was filled")
            assertTrue(helper.getBlockEntity(tankPos, ModRegistry.BlockEntities.TANK.get()).contents.isEmpty, "The tank is empty")
        }
        thenWaitUntil { helper.assertValueEqual(comparatorOutput(), 0, "comparator signal of an empty tank") }
    }

    /**
     * Placed tanks are `fluid_storage` devices of 8000 mB that move water between them (`turtle_test.tank_fluid_storage.ts`).
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Tank_fluid_storage(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            assertEquals(TankContents.of(Fluids.WATER, 2000), helper.getBlockEntity(BlockPos(1, 2, 2), ModRegistry.BlockEntities.TANK.get()).contents)
            assertEquals(TankContents.of(Fluids.WATER, 1000), helper.getBlockEntity(BlockPos(3, 2, 2), ModRegistry.BlockEntities.TANK.get()).contents)
        }
    }

    /**
     * Tanks equipped on a turtle are reached from outside (`turtle_test.tank_fluid_exchange.ts` sets the rates): blocks
     * fill and drain them through the turtle's sides, each tank at its own rate per side, and a bucket fills and empties
     * them without rates. The rates go back to the defaults when a tank is equipped again.
     *
     * @see [#120](https://github.com/average-web-dev/CC-Polyglot/issues/120)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Tank_fluid_exchange(helper: GameTestHelper) = helper.sequence {
        val turtlePos = BlockPos(2, 2, 2)
        fun turtle() = helper.turtleAt(turtlePos) as TurtleAccessInternal
        fun side(dir: Direction) = PlatformHelper.get().getFluidContainer(helper.level, helper.absolutePos(turtlePos), dir)!!
        fun water(side: TurtleSide) = TankContents.get(turtle().getUpgradeHandle(side)!!.item).amount()

        thenComputerOk()
        thenExecute {
            assertEquals(TankContents.of(Fluids.WATER, 2300), helper.getBlockEntity(BlockPos(2, 2, 1), ModRegistry.BlockEntities.TANK.get()).contents, "The tank in front after absorbing and transferring")
            assertEquals(700, water(TurtleSide.LEFT))

            assertEquals(250L, side(Direction.UP).extract(Fluids.WATER, 1000, false).amount(), "Drained at the left tank's top rate")
            assertEquals(0L, side(Direction.NORTH).extract(Fluids.WATER, 1000, false).amount(), "The front drains nothing")
            assertEquals(450, water(TurtleSide.LEFT))

            assertEquals(1000L, side(Direction.NORTH).insert(Fluids.WATER, 5000, false), "Filled at the maximum rate, not into the closed right tank")
            assertEquals(1450, water(TurtleSide.LEFT))
            assertEquals(0, water(TurtleSide.RIGHT))

            assertEquals(400L, side(Direction.DOWN).insert(Fluids.WATER, 400, false), "The left tank's bottom is closed")
            assertEquals(1450, water(TurtleSide.LEFT))
            assertEquals(400, water(TurtleSide.RIGHT))

            val player = helper.makeMockPlayer(GameType.SURVIVAL)
            fun useBucket(bucket: ItemStack) {
                player.setItemInHand(InteractionHand.MAIN_HAND, bucket)
                val pos = helper.absolutePos(turtlePos)
                helper.getBlockState(turtlePos).useItemOn(bucket, helper.level, player, InteractionHand.MAIN_HAND, BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))
            }
            useBucket(ItemStack(Items.BUCKET))
            assertEquals(Items.WATER_BUCKET, player.mainHandItem.item, "The bucket was filled")
            assertEquals(450, water(TurtleSide.LEFT))
            useBucket(ItemStack(Items.WATER_BUCKET))
            assertEquals(Items.BUCKET, player.mainHandItem.item, "The bucket was emptied")
            assertEquals(1450, water(TurtleSide.LEFT))

            val left = turtle().getUpgradeWithData(TurtleSide.LEFT)
            turtle().setUpgrade(TurtleSide.LEFT, null)
            turtle().setUpgrade(TurtleSide.LEFT, left)
            assertEquals(0, turtle().getFluidDrainRate(TurtleSide.LEFT, ComputerSide.TOP), "The rates are reset when equipped again")
            assertEquals(0L, side(Direction.UP).extract(Fluids.WATER, 1000, false).amount(), "The top drains nothing again")
        }
    }

    /**
     * An equipped item is addressed and behaves like its placed counterpart: one program runs the same steps against
     * the placed shulker box, tank and storage block and against the equipped box, tank and battery.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Equipment_parity(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /**
     * A battery equipped on a turtle is a `turtle_equipment` device (an `energy_storage`) and part of the turtle's
     * energy: the turtle fills it to its fill ratio, and it keeps its charge when it is unequipped and equipped again
     * (`turtle_test.battery_refuel.ts`).
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     * @see [#133](https://github.com/average-web-dev/CC-Polyglot/issues/133)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Battery_refuel(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2))
            assertEquals(2000, turtle.energyLevel, "The turtle's energy with the battery's")
        }
    }

    /**
     * Equipped items moving things into themselves keep them (#124): the box's items, the tank's fluid and the
     * battery's energy, also in the item that is saved.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Equipment_moves_into_itself(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val turtle = helper.turtleAt(BlockPos(2, 2, 2))
            val box = turtle.inventory.getItem(5).get(DataComponents.CONTAINER)
            assertEquals(32, box?.nonEmptyItems()?.sumOf { it.count } ?: 0, "The unequipped box still holds the dirt")
            val tank = turtle.getUpgradeHandle(TurtleSide.RIGHT)!!.item.get(ModRegistry.DataComponents.TANK_CONTENTS.get())
            assertEquals(1000, tank?.amount() ?: 0, "The tank still holds the lava")
        }
    }

    /**
     * `moveItems` moves items between the slots of one inventory, the same for a placed chest and an equipped box, and
     * the box keeps what it moved.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Move_items(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val box = helper.turtleAt(BlockPos(2, 2, 2)).inventory.getItem(4).get(DataComponents.CONTAINER)
            val contents = box?.stream()?.toList()?.take(3)?.map { "${BuiltInRegistries.ITEM.getKey(it.item)} ${it.count}" }
            assertEquals(listOf("minecraft:dirt 64", "minecraft:dirt 16", "minecraft:cobblestone 5"), contents, "The box's contents")
        }
    }

    /**
     * An equipped battery adds its rates to the turtle's, an energy tool does not
     * (`turtle_test.equipment_energy_rate.ts`); a side takes the summed rate, and the rate a script sets for a side
     * caps that side.
     *
     * @see [#133](https://github.com/average-web-dev/CC-Polyglot/issues/133)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Equipment_energy_rate(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            val pos = BlockPos(2, 2, 2)
            val turtle = helper.turtleAt(pos) as TurtleAccessInternal
            assertEquals(9000, turtle.energyLevel)
            val top = PlatformHelper.get().getEnergyStorage(helper.level, helper.absolutePos(pos), Direction.UP)!!
            assertEquals(4000, top.receiveEnergy(1_000_000, true), "A side takes the summed rate")
            turtle.setChargeRate(ComputerSide.TOP, 1000)
            assertEquals(1000, top.receiveEnergy(1_000_000, true), "The side's rate caps it")
            assertEquals(1000, top.receiveEnergy(1_000_000, false))
            assertEquals(10_000, turtle.energyLevel)
        }
    }

    /**
     * A turtle as an item has its batteries' energy too: its capability shares a charge out by capacity, each store at
     * most at the turtle's rate in one call (a battery that shows no rate as well), and an energy tool does not count.
     *
     * @see [#133](https://github.com/average-web-dev/CC-Polyglot/issues/133)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Battery_turtle_item(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val registries = helper.level.registryAccess()
            fun item(id: String, energy: Int) = ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", id)))
                .also { EnergyDrillItem.energy.set(it, energy) }

            val stack = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            TurtleItem.setEnergy(stack, 1000)
            stack.set(ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get(), TurtleUpgrades.instance().get(registries, item("battery", 5000)))
            stack.set(ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get(), TurtleUpgrades.instance().get(registries, item("energy_drill", 5000)))
            val reference = StackReference(stack)
            val energy = PlatformHelper.get().getEnergyStorage(reference)!!
            assertEquals(6000, energy.energyStored, "Its own energy and the battery's, not the drill's")
            assertEquals(Config.turtleEnergyCapacity + 10_000L, energy.maxEnergyStored)

            // The shares by capacity are 3902 and 97; the turtle's own store takes at most 2000, so the battery the rest.
            assertEquals(4000, energy.receiveEnergy(1_000_000, false), "Each store at most at the turtle's rate")
            assertEquals(3000, reference.stack.get(ModRegistry.DataComponents.FUEL.get()), "The turtle's own energy")
            assertEquals(7000, EnergyDrillItem.energy.get(TurtleItem.getBattery(reference.stack, TurtleSide.LEFT)), "The battery's")
            val drill = TurtleItem.getUpgradeWithData(reference.stack, TurtleSide.RIGHT)!!.getUpgradeItem()
            assertEquals(5000, EnergyDrillItem.energy.get(drill), "The drill's is left alone")
        }
    }

    /**
     * A turtle as an item holds energy: a charger (here a test battery) charges and empties it at the placed
     * turtle's rates, per kind of turtle; a stack of turtles holds none, as its energy would be split.
     */
    @GameTest(template = Structures.DEFAULT, batch = "turtle_item_energy")
    fun Item_energy(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtleMaxChargeRate, 300)
            helper.overrideConfig(Config::turtleMaxDischargeRate, 200)
            helper.overrideConfig(Config::advancedTurtleMaxChargeRate, 700)
        }
        thenExecute {
            val battery = StackReference(ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "battery"))))
            val cell = PlatformHelper.get().getEnergyStorage(battery)!!
            assertEquals(10_000, cell.receiveEnergy(10_000, false), "Fill the battery")

            val normal = StackReference(ItemStack(ModRegistry.Items.TURTLE_NORMAL.get()))
            val energy = PlatformHelper.get().getEnergyStorage(normal)!!
            assertEquals(300, EnergyHandle.move(cell, energy, Int.MAX_VALUE), "Charged at a normal turtle's rate")
            assertEquals(300, normal.stack.get(ModRegistry.DataComponents.FUEL.get()))
            assertEquals(200, EnergyHandle.move(energy, cell, Int.MAX_VALUE), "Emptied at its discharge rate")
            assertEquals(100, normal.stack.get(ModRegistry.DataComponents.FUEL.get()))

            val advanced = StackReference(ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get()))
            val advancedEnergy = PlatformHelper.get().getEnergyStorage(advanced)!!
            assertEquals(700, EnergyHandle.move(cell, advancedEnergy, Int.MAX_VALUE), "Charged at an advanced turtle's rate")

            val stack = StackReference(ItemStack(ModRegistry.Items.TURTLE_NORMAL.get(), 2))
            assertNull(PlatformHelper.get().getEnergyStorage(stack), "A stack of turtles holds no energy")
            assertTrue(
                normal.stack.`is`(CCPolyglotTags.Items.TURTLE_EQUIPMENT_EXCLUDED),
                "A turtle is no battery for another turtle",
            )
        }
    }

    /**
     * A turtle item shows the energy it holds (its `fuel` component) in its tooltip, out of its kind's capacity.
     */
    @GameTest(template = "default")
    fun Item_tooltip_energy(helper: GameTestHelper) = helper.immediate {
        fun energyLine(stack: ItemStack) = stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL)
            .map { it.contents }.filterIsInstance<TranslatableContents>().find { it.key == TurtleItem.ENERGY_TOOLTIP }

        val normal = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
        assertEquals(null, energyLine(normal), "No energy line without the component")
        normal.set(ModRegistry.DataComponents.FUEL.get(), 1234)
        assertEquals(listOf(1234, Config.turtleEnergyCapacity), energyLine(normal)?.args?.toList(), "Energy of a turtle")

        val advanced = ItemStack(ModRegistry.Items.TURTLE_ADVANCED.get())
        advanced.set(ModRegistry.DataComponents.FUEL.get(), 0)
        assertEquals(listOf(0, Config.advancedTurtleEnergyCapacity), energyLine(advanced)?.args?.toList(), "Energy of an advanced turtle")

        normal.set(ModRegistry.DataComponents.FUEL.get(), Config.turtleEnergyCapacity + 1000)
        assertEquals(listOf(Config.turtleEnergyCapacity, Config.turtleEnergyCapacity), energyLine(normal)?.args?.toList(), "Capped to the capacity")
    }

    /**
     * The mechanical hand flips a lever with an empty hand, as a player's right click does.
     */
    @GameTest
    fun Hand_uses_lever(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(TOOL_FRONT, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR))
        }
        thenOnComputer { turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { helper.assertBlockProperty(TOOL_FRONT, BlockStateProperties.POWERED, true) }
    }

    /**
     * A bucket in the hand fills from the water in front; the filled bucket takes its place.
     */
    @GameTest
    fun Hand_fills_bucket(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.WATER) }
        thenOnComputer { turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { assertEquals(Items.WATER_BUCKET, helper.getToolTurtle().inventory.getItem(0).item, "The filled bucket") }
    }

    /**
     * The hand only breaks what the selected item harvests: stone needs a pickaxe, which then wears.
     */
    @GameTest
    fun Hand_digs_with_item(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this item") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute { helper.getToolTurtle().inventory.setItem(0, ItemStack(Items.WOODEN_PICKAXE)) }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
            val inventory = helper.getToolTurtle().inventory
            assertEquals(1, inventory.getItem(0).damageValue, "The pickaxe wore")
            assertEquals(1, inventory.countItem(Items.COBBLESTONE), "The stone dropped cobblestone")
        }
    }

    /**
     * The hand hits with the selected item's attack damage: an iron sword deals 6, and wears.
     */
    @GameTest
    fun Hand_attacks_with_item(helper: GameTestHelper) = helper.sequence {
        lateinit var cow: Cow
        thenExecute { cow = helper.spawn(EntityType.COW, TOOL_FRONT) }
        thenOnComputer { turtle.attack(Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            assertEquals(cow.maxHealth - 6.0f, cow.health, 0.01f, "Health after the attack")
            assertEquals(1, helper.getToolTurtle().inventory.getItem(0).damageValue, "The sword wore")
        }
    }

    /**
     * The hand does not eat.
     */
    @GameTest
    fun Hand_refuses_food(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot eat or drink") { turtle.use(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute { assertEquals(4, helper.getToolTurtle().inventory.getItem(0).count, "No bread was eaten") }
    }

    /**
     * The hand refuses what one has to aim: a bow (and its arrow stays).
     */
    @GameTest
    fun Hand_refuses_aimed(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot aim with this item") { turtle.use(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute { assertEquals(1, helper.getToolTurtle().inventory.getItem(1).count, "The arrow is still there") }
    }

    /**
     * Without force the hand does not break netherrack with an empty hand; with force it does, as a player would, and
     * the netherrack drops nothing.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Hand_force_digs(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.NETHERRACK) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this item") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
            turtle.dig(Optional.empty(), Optional.of(TurtleAPI.DigOptions(true))).awaitValue().assertResult(true)
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
            helper.assertContainerEmpty(TOOL_TURTLE)
        }
    }

    /**
     * A tool upgrade cannot dig by force.
     */
    @GameTest
    fun Dig_force_needs_hand(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Only a mechanical hand can dig by force") { turtle.dig(Optional.empty(), Optional.of(TurtleAPI.DigOptions(true))).awaitValue() }
        }
        thenExecute { helper.assertBlockPresent(Blocks.STONE, TOOL_FRONT) }
    }

    /**
     * A brush in the hand brushes a suspicious block over real ticks until it is done.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Hand_brushes(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.SUSPICIOUS_SAND) }
        thenOnComputer { turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute { helper.assertBlockPresent(Blocks.SAND, TOOL_FRONT) }
    }

    /**
     * A shield held up over real ticks stays in its slot meanwhile.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Hand_use_keeps_inventory(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /**
     * The hand does not use the blocks of [CCPolyglotTags.Blocks.TURTLE_HAND_CANNOT_USE].
     */
    @GameTest
    fun Hand_cannot_use_denied(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.RESPAWN_ANCHOR) }
        thenOnComputer {
            turtle.use(Optional.empty(), Optional.empty()).awaitValue().assertResult(false, "Cannot use this block")
        }
    }

    /**
     * Sneaking skips the chest's own interaction: the dirt is placed against it, into the empty space in front.
     */
    @GameTest
    fun Hand_sneak_places(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(BlockPos(2, 2, 4), Blocks.CHEST) }
        thenOnComputer {
            turtle.use(Optional.empty(), Optional.of(TurtleAPI.UseOptions(true, null))).awaitValue().assertResult(true)
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.DIRT, TOOL_FRONT)
            assertEquals(1, helper.getToolTurtle().inventory.getItem(0).count, "One dirt was placed")
        }
    }

    /**
     * A shulker box crafted onto a turtle is equipped with its contents: the upgrade keeps the whole item.
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest(template = Structures.DEFAULT)
    fun Equipment_crafted_keeps_contents(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val box = ItemStack(Items.WHITE_SHULKER_BOX)
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIRT, 12))))

            val recipe = TurtleUpgradeRecipe(CraftingBookCategory.MISC)
            val input = CraftingInput.of(2, 1, listOf(box, ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())))
            val turtle = recipe.assemble(input, helper.level.registryAccess())
            assertFalse(turtle.isEmpty, "A turtle with a shulker box")

            val upgrade = TurtleItem.getUpgradeWithData(turtle, TurtleSide.RIGHT)
            assertEquals(ModRegistry.TurtleUpgradeTypes.EQUIPMENT.get(), upgrade?.upgrade()?.type, "The equipment upgrade")
            val contents = upgrade!!.getUpgradeItem().get(DataComponents.CONTAINER)
            assertEquals(12, contents?.nonEmptyItems()?.sumOf { it.count }, "The box keeps its dirt")
        }
    }

    /**
     * A turtle equips one item of a stack of `cctest:energy_cell`s, which then keeps its own charge.
     *
     * @see [#81](https://github.com/average-web-dev/CC-Polyglot/issues/81)
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Equip_from_stack(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            assertEquals(2000, helper.turtleAt(BlockPos(2, 2, 2)).energyLevel, "The turtle's energy with the cell's")
        }
    }

    /**
     * Crafting a turtle with a stack of capability items equips a single one.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Equipment_crafted_from_stack(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val cell = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "energy_cell"))
            val recipe = TurtleUpgradeRecipe(CraftingBookCategory.MISC)
            val input = CraftingInput.of(2, 1, listOf(ItemStack(cell, 2), ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())))
            val turtle = recipe.assemble(input, helper.level.registryAccess())
            assertFalse(turtle.isEmpty, "A turtle with an energy cell")

            val upgrade = TurtleItem.getUpgradeWithData(turtle, TurtleSide.RIGHT)
            assertEquals(ModRegistry.TurtleUpgradeTypes.EQUIPMENT.get(), upgrade?.upgrade()?.type, "The equipment upgrade")
            assertEquals(1, upgrade!!.getUpgradeItem().count, "One cell is equipped")
        }
    }

    /**
     * An exception thrown by a turtle command surfaces as a JS error, rather than hanging the program (or crashing the
     * server).
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Command_error(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /**
     * Ctrl+C (SIGINT) ends a program while a turtle command it queued waits for the animation of the one before: the
     * queued command is dropped with the program.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Terminate_command(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        // Moved forward once (the second move was dropped), then back once.
        thenExecute { helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 0)) }
    }

    /**
     * A process killed with SIGKILL leaves no queued turtle command behind: its second move, queued behind the first
     * move's animation, never happens.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Kill_drops_queued_move(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        thenExecute {
            helper.assertBlockPresent(ModRegistry.Blocks.TURTLE_NORMAL.get(), BlockPos(2, 2, 1))
            helper.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 2))
        }
    }

    /**
     * A turtle accepts energy pushed in by its neighbour at the per-side charge rate, and none through a side whose
     * charge rate is 0.
     *
     * In the energy tests, the neighbouring energy storage is another (switched off) turtle, which is exposed as Forge
     * Energy on NeoForge and Tech Reborn Energy on Fabric.
     */
    @GameTest
    fun Energy_charge_rate(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.getNeighbourTurtle().setDischargeRate(ComputerSide.BACK, 1000) }
        thenOnComputer {
            setChargeRate(ComputerSide.FRONT, 0)
            assertEquals(0, turtle.getChargeRate(ComputerSide.FRONT))
            assertEquals(Int.MAX_VALUE, turtle.getChargeRate(ComputerSide.BACK), "Other sides are unchanged")

            sleep(100.milliseconds) // Let any tick which used the old rate finish.
            val blocked = turtle.energy
            sleep(200.milliseconds)
            assertEquals(blocked, turtle.energy, "No energy through a disabled side")

            setChargeRate(ComputerSide.FRONT, 50)
            val before = turtle.energy
            // Poll rather than sleeping a fixed time: on a loaded CI runner a few hundred milliseconds may pass
            // without a server tick.
            var gained = 0
            for (i in 0 until 100) {
                sleep(50.milliseconds)
                gained = turtle.energy - before
                if (gained > 0) break
            }
            assertTrue(gained > 0 && gained % 50 == 0, "Charged at 50 FE/t (gained $gained FE)")

            setChargeRate(ComputerSide.FRONT, 0)
        }
        thenExecute {
            val total = helper.getTestTurtle().energyLevel + helper.getNeighbourTurtle().energyLevel
            assertEquals(20000, total, "Energy is conserved")
        }
    }

    /**
     * A turtle with a discharge rate actively pushes energy into its neighbour, at that side's rate.
     */
    @GameTest
    fun Energy_push(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            assertEquals(0, turtle.getDischargeRate(ComputerSide.FRONT), "Discharging is off by default")
            setDischargeRate(ComputerSide.FRONT, 100)
            setDischargeRate(ComputerSide.LEFT, 100) // Nothing to the left, so this loses no energy.
            assertEquals(100, turtle.getDischargeRate(ComputerSide.FRONT))
            assertEquals(0, turtle.getDischargeRate(ComputerSide.BACK), "Other sides are unchanged")

            sleep(200.milliseconds)
            setDischargeRate(ComputerSide.FRONT, 0)
            sleep(100.milliseconds)

            val pushed = 10000 - turtle.energy
            assertTrue(pushed > 0 && pushed % 100 == 0, "Pushed at 100 FE/t (pushed $pushed FE)")
        }
        thenExecute {
            val pushed = 10000 - helper.getTestTurtle().energyLevel
            assertEquals(pushed, helper.getNeighbourTurtle().energyLevel, "Pushed energy arrived in the neighbour")
        }
    }

    /**
     * A new turtle starts with the server's default charge and discharge rates on every side. In a batch of its own,
     * as the options apply to every turtle placed meanwhile.
     */
    @GameTest(template = "default", batch = "turtle_energy_default_rates")
    fun Energy_default_rates(helper: GameTestHelper) = helper.immediate {
        helper.overrideConfig(Config::turtleDefaultChargeRate, 0)
        helper.overrideConfig(Config::turtleDefaultDischargeRate, 300)
        val pos = BlockPos(1, 1, 1)
        helper.setBlock(pos, ModRegistry.Blocks.TURTLE_NORMAL.get())
        val turtle = helper.getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access as TurtleAccessInternal
        for (side in ComputerSide.entries) {
            assertEquals(0, turtle.getChargeRate(side), "Charge rate on $side")
            assertEquals(300, turtle.getDischargeRate(side), "Discharge rate on $side")
        }
    }

    /**
     * `turtle.transferEnergy` is capped by [Config.turtleMaxDischargeRate].
     *
     * @see [average-web-dev/CC-Polyglot#21](https://github.com/average-web-dev/CC-Polyglot/issues/21)
     */
    @GameTest(batch = "turtle_energy_discharge_cap")
    fun Energy_transfer_caps(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleMaxDischargeRate, 150) }
        thenOnComputer {
            assertEquals(150, turtle.maxDischargeRate)
            assertEquals(100, transferEnergy(ComputerSide.FRONT, 100), "Below the cap")
            assertEquals(150, transferEnergy(ComputerSide.FRONT, 1000), "Capped by turtleMaxDischargeRate")
            assertEquals(750, turtle.energy)

            assertEquals(0, transferEnergy(ComputerSide.BACK, 100), "No energy storage behind")
            assertEquals(0, absorbEnergy(ComputerSide.FRONT, 100), "Neighbour does not discharge")
        }
        thenExecute {
            assertEquals(750, helper.getTestTurtle().energyLevel)
            assertEquals(250, helper.getNeighbourTurtle().energyLevel)
        }
    }

    /**
     * `turtle.absorbEnergy` is capped by [Config.turtleMaxChargeRate].
     *
     * @see [average-web-dev/CC-Polyglot#21](https://github.com/average-web-dev/CC-Polyglot/issues/21)
     */
    @GameTest(batch = "turtle_energy_charge_cap")
    fun Energy_absorb_caps(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.overrideConfig(Config::turtleMaxChargeRate, 200) }
        // Stop the neighbour pushing energy into us, so we only measure what absorbEnergy pulls.
        thenOnComputer { setChargeRate(ComputerSide.FRONT, 0) }
        thenExecute { helper.getNeighbourTurtle().setDischargeRate(ComputerSide.BACK, Int.MAX_VALUE) }
        thenOnComputer {
            assertEquals(200, turtle.maxChargeRate)
            assertEquals(50, absorbEnergy(ComputerSide.FRONT, 50), "Below the cap")
            assertEquals(200, absorbEnergy(ComputerSide.FRONT, 1000), "Capped by turtleMaxChargeRate")
            assertEquals(250, turtle.energy)
        }
        thenExecute {
            assertEquals(250, helper.getTestTurtle().energyLevel)
            assertEquals(750, helper.getNeighbourTurtle().energyLevel)
        }
    }

    /**
     * When turtles don't need fuel, only moving is free: they still exchange energy with their neighbours, what
     * leaves a turtle is taken from its energy, so a turtle is no source of free energy, and consumeEnergy charges as
     * always. In a batch of its own, as the
     * option applies to every turtle.
     *
     * @see [average-web-dev/CC-Polyglot#21](https://github.com/average-web-dev/CC-Polyglot/issues/21)
     */
    @GameTest(batch = "turtle_energy_no_fuel")
    fun Energy_no_fuel(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtlesNeedFuel, false)
            // The neighbour may be pulled from (absorbEnergy), but does not push into the test turtle on its own.
            helper.getTestTurtle().setChargeRate(ComputerSide.FRONT, 0)
            helper.getNeighbourTurtle().setDischargeRate(ComputerSide.BACK, 1000)
        }
        thenOnComputer {
            assertFalse(turtle.isEnergyNeeded)
            assertEquals(100, transferEnergy(ComputerSide.FRONT, 100), "transferEnergy moves energy")
            assertEquals(50, absorbEnergy(ComputerSide.FRONT, 50), "absorbEnergy moves energy")
            assertEquals(950, turtle.energy, "The transfers changed the turtle's energy")
        }
        thenExecute {
            assertEquals(950, helper.getTestTurtle().energyLevel)
            assertEquals(1050, helper.getNeighbourTurtle().energyLevel, "The energy arrived in the neighbour")
        }
        thenOnComputer {
            turtle.up().awaitValue().assertResult(true, message = "Turtle moved up")
            assertEquals(950, turtle.energy, "Moving is free")
        }
        thenExecute {
            // What an addon upgrade charges through consumeEnergy is paid; only moving is free.
            val turtle = helper.getBlockEntity(BlockPos(2, 3, 1), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access
            assertTrue(turtle.consumeEnergy(200), "consumeEnergy takes energy")
            assertEquals(750, turtle.energyLevel)
            assertFalse(turtle.consumeEnergy(1000), "Not more than the turtle holds")
            assertEquals(750, turtle.energyLevel, "Nothing taken")
            turtle.energyLevel = 0
        }
        thenOnComputer {
            turtle.down().awaitValue().assertResult(true, message = "Turtle moved down without any energy")
            assertEquals(0, turtle.energy)
        }
    }

    /**
     * Other mods' tools (anything with the `minecraft:tool` component, as `cctest:energy_drill`, and the mace) are
     * equipped as the generic tool upgrade, named after the item, while the vanilla tools keep their own upgrades and
     * an energy tool is no equipment. `isMiningTool` knows pickaxes and what harvests stone.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Generic_tool_upgrade(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            fun upgradeOf(stack: ItemStack): UpgradeData<ITurtleUpgrade>? {
                val recipe = TurtleUpgradeRecipe(CraftingBookCategory.MISC)
                val input = CraftingInput.of(2, 1, listOf(stack, ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())))
                return TurtleItem.getUpgradeWithData(recipe.assemble(input, helper.level.registryAccess()), TurtleSide.RIGHT)
            }

            val drill = upgradeOf(ItemStack(energyDrill()))
            assertEquals(ModRegistry.TurtleUpgradeTypes.GENERIC_TOOL.get(), drill?.upgrade()?.type, "The drill is a tool, not equipment")

            val mace = upgradeOf(ItemStack(Items.MACE))
            assertEquals(ModRegistry.TurtleUpgradeTypes.GENERIC_TOOL.get(), mace?.upgrade()?.type, "The mace is a tool")
            assertEquals("Mace", mace!!.upgrade().getAdjective(mace.getUpgradeItem()).string, "The turtle is named after its tool")

            assertEquals(null, upgradeOf(ItemStack(Items.BOW))?.upgrade(), "A bow is excluded (turtle_tool_excluded)")
            assertEquals(null, upgradeOf(ItemStack(Items.SHIELD))?.upgrade(), "A shield is excluded")

            val pickaxe = upgradeOf(ItemStack(Items.DIAMOND_PICKAXE))
            assertEquals(ModRegistry.TurtleUpgradeTypes.TOOL.get(), pickaxe?.upgrade()?.type, "A vanilla tool keeps its upgrade")
            assertEquals(TurtleUpgradeType.TOOL, pickaxe?.upgrade()?.upgradeType, "A vanilla tool is no device")

            assertTrue(TurtleTool.isMiningTool(ItemStack(Items.WOODEN_PICKAXE)), "A pickaxe is a mining tool")
            assertTrue(TurtleTool.isMiningTool(ItemStack(energyDrill())), "The drill harvests stone")
            assertFalse(TurtleTool.isMiningTool(ItemStack(Items.DIAMOND_AXE)), "An axe is no mining tool")
            assertFalse(TurtleTool.isMiningTool(ItemStack(Items.MACE)), "The mace is no mining tool")
        }
    }

    /** `turtle.isMiningTool(slot)` asks an inventory slot, with Node-style errors for a wrong slot. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Mining_tool_slot(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /** [Mining_tool_slot] for a Lua program: slots count from 1 (`lua/computer/tests/turtle_test.mining_tool_slot_lua.lua`). */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Mining_tool_slot_lua(helper: GameTestHelper) = helper.sequence { thenComputerOk() }

    /**
     * A turtle charges its energy tool from its own energy before digging: the drill gets all of the turtle's 1000 FE
     * (it takes up to 10 000) and uses 100 of them for the stone. `isMiningTool` asks sides and slots.
     */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Energy_tool_digs(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.setBlock(TOOL_FRONT, Blocks.STONE)
            helper.getToolTurtle().inventory.setItem(1, ItemStack(Items.IRON_PICKAXE))
            helper.getToolTurtle().inventory.setItem(2, ItemStack(Items.IRON_AXE))
        }
        thenOnComputer {
            assertTrue(isMiningTool(TurtleSide.LEFT), "The drill is a mining tool")
            assertFalse(isMiningTool(TurtleSide.RIGHT), "Nothing on the right")
            assertTrue(isMiningTool(1), "A pickaxe in slot 1")
            assertFalse(isMiningTool(2), "An axe in slot 2")
            assertFalse(isMiningTool(3), "Slot 3 is empty")
            turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true)
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.AIR, TOOL_FRONT)
            assertEquals(1, helper.getToolTurtle().inventory.countItem(Items.COBBLESTONE), "The stone dropped cobblestone")
            assertEquals(0, helper.getToolTurtle().energyLevel, "The turtle paid for the charge")
            assertEquals(900, helper.drillEnergy(), "The drill used 100 FE of its 1000")
        }
    }

    /**
     * A tool with an item, fluid or energy capability (the drill) is also a `turtle_equipment` device with the methods
     * of what it holds, charged or empty: the rule is the capability, not the contents, so the device does not come and
     * go with the charge. A tool without one (a mace) is no device. The upgrade stays `cc_polyglot:tool` with its item
     * unchanged; a device only adds its id to the upgrade data (a mace's stay empty).
     *
     * @see [#107](https://github.com/average-web-dev/CC-Polyglot/issues/107)
     */
    @GameTest
    fun Tool_holding_energy_is_a_device(helper: GameTestHelper) = helper.sequence {
        fun upgradeOf(stack: ItemStack): UpgradeData<ITurtleUpgrade> {
            val recipe = TurtleUpgradeRecipe(CraftingBookCategory.MISC)
            val input = CraftingInput.of(2, 1, listOf(stack, ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())))
            return TurtleItem.getUpgradeWithData(recipe.assemble(input, helper.level.registryAccess()), TurtleSide.RIGHT)!!
        }

        fun device(side: TurtleSide) = helper.getToolTurtle().getPeripheral(side)

        val emptyDrill = upgradeOf(ItemStack(energyDrill()))
        thenExecute {
            assertEquals(0, EnergyDrillItem.energy.get(emptyDrill.upgradeItem), "A new drill is empty")
            assertEquals(TurtleUpgradeType.BOTH, emptyDrill.upgrade().upgradeType, "A generic tool is a tool and a device")
            helper.getToolTurtle().setUpgrade(TurtleSide.RIGHT, emptyDrill)
        }
        thenIdle(2)
        thenExecute {
            for (side in TurtleSide.entries) {
                val drill = device(side) as? EquipmentPeripheral ?: throw AssertionError("The $side drill is no device: ${device(side)}")
                assertEquals(BuiltInRegistries.ITEM.getKey(energyDrill()).toString(), drill.type, "The $side drill's type is its id")
                assertEquals(setOf(EquipmentPeripheral.ENERGY_STORAGE, TurtleEquipmentCarrier.TYPE), drill.additionalTypes, "The $side drill holds energy")
            }
            val equipped = helper.getToolTurtle().getUpgradeWithData(TurtleSide.RIGHT)!!
            assertEquals(emptyDrill.holder(), equipped.holder(), "The upgrade stays cc_polyglot:tool")
            assertTrue(ItemStack.isSameItemSameComponents(emptyDrill.upgradeItem, equipped.upgradeItem), "The drill stays as it was: ${equipped.upgradeItem}")
            assertEquals(setOf(ModRegistry.DataComponents.DEVICE_ID.get()), equipped.data().entrySet().map { it.key }.toSet(), "Only the device id is added")
            helper.getToolTurtle().setUpgrade(TurtleSide.LEFT, upgradeOf(ItemStack(Items.MACE)))
        }
        thenIdle(2)
        thenExecute {
            assertEquals(ModRegistry.TurtleUpgradeTypes.GENERIC_TOOL.get(), helper.getToolTurtle().getUpgrade(TurtleSide.LEFT)?.type, "The mace is a tool")
            assertEquals(null, device(TurtleSide.LEFT), "The mace holds nothing")
            assertTrue(helper.getToolTurtle().getUpgradeData(TurtleSide.LEFT).isEmpty, "The mace's upgrade data stay empty")
        }
    }

    /** Without energy of its own a turtle cannot charge its drill, which then harvests nothing. */
    @GameTest(timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Energy_tool_turtle_empty(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.setBlock(TOOL_FRONT, Blocks.STONE) }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this tool") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute {
            helper.assertBlockPresent(Blocks.STONE, TOOL_FRONT)
            assertEquals(0, helper.drillEnergy(), "The drill is still empty")
        }
    }

    /** With `tool_charge = 0` a turtle never charges its tool. In a batch of its own, as the option is global. */
    @GameTest(batch = "turtle_tool_charge", timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Energy_tool_charge_off(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtleToolCharge, 0)
            helper.setBlock(TOOL_FRONT, Blocks.STONE)
        }
        thenOnComputer {
            assertFails("ERR_TURTLE_TOOL", "Cannot break block with this tool") { turtle.dig(Optional.empty(), Optional.empty()).awaitValue() }
        }
        thenExecute {
            assertEquals(1000, helper.getToolTurtle().energyLevel, "The turtle kept its energy")
            assertEquals(0, helper.drillEnergy(), "The drill is still empty")
        }
    }

    /**
     * When turtles don't need fuel, the charge is still taken from the turtle's energy. In a batch of its own, as the
     * option is global.
     */
    @GameTest(batch = "turtle_tool_no_fuel", timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Energy_tool_no_fuel(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            helper.overrideConfig(Config::turtlesNeedFuel, false)
            helper.setBlock(TOOL_FRONT, Blocks.STONE)
        }
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()).awaitValue().assertResult(true) }
        thenExecute {
            assertEquals(0, helper.getToolTurtle().energyLevel, "The turtle paid for the charge")
            assertEquals(900, helper.drillEnergy(), "The drill used 100 FE of its 1000")
        }
    }

    /**
     * Loads a structure created on an older version of the game, and checks that data fixers have been applied.
     */
    @GameTest
    fun Data_fixers(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val overlay = helper.level.registryAccess().registryOrThrow(TurtleOverlay.REGISTRY)
                .get(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "trans_flag"))!!
            val upgrade = helper.level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
                .get(ResourceLocation.withDefaultNamespace("diamond_pickaxe"))!!

            val turtleBe = helper.getBlockEntity(BlockPos(1, 2, 1), ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            assertEquals(overlay, turtleBe.overlay)
            assertEquals(upgrade, turtleBe.getUpgrade(TurtleSide.LEFT))

            val turtleItem = turtleBe.getItem(0)
            assertEquals(overlay, TurtleItem.getOverlay(turtleItem))
            assertEquals(upgrade, TurtleItem.getUpgrade(turtleItem, TurtleSide.LEFT))
        }
    }

    /**
     * `turtle.suck` only pulls for the current side.
     */
    @GameTest
    fun Sided_suck(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.suckUp(Optional.empty()).awaitValue().assertResult(true)
            assertItem(null, "minecraft:iron_ingot", 8)

            turtle.suckUp(Optional.empty()).awaitValue().assertResult(false, "No items to take")
        }
    }

    /**
     * `turtle.drop` only inserts for the current side.
     */
    @GameTest
    fun Sided_drop(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.dropDown(Optional.empty()).awaitValue().assertResult(true)
            assertItem(null, "minecraft:coal", 8)

            assertFails("ERR_TURTLE_NO_SPACE", "No space for items") { turtle.dropDown(Optional.empty()).awaitValue() }
        }
    }

    /**
     * `turtle.craft` works as expected
     */
    @GameTest
    fun Craft(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("left", "craft", 1).assertArrayEquals(Outcome.done(true))
        }
        thenExecute {
            helper.assertContainerExactly(
                BlockPos(2, 2, 2),
                listOf(
                    ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND), ItemStack(Items.DIAMOND_PICKAXE),
                    ItemStack.EMPTY, ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * `turtle.craft` works on shapeless recipes
     *
     * @see [#2094](https://github.com/cc-tweaked/CC-Tweaked/issues/2094)
     */
    @GameTest
    fun Craft_shapeless(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            assertTrue(TurtleCraftCommand(64).execute(turtle.access).isSuccess, "Crafting succeeded")

            helper.assertContainerExactly(
                BlockPos(2, 2, 2),
                listOf(
                    ItemStack(Items.ENDER_EYE, 1), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * `turtle.craft` leaves a remainder
     *
     * @see [#2007](https://github.com/cc-tweaked/CC-Tweaked/issues/2007)
     */
    @GameTest
    fun Craft_remainder(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            assertTrue(TurtleCraftCommand(1).execute(turtle.access).isSuccess, "Crafting succeeded")

            val turtleStack = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())

            helper.assertContainerExactly(
                BlockPos(2, 2, 2),
                listOf(
                    turtleStack, ItemStack(Items.WET_SPONGE), ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ),
            )
        }
    }

    /**
     * Test that turtles attempt crafts in all four corners.
     *
     * @see [#1918](https://github.com/cc-tweaked/CC-Tweaked/issues/1918)
     */
    @GameTest
    fun Craft_offset(helper: GameTestHelper) = helper.sequence {
        for (offset in listOf(0, 1, 4, 5)) {
            thenExecute {
                val turtlePos = BlockPos(2, 2, 2)
                val turtle = helper.getBlockEntity(turtlePos, ModRegistry.BlockEntities.TURTLE_NORMAL.get())

                // Set up turtle inventory
                turtle.clearContent()
                turtle.setItem(offset + 0, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 1, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 2, ItemStack(Items.COBBLESTONE))
                turtle.setItem(offset + 5, ItemStack(Items.STICK))
                turtle.setItem(offset + 9, ItemStack(Items.STICK))

                // Try to craft
                assertTrue(TurtleCraftCommand(1).execute(turtle.access).isSuccess, "Crafting succeeded")

                // And check item was crafted
                helper.assertContainerExactly(
                    turtlePos,
                    listOf(
                        ItemStack(Items.STONE_PICKAXE), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                    ),
                )
            }
        }
    }

    /**
     * `turtle.equipLeft` equips a tool.
     */
    @GameTest
    fun Equip_tool(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            turtle.equipLeft().awaitValue().assertResult(true)
        }
        thenExecute {
            val turtle = helper.getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get())
            assertEquals(
                helper.level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
                    .get(ResourceLocation.withDefaultNamespace("diamond_pickaxe")),
                turtle.getUpgrade(TurtleSide.LEFT),
            )
        }
    }

    /**
     * Tests a turtle can break a block that explodes, causing the turtle itself to explode.
     *
     * @see [#585](https://github.com/cc-tweaked/CC-Tweaked/issues/585).
     */
    @GameTest
    fun Breaks_exploding_block(context: GameTestHelper) = context.sequence {
        thenOnComputer { turtle.dig(Optional.empty(), Optional.empty()) }
        thenWaitUntil { context.assertBlockPresent(Blocks.AIR, BlockPos(2, 2, 2)) }
        thenExecute {
            context.assertItemEntityCountIs(ModRegistry.Items.TURTLE_NORMAL.get(), 1)
            context.assertItemEntityCountIs(Items.BONE_BLOCK, 65)
        }
    }

    /**
     * Asserts items can be inserted into a turtle.
     */
    @GameTest
    fun Can_insert_items(helper: GameTestHelper) = helper.sequence {
        thenWaitUntil {
            helper.assertContainerExactly(BlockPos(2, 2, 2), listOf(ItemStack(ModRegistry.Items.COMPUTER_NORMAL.get())))
        }
    }

    /**
     * Asserts items can be removed from a turtle.
     */
    @GameTest
    fun Can_extract_items(helper: GameTestHelper) = helper.sequence {
        thenWaitUntil { helper.assertContainerEmpty(BlockPos(2, 3, 2)) }
    }

    /**
     * Test that turtles can be crafted with upgrades.
     */
    @GameTest(template = Structures.DEFAULT)
    fun Can_upgrades_be_crafted(helper: GameTestHelper) = helper.immediate {
        fun turtle(left: UpgradeData<ITurtleUpgrade>? = null, right: UpgradeData<ITurtleUpgrade>? = null): ItemStack {
            val stack = ItemStack(ModRegistry.Items.TURTLE_NORMAL.get())
            if (left != null) stack.set(ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get(), left)
            if (right != null) stack.set(ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get(), right)
            return stack
        }

        val pick = TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.DIAMOND_PICKAXE))!!
        val sword = TurtleUpgrades.instance().get(helper.level.registryAccess(), ItemStack(Items.DIAMOND_SWORD))!!

        // Check we can craft with upgrades
        assertThat(
            "Craft with item on left equips on right",
            helper.craftItem(
                ItemStack(Items.DIAMOND_PICKAXE), turtle(), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(right = pick)),
        )
        assertThat(
            "Craft with item on right equips on left",
            helper.craftItem(
                ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick)),
        )
        assertThat(
            "Craft with two items",
            helper.craftItem(
                ItemStack(Items.DIAMOND_SWORD), turtle(), ItemStack(Items.DIAMOND_PICKAXE),
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick, right = sword)),
        )
        assertThat(
            "Maintains upgrades",
            helper.craftItem(
                ItemStack(Items.DIAMOND_SWORD), turtle(left = pick), ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ),
            isStack(turtle(left = pick, right = sword)),
        )

        // Cannot craft when already have item
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(left = sword), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with an invalid upgrade
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIRT),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )

        // Cannot craft with extra items in the inventory
        helper.assertNotCraftable(
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.DIRT),
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )
        helper.assertNotCraftable(
            ItemStack.EMPTY, turtle(), ItemStack(Items.DIAMOND_PICKAXE),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack(Items.DIRT),
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        )
    }

    /**
     * Render turtles as an item.
     */
    @ClientGameTest
    fun Render_turtle_items(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.positionAtArmorStand() }
        thenScreenshot()
    }

    /**
     * Render turtles as a block entity.
     */
    @ClientGameTest
    fun Render_turtle_blocks(helper: GameTestHelper) = helper.sequence {
        thenExecute { helper.positionAtArmorStand() }
        thenScreenshot()
    }
}

private val ScriptTaskContext.turtle get() = getApi<TurtleAPI>()

private fun GameTestHelper.turtleAt(pos: BlockPos) = getBlockEntity(pos, ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access

private fun GameTestHelper.turtleUpgrade(id: String): UpgradeData<ITurtleUpgrade> = UpgradeData.ofDefault(
    level.registryAccess().registryOrThrow(ITurtleUpgrade.REGISTRY)
        .getHolder(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id)).orElseThrow(),
)

private suspend fun ScriptTaskContext.fillBurner(count: Int?): Int =
    (context.executeMainThreadTask { turtle.fillBurner(Optional.ofNullable(count)) }.awaitValue() as Number).toInt()

private suspend fun ScriptTaskContext.emptyBurner(): Int =
    (context.executeMainThreadTask { turtle.emptyBurner(Optional.empty()) }.awaitValue() as Number).toInt()

private suspend fun ScriptTaskContext.burn(): Long =
    (context.executeMainThreadTask { turtle.burn() }.awaitValue() as Number).toLong()

private suspend fun ScriptTaskContext.setBurnerMode(mode: String) {
    context.executeMainThreadTask { turtle.setBurnerMode(mode); null }.await()
}

private fun GameTestHelper.burnerAt(pos: BlockPos) = (turtleAt(pos) as TurtleAccessInternal).burner

/** The energy held by the item in a turtle's burner. */
private fun GameTestHelper.burnerEnergy(pos: BlockPos): Long =
    PlatformHelper.get().getEnergyStorage(StackReference(burnerAt(pos).item.copy()))!!.energyStored

/** Call the main-thread `turtle.setChargeRate` function. */
private suspend fun ScriptTaskContext.setChargeRate(side: ComputerSide, rate: Int) {
    context.executeMainThreadTask { turtle.setChargeRate(side, rate); null }.await()
}

/** Call the main-thread `turtle.setDischargeRate` function. */
private suspend fun ScriptTaskContext.setDischargeRate(side: ComputerSide, rate: Int) {
    context.executeMainThreadTask { turtle.setDischargeRate(side, rate); null }.await()
}

/** Call the main-thread `turtle.transferEnergy` function. */
private suspend fun ScriptTaskContext.isMiningTool(side: TurtleSide): Boolean =
    context.executeMainThreadTask { turtle.isMiningTool(side) }.awaitValue() as Boolean

private suspend fun ScriptTaskContext.isMiningTool(slot: Int): Boolean =
    context.executeMainThreadTask { turtle.isMiningTool(slot) }.awaitValue() as Boolean

private fun energyDrill(): Item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cctest", "energy_drill"))

/** The energy of the drill on the left of the [tool turtle][getToolTurtle]. */
private fun GameTestHelper.drillEnergy(): Int =
    EnergyDrillItem.energy.get(getToolTurtle().getUpgradeWithData(TurtleSide.LEFT)!!.upgradeItem)

private suspend fun ScriptTaskContext.transferEnergy(side: ComputerSide, amount: Int): Any? =
    context.executeMainThreadTask { turtle.transferEnergy(side, amount) }.awaitValue()

/** Call the main-thread `turtle.absorbEnergy` function. */
private suspend fun ScriptTaskContext.absorbEnergy(side: ComputerSide, amount: Int): Any? =
    context.executeMainThreadTask { turtle.absorbEnergy(side, amount) }.awaitValue()

/** A reference to a stack for [PlatformHelper]'s item lookups, which writes the changes back. */
private class StackReference(var stack: ItemStack) : PlatformHelper.ItemReference {
    override fun get() = stack
    override fun set(stack: ItemStack) {
        this.stack = stack
    }
}

/** The turtle under test in the energy tests. */
/** The turtle of the tool tests, at the centre of the structure, and the block in front of it. */
private val TOOL_TURTLE = BlockPos(2, 2, 2)
private val TOOL_FRONT = BlockPos(2, 2, 3)

private fun GameTestHelper.getToolTurtle() =
    getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access

/** The digs of [Turtle_Test.Dig_unbreaking]. */
private const val UNBREAKING_DIGS = 5

private fun GameTestHelper.getTestTurtle(): TurtleAccessInternal =
    getBlockEntity(BlockPos(2, 2, 1), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access as TurtleAccessInternal

/** The (switched off) turtle in front of the [test turtle][getTestTurtle], acting as its neighbouring energy storage. */
private fun GameTestHelper.getNeighbourTurtle(): TurtleAccessInternal =
    getBlockEntity(BlockPos(2, 2, 2), ModRegistry.BlockEntities.TURTLE_NORMAL.get()).access as TurtleAccessInternal

/** Energy (in FE) gained from burning an item, see [dev.averagewebdev.ccpolyglot.shared.turtle.FurnaceFuelHandler]. */
private val COAL_ENERGY get() = 1600 * Config.turtleFuelToEnergyFactor
private val BLAZE_ROD_ENERGY get() = 2400 * Config.turtleFuelToEnergyFactor
private val LAVA_BUCKET_ENERGY get() = 20000 * Config.turtleFuelToEnergyFactor

/**
 * Like [ScriptTaskContext.awaitValue], but collects the events (name first) that arrive before the one the call waits
 * for, instead of dropping them.
 */
private suspend fun ScriptTaskContext.awaitRecording(result: MethodResult, events: MutableList<List<Any?>>): Any? {
    var current = result
    while (current.destination == MethodResult.Bucket.IO) {
        val filter = current.result?.firstOrNull() as String?
        while (true) {
            val event = pullEvent()
            if (filter == null || event[0] == filter) {
                current = current.callback!!.resume(event)
                break
            }
            events.add(event.toList())
        }
    }
    assertEquals(null, current.destination, "Call finished")
    return current.result?.firstOrNull()
}

private fun Any?.assertResult(success: Boolean, reason: String? = null, message: String? = null) {
    if (success) {
        assertThat(message ?: "Done", this, instanceOf(Outcome.Done::class.java))
    } else {
        assertThat(message ?: "Nothing to do", this, instanceOf(Outcome.Nothing::class.java))
        assertEquals(reason, (this as Outcome.Nothing<*>).reason(), message)
    }
}

/** Assert [call] fails in the world (D9): a [ScriptException] with [code] and CC's [message]. */
private suspend fun assertFails(code: String, message: String, call: suspend () -> Any?) {
    val error = try {
        call()
        null
    } catch (e: ScriptException) {
        e.error
    }
    assertEquals(code to message, error?.let { it.code() to it.message() }, "Fails with $code")
}

/** The item in a slot (the selected one for `null`) is `count` of `name`, as the basic `getItemDetail` says. */
private suspend fun ScriptTaskContext.assertItem(slot: Int?, name: String, count: Int) {
    val item = turtle.getItemDetail(context, Optional.ofNullable(slot), Optional.empty()).await()
    @Suppress("UNCHECKED_CAST")
    val details = item?.get(0) as Map<String, *>?
    assertEquals(name to count, details?.let { it["name"] to (it["count"] as Number).toInt() }, "The item in slot ${slot ?: "selected"}")
}

private suspend fun ScriptTaskContext.getTurtleItemDetail(slot: Int = 0, detailed: Boolean = false): Map<String, *> {
    val item = turtle.getItemDetail(context, Optional.of(slot), Optional.of(detailed)).await()
    assertThat("Returns details", item, array(instanceOf(Map::class.java)))

    @Suppress("UNCHECKED_CAST")
    return item!![0] as Map<String, *>
}
