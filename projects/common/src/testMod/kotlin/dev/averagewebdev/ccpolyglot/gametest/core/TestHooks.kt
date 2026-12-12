// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core

import com.mojang.serialization.MapCodec
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI
import dev.averagewebdev.ccpolyglot.core.ComputerContext
import dev.averagewebdev.ccpolyglot.core.computer.computerthread.ComputerThread
import dev.averagewebdev.ccpolyglot.gametest.*
import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.*
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager
import net.minecraft.world.phys.Vec3
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.File
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.file.Path
import java.nio.file.Paths
import java.util.function.Consumer
import javax.xml.parsers.ParserConfigurationException
import kotlin.jvm.optionals.getOrNull

object TestHooks {
    @JvmField
    val LOG: Logger = LoggerFactory.getLogger(TestHooks::class.java)

    const val MOD_ID: String = "cctest"

    @JvmStatic
    val sourceDir: Path = Paths.get(System.getProperty("cctest.sources")).normalize().toAbsolutePath()

    /**
     * The files copied onto the test computers: the programs compiled from `src/testMod/ts/computer/` by
     * `:common:transpileTestModTypeScript`.
     */
    @JvmStatic
    val computerSourceDir: Path = Paths.get(System.getProperty("cctest.computer-sources")).normalize().toAbsolutePath()

    @JvmStatic
    var structureManager: StructureTemplateManager? = null

    @JvmStatic
    fun init() {
        // ManagedComputers runs the test programs on GraalJS.
        ServerContext.machineFactory = ManagedComputers
        CCPolyglotAPI.registerAPIFactory(::TestAPI)

        StructureUtils.testStructuresSourceDir = sourceDir
        StructureUtils.testStructuresTargetDir = sourceDir

        // Set up our test reporter if configured.
        val outputPath = System.getProperty("cctest.gametest-report")
        if (outputPath != null) {
            try {
                GlobalTestReporter.replaceWith(
                    MultiTestReporter(
                        JunitTestReporter(File(outputPath)),
                        LogTestReporter(),
                    ),
                )
            } catch (e: ParserConfigurationException) {
                throw RuntimeException(e)
            }
        }
    }

    fun getTestOrigin(server: MinecraftServer): BlockPos {
        val spawn = server.respawnData.pos()
        return BlockPos(spawn.x, -59, spawn.y)
    }

    @JvmStatic
    fun onServerStarted(server: MinecraftServer) {
        val rules = server.gameRules
        rules.set(GameRules.ADVANCE_TIME, false, server)
        server.overworld().clockManager().setTotalTicks(server.overworld().defaultClock, Times.NOON.toLong())

        LOG.info("Cleaning up after last run")

        val level = server.overworld()
        StructureUtils.findTestBlocks(getTestOrigin(server), 200, level).toList().forEach { pos ->
            val test = level.getBlockEntity(pos, BlockEntityType.TEST_INSTANCE_BLOCK).getOrNull() ?: return@forEach
            StructureUtils.clearSpaceForStructure(test.structureBoundingBox, level)
        }

        structureManager = server.structureManager

        ManagedComputers.reset()

        // Delete server context and add one with a mutable machine factory. This allows us to set the factory for
        // specific test batches without having to reset all computers.
        for (computer in ServerContext.get(server).registry().computers) {
            val label = if (computer.label == null) "#" + computer.id else computer.label!!
            LOG.warn("Unexpected computer {}", label)
        }

        LOG.info("Importing files")
        CCTestCommand.importFiles(server)
    }

    @JvmStatic
    fun areComputersIdle(server: MinecraftServer) = ComputerThreadReflection.isFullyIdle(ServerContext.get(server))

    private val testClasses = listOf(
        Component_Test::class.java,
        Computer_Test::class.java,
        Net_Test::class.java,
        Details_Test::class.java,
        Disk_Test::class.java,
        Disk_Drive_Test::class.java,
        Inventory_Test::class.java,
        Modem_Test::class.java,
        Monitor_Test::class.java,
        Pocket_Computer_Test::class.java,
        Printer_Test::class.java,
        Printout_Test::class.java,
        Recipe_Test::class.java,
        Relay_Test::class.java,
        Speaker_Test::class.java,
        Turtle_Test::class.java,
        Turtle_Programs_Test::class.java,
        Devices_Test::class.java,
        Device_Ids_Test::class.java,
        Pocket_Programs_Test::class.java,
        Audio_Test::class.java,
        GraalJS_Test::class.java,
    )

    private val defaultEnvironment: Holder<TestEnvironmentDefinition<*>> =
        Holder.direct(TestEnvironmentDefinition.AllOf())

    /** One holder per batch: tests are batched by their environment's holder. */
    private val batchEnvironments = mutableMapOf<String, Holder<TestEnvironmentDefinition<*>>>()

    private fun batchEnvironment(batch: String): Holder<TestEnvironmentDefinition<*>> =
        batchEnvironments.getOrPut(batch) { Holder.direct(BatchTestEnvironment()) }

