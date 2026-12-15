// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.gametest.api.Structures
import dev.averagewebdev.ccpolyglot.gametest.api.Timeouts
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenComputerOk
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper
import dev.averagewebdev.ccpolyglot.shared.recipe.ConversionRecipe
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.BeforeBatch
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.RecipeType
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path

/**
 * Checks CC: Polyglot runs next to CC: Tweaked (#76). Only registered by the `runGametestWithCCTweaked` tasks, which
 * install CC: Tweaked and set `cctest.with-cc-tweaked`.
 */
class Coexistence_Test {
    @BeforeBatch(batch = BATCH)
    fun writeCCTweakedStartup(level: ServerLevel) {
        // CC: Tweaked's computer 0 writes a file from its own storage, in Lua.
        val dir = computerDir(level, CC_TWEAKED, 0)
        Files.createDirectories(dir)
        Files.deleteIfExists(dir.resolve("ran.txt"))
        Files.writeString(dir.resolve("startup.lua"), "local f = fs.open(\"ran.txt\", \"w\") f.write(\"CC: Tweaked\") f.close()\n")
    }

    /**
     * Both mods' computers, with the same id, run in one world and keep their files apart. Ours runs Lua first, then
     * CC: Tweaked's is turned on: neither Cobalt may link to the other's classes (#129).
     */
    @GameTest(batch = BATCH, timeoutTicks = Timeouts.COMPUTER_TIMEOUT)
    fun Both_computers_run(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            assertBlockEntityOf(helper, BlockPos(1, 2, 2), CCPolyglotAPI.MOD_ID)
            assertBlockEntityOf(helper, BlockPos(3, 2, 2), CC_TWEAKED)
        }
        thenComputerOk()
        thenExecute {
            val server = helper.level.server
            val source = server.createCommandSourceStack().withSuppressedOutput()
            val turnedOn = server.commands.dispatcher.execute("computercraft turn-on @c[label=\"$CC_TWEAKED_LABEL\"]", source)
            if (turnedOn != 1) throw GameTestAssertException("Turned on $turnedOn of CC: Tweaked's computers")
        }
        thenWaitUntil {
            val ran = computerDir(helper.level, CC_TWEAKED, 0).resolve("ran.txt")
            // fs.open creates the file before the write reaches it.
            if (!Files.exists(ran) || Files.size(ran) == 0L) {
                // The test server ticks as fast as it can once our computers are idle (GameTestServerMixin), while
                // CC: Tweaked's computer runs in real time: pace the wait, or the timeout passes before it boots.
                Thread.sleep(MS_PER_TICK)
                throw GameTestAssertException("CC: Tweaked's computer has not run yet")
            }
        }
        thenExecute {
            val ours = computerDir(helper.level, CCPolyglotAPI.MOD_ID, 0)
            val theirs = computerDir(helper.level, CC_TWEAKED, 0)
            assertContents(ours.resolve("ran.txt"), "CC: Polyglot")
            assertContents(theirs.resolve("ran.txt"), "CC: Tweaked")
            if (Files.exists(ours.resolve("startup.lua"))) throw GameTestAssertException("CC: Tweaked's file is in CC: Polyglot's storage")
            if (Files.exists(theirs.resolve("startup.js"))) throw GameTestAssertException("CC: Polyglot's file is in CC: Tweaked's storage")
        }
    }

    /**
     * Every item whose base recipe both mods have converts into the other mod's item and back.
     */
    @GameTest(batch = BATCH, template = Structures.DEFAULT)
    fun Converts_items_both_ways(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            for (name in CONVERTIBLE) {
                val theirs = item(CC_TWEAKED, name)
                val ours = item(CCPolyglotAPI.MOD_ID, name)

                val converted = convert(helper, ItemStack(theirs)) ?: throw GameTestAssertException("$name: no conversion from CC: Tweaked")
                assertConverted(name, converted, ours)
                val back = convert(helper, converted) ?: throw GameTestAssertException("$name: no conversion to CC: Tweaked")
                assertConverted(name, back, theirs)
            }
        }
    }

    /**
     * A converted item keeps its name and colour, but nothing else.
     */
    @GameTest(batch = BATCH, template = Structures.DEFAULT)
    fun Conversion_keeps_name_and_colour(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val name = Component.literal("Desk")
            val colour = DyedItemColor(0xff0000, false)
            val stack = ItemStack(item(CC_TWEAKED, "computer_advanced"))
            stack.set(DataComponents.CUSTOM_NAME, name)
            stack.set(DataComponents.DYED_COLOR, colour)
            stack.set(DataComponents.REPAIR_COST, 1) // Renaming in an anvil adds one.

            val result = convert(helper, stack) ?: throw GameTestAssertException("A named computer does not convert")
            if (result.item != ModRegistry.Items.COMPUTER_ADVANCED.get()) throw GameTestAssertException("Got $result")
            if (result.get(DataComponents.CUSTOM_NAME) != name) throw GameTestAssertException("Lost the name: $result")
            if (result.get(DataComponents.DYED_COLOR) != colour) throw GameTestAssertException("Lost the colour: $result")
            if (result.getOrDefault(DataComponents.REPAIR_COST, 0) != 0) throw GameTestAssertException("Kept the repair cost: $result")
        }
    }

    /**
     * Items with state that cannot move to the other mod (ids, upgrades, fuel) do not convert.
     */
    @GameTest(batch = BATCH, template = Structures.DEFAULT)
    fun Conversion_refuses_items_with_state(helper: GameTestHelper) = helper.sequence {
        thenExecute {
            val stateful = listOf(
                parseStack(helper, """{"id": "computercraft:computer_normal", "components": {"computercraft:computer_id": 3}}"""),
                parseStack(helper, """{"id": "computercraft:disk", "components": {"computercraft:disk_id": 3}}"""),
                parseStack(helper, """{"id": "computercraft:turtle_normal", "components": {"computercraft:fuel": 10}}"""),
                ItemStack(ModRegistry.Items.COMPUTER_NORMAL.get()).also { it.set(ModRegistry.DataComponents.COMPUTER_ID.get(), NonNegativeId(3)) },
                ItemStack(ModRegistry.Items.DISK.get()).also { it.set(ModRegistry.DataComponents.DISK_ID.get(), NonNegativeId(3)) },
                ItemStack(ModRegistry.Items.TURTLE_NORMAL.get()).also { it.set(ModRegistry.DataComponents.FUEL.get(), 10) },
            )
            for (stack in stateful) {
                val result = convert(helper, stack)
                if (result != null) throw GameTestAssertException("$stack (${stack.componentsPatch}) converted to $result")
            }
        }
    }

    companion object {
        private const val BATCH = "coexistence"
        private const val MS_PER_TICK = 50L
        private const val CC_TWEAKED = "computercraft"
        private const val CC_TWEAKED_LABEL = "coexistence_cc_tweaked"

        /** The items whose base recipe CC: Tweaked has too: they have conversion recipes. */
        val CONVERTIBLE = listOf(
            "computer_normal", "computer_advanced", "computer_command",
            "turtle_normal", "turtle_advanced",
            "pocket_computer_normal", "pocket_computer_advanced",
            "monitor_normal", "monitor_advanced",
            "wired_modem", "cable", "wireless_modem_normal", "wireless_modem_advanced",
            "disk_drive", "printer", "speaker",
            "disk",
        )

        /** The single conversion recipe for [stack], applied; null if no conversion matches. */
        private fun convert(helper: GameTestHelper, stack: ItemStack): ItemStack? {
            val input = CraftingInput.of(1, 1, listOf(stack))
            val recipes = helper.level.server.recipeManager.getRecipesFor(RecipeType.CRAFTING, input, helper.level)
                .filter { it.value is ConversionRecipe }
            if (recipes.size > 1) throw GameTestAssertException("Several conversions match $stack: ${recipes.map { it.id() }}")
            return recipes.firstOrNull()?.value?.assemble(input, helper.level.registryAccess())
        }

        private fun assertConverted(name: String, stack: ItemStack, expected: Item) {
            if (stack.item != expected || stack.count != 1 || !stack.componentsPatch.isEmpty) {
                throw GameTestAssertException("$name: expected one fresh $expected, got $stack (${stack.componentsPatch})")
            }
        }

        private fun item(mod: String, name: String): Item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(mod, name))
            .orElseThrow { GameTestAssertException("No item $mod:$name") }

        private fun parseStack(helper: GameTestHelper, json: String): ItemStack =
            ItemStack.CODEC.parse(helper.level.registryAccess().createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(json))
                .getOrThrow { GameTestAssertException("Cannot parse $json: $it") }

        /** Whether CC: Tweaked is installed next to us. */
        fun isCCTweakedInstalled() = PlatformHelper.get().isModLoaded(CC_TWEAKED)

        private fun computerDir(level: ServerLevel, mod: String, id: Int): Path =
            level.server.getWorldPath(LevelResource(mod)).resolve("computer").resolve(id.toString())

        private fun assertBlockEntityOf(helper: GameTestHelper, pos: BlockPos, mod: String) {
            val blockEntity = helper.getBlockEntity<BlockEntity>(pos)
            val type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.type)
            if (type?.namespace != mod) throw GameTestAssertException("Expected a $mod block entity at $pos, got $type")
        }

        private fun assertContents(file: Path, expected: String) {
            if (!Files.exists(file)) throw GameTestAssertException("$file does not exist")
            val actual = Files.readString(file)
            if (actual != expected) throw GameTestAssertException("$file contains \"$actual\", expected \"$expected\"")
        }
    }
}
