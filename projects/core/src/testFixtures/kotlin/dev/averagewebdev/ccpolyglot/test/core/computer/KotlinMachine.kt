// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.core.computer

import dev.averagewebdev.ccpolyglot.api.scripting.IContext
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue
import dev.averagewebdev.ccpolyglot.core.machine.IMachine
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult
import kotlinx.coroutines.*
import kotlin.coroutines.CoroutineContext

/**
 * An [IMachine] which runs Kotlin functions instead.
 */
abstract class KotlinMachine(environment: MachineEnvironment) : IMachine, AbstractScriptTaskContext() {
    override val context: IContext = environment.context

    init {
        for (api in environment.apis) addApi(api)
    }

    override fun handleEvent(eventName: String?, arguments: Array<out Any?>?): MachineResult {
        if (hasEventListeners) {
            // Events carry neutral values (a modem payload); Kotlin tests compare plain Java ones.
            queueEvent(eventName, arguments?.map { if (it is ScriptValue) it.toJava() else it }?.toTypedArray())
        } else {
            val task = getTask()
            if (task != null) CoroutineScope(NeverDispatcher() + CoroutineName("Computer")).launch { task() }
        }

        return MachineResult.OK
    }

    override fun printExecutionState(out: StringBuilder) {}

    /**
     * Get the next task to execute on this computer.
     */
    protected abstract fun getTask(): (suspend KotlinMachine.() -> Unit)?

    /**
     * A [CoroutineDispatcher] which only allows resuming from the computer thread. In practice, this means the only
     * way to yield is with [pullEvent].
     */
    private class NeverDispatcher : CoroutineDispatcher() {
        private val expectedGroup = Thread.currentThread().threadGroup

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (Thread.currentThread().threadGroup != expectedGroup) {
                throw UnsupportedOperationException("Cannot perform arbitrary yields")
            }

            block.run()
        }
    }
}