    /**
     * Gather a list of all game tests.
     */
    @JvmStatic
    fun loadTests(): List<TestInstance> {
        // Set by the runGametestWithCCTweaked tasks: fail rather than pass without CC: Tweaked.
        val withCCTweaked = System.getProperty("cctest.with-cc-tweaked").toBoolean()
        if (withCCTweaked && !Coexistence_Test.isCCTweakedInstalled()) {
            throw IllegalStateException("cctest.with-cc-tweaked is set, but CC: Tweaked (computercraft) is not loaded")
        }
        val classes = if (withCCTweaked) testClasses + Coexistence_Test::class.java else testClasses
        batchEnvironments.clear()
        for (testClass in classes) {
            for (method in testClass.declaredMethods) {
                val before = method.getAnnotation(BeforeBatch::class.java) ?: continue
                (batchEnvironment(before.batch).value() as BatchTestEnvironment).setups.add { level -> safeInvoke(method, level) }
            }
        }

        val tests = mutableListOf<TestInstance>()
        for (testClass in classes) {
            for (method in testClass.declaredMethods) {
                registerTest(testClass, method, tests)
            }
        }
        return tests
    }

    private fun registerTest(testClass: Class<*>, method: Method, out: MutableList<TestInstance>) {
        val className = testClass.simpleName.lowercase()
        val testName = className + "." + method.name.lowercase()

        method.getAnnotation(GameTest::class.java)?.let { testInfo ->
            if (!TestTags.isEnabled(testInfo.tag)) return

            // Tests within a batch run concurrently, and a batch is made of the tests sharing an environment: a test
            // with a batch of its own (one which changes a global config option) gets an environment of its own.
            val environment: Holder<TestEnvironmentDefinition<*>> = when {
                testInfo.tag != TestTags.COMMON -> Holder.direct(ClientTestEnvironment())
                testInfo.batch.isNotEmpty() -> batchEnvironment(testInfo.batch)
                else -> defaultEnvironment
            }

            out.add(
                TestInstance(
                    testName,
                    TestData(
                        environment,
                        Identifier.fromNamespaceAndPath(MOD_ID, testInfo.template.ifEmpty { testName }),
                        testInfo.timeoutTicks,
                        testInfo.setupTicks,
                        testInfo.required,
                    ),
                ) { value -> safeInvoke(method, value) },
            )
            return
        }

        if (method.getAnnotation(GameTestGenerator::class.java) != null) {
            val instance =
                if (Modifier.isStatic(method.modifiers)) null else method.declaringClass.getConstructor().newInstance()

            @Suppress("UNCHECKED_CAST")
            val tests = method.invoke(instance) as Collection<TestInstance>
            out.addAll(tests)
        }
    }

    private fun safeInvoke(method: Method, value: Any) {
        try {
            var instance: Any? = null
            if (!Modifier.isStatic(method.modifiers)) {
                instance = method.declaringClass.getConstructor().newInstance()
            }
            method.invoke(instance, value)
        } catch (e: InvocationTargetException) {
            when (val cause = e.cause) {
                is RuntimeException -> throw cause
                else -> throw RuntimeException(cause)
            }
        } catch (e: ReflectiveOperationException) {
            throw RuntimeException(e)
        }
    }

    /**
     * Adds a hook that makes breaking a bone block spawn an explosion.
     *
     * It would be more Correct to register a custom block, but that's quite a lot of work, and doesn't seem worth it
     * for test code.
     *
     * See also [Turtle_Test.Breaks_exploding_block].
     */
    @JvmStatic
    fun onBeforeDestroyBlock(level: LevelAccessor, pos: BlockPos, state: BlockState): Boolean {
        if (state.block === Blocks.BONE_BLOCK && level is ServerLevel) {
            val explosionPos = Vec3.atCenterOf(pos)
            level.explode(null, explosionPos.x, explosionPos.y, explosionPos.z, 4.0f, Level.ExplosionInteraction.TNT)
            return true
        }

        return false
    }
}

/**
 * Nasty reflection to determine if computers are fully idle.
 *
 * This is horribly nasty, and should not be used as a model for any production code!
 *
 * @see [ComputerThread.isFullyIdle]
 * @see [dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestServerMixin]
 */
private object ComputerThreadReflection {
    private val lookup = MethodHandles.lookup()

    @JvmField
    val computerContext: MethodHandle = lookup.unreflectGetter(
        ServerContext::class.java.getDeclaredField("context").also { it.isAccessible = true },
    )

    @JvmField
    val isFullyIdle: MethodHandle = lookup.unreflect(
        ComputerThread::class.java.getDeclaredMethod("isFullyIdle").also { it.isAccessible = true },
    )

    fun isFullyIdle(context: ServerContext): Boolean {
        val computerContext = computerContext.invokeExact(context) as ComputerContext
        val computerThread = computerContext.computerScheduler() as ComputerThread
        return isFullyIdle.invokeExact(computerThread) as Boolean
    }
}

/**
 * An environment which runs the batch's [BeforeBatch] methods and puts the tests using it into a batch of their own
 * (environments are compared by identity).
 */
class BatchTestEnvironment : TestEnvironmentDefinition<Unit> {
    val setups = mutableListOf<(ServerLevel) -> Unit>()

    override fun setup(level: ServerLevel) = setups.forEach { it(level) }

    override fun teardown(level: ServerLevel, saveData: Unit) {}

    override fun codec(): MapCodec<BatchTestEnvironment> = CODEC

    companion object {
        @JvmField
        val CODEC: MapCodec<BatchTestEnvironment> = MapCodec.unit { BatchTestEnvironment() }
    }
}

class TestInstance(
    val name: String,
    val data: TestData<Holder<TestEnvironmentDefinition<*>>>,
    val function: Consumer<GameTestHelper>,
) {
    val id: Identifier = Identifier.fromNamespaceAndPath(TestHooks.MOD_ID, name)

    val instance: GameTestInstance
        get() =
            FunctionGameTestInstance(ResourceKey.create<Consumer<GameTestHelper>>(Registries.TEST_FUNCTION, id), data)
}
