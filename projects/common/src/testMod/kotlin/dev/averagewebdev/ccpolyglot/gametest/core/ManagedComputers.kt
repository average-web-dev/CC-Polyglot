// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core

import dev.averagewebdev.ccpolyglot.core.apis.SystemAPI
import dev.averagewebdev.ccpolyglot.core.host.HostMachine
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel
import dev.averagewebdev.ccpolyglot.core.machine.IMachine
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnComputer
import dev.averagewebdev.ccpolyglot.mixin.gametest.GameTestInfoAccessor
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext
import dev.averagewebdev.ccpolyglot.test.core.computer.KotlinMachine
import dev.averagewebdev.ccpolyglot.test.core.computer.ScriptTaskContext
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestAssertPosException
import net.minecraft.gametest.framework.GameTestInfo
import net.minecraft.gametest.framework.GameTestSequence
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicReference

/**
 * Provides a custom [IMachine] which allows computers to run Kotlin or JS code, depending on their ID.
 *
 * This allows writing game tests which consume script APIs, without having the overhead of starting a new computer for
 * each test.
 *
 * The JS computers run on GraalJS (Phase 18.7), with its build of the test programs and the ROM. A computer without a
 * label boots the JS OS (GraalJS_Test types into its shell); labelled ones boot `/startup.js` instead (compiled from
 * `src/testMod/ts/computer/startup.ts`), which runs `/tests/<label>.js` and reports back through [TestAPI].
 *
 * @see GameTestSequence.thenOnComputer
 */
object ManagedComputers : IMachine.Factory {
    private val LOGGER = LoggerFactory.getLogger(ManagedComputers::class.java)
    private val engine: IMachine.Factory = HostMachine.FACTORY
    private val computers: MutableMap<String, Queue<suspend ScriptTaskContext.() -> Unit>> = mutableMapOf()

    internal fun reset() {
        computers.clear()
    }

    internal fun enqueue(test: GameTestInfo, label: String, task: suspend ScriptTaskContext.() -> Unit): Monitor {
        val monitor = Monitor(test, label)
        computers.computeIfAbsent(label) { ConcurrentLinkedDeque() }.add {
            try {
                LOGGER.info("Running $label")
                task()
                monitor.result.set(Result.success(Unit))
            } catch (e: Throwable) {
                if (e !is AssertionError && e !is CancellationException) LOGGER.error("Computer $label failed", e)
                monitor.result.set(Result.failure(e))
                throw e
            } finally {
                LOGGER.info("Finished $label")
            }
        }

        ServerContext.get(test.level.server).registry().computers
            .firstOrNull { it.label == label }?.queueEvent("test_wakeup")

        return monitor
    }

    override fun create(environment: MachineEnvironment, init: Kernel.Exec): IMachine {
        val system = environment.apis.asSequence().filterIsInstance<SystemAPI>().first()
        val id = system.computerID
        val label = system.computerLabel
        return when {
            // Any id: a Kotlin machine always has a label, and the structures' ids differ between the loaders.
            label == null -> engine.create(environment, init)

            // A labelled computer runs its drive's /startup.js in place of the firmware's choice (the JS OS): the boot
            // targets are the server's, while only the labelled computers are tests.
            id != 1 -> engine.create(environment, init.withProgram(TEST_INIT))

            else -> ManagedMachine(environment, label)
        }
    }

    override fun warmUp() = engine.warmUp()

    /** The init of the labelled JS computers, in place of the firmware's choice (the JS OS). */
    private const val TEST_INIT = "/startup.js"

    private class ManagedMachine(environment: MachineEnvironment, private val label: String) :
        KotlinMachine(environment) {
        override fun getTask(): (suspend KotlinMachine.() -> Unit)? = computers[label]?.poll()
    }

    class Monitor(private val test: GameTestInfo, private val label: String) {
        internal val result = AtomicReference<Result<Unit>>()

        val isFinished
            get() = result.get() != null

        fun check() {
            val result = result.get() ?: fail("Computer $label did not finish")
            val error = result.exceptionOrNull()
            if (error != null) fail(error.message ?: error.toString())
        }

        private fun fail(message: String): Nothing {
            val computer =
                ServerContext.get(test.level.server).registry().computers.firstOrNull { it.label == label }

            val tick = (test as GameTestInfoAccessor).`computercraft$getTick`()
            if (computer == null) {
                throw GameTestAssertException(Component.literal(message), tick)
            } else {
                val pos = computer.position
<<<<<<< HEAD
                val relativePos = pos.subtract(test.structureBlockPos!!)
                throw GameTestAssertPosException(message, pos, relativePos, (test as GameTestInfoAccessor).`cc_polyglot$getTick`())
=======
                val relativePos = pos.subtract(test.testOrigin)
                throw GameTestAssertPosException(Component.literal(message), pos, relativePos, tick)
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            }
        }
    }
}
