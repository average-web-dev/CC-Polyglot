// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.core.computer

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI
import dev.averagewebdev.ccpolyglot.api.scripting.IContext
import dev.averagewebdev.ccpolyglot.api.scripting.ObjectArguments
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment
import dev.averagewebdev.ccpolyglot.test.core.apis.BasicApiEnvironment
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ScriptTaskRunner : AbstractScriptTaskContext() {
    private val apis = mutableListOf<IComputerAPI>()

    val environment: IAPIEnvironment = object : BasicApiEnvironment(BasicEnvironment()) {
        override fun queueEvent(event: String?, vararg args: Any?) = this@ScriptTaskRunner.queueEvent(event, args)
    }

    override val context =
        IContext { throw ScriptException("Cannot queue main thread task") }

    fun <T : IComputerAPI> addApi(api: T): T {
        super.addApi(api)
        apis.add(api)
        api.startup()
        return api
    }

    /**
     * Call the script function [name] of [target] with [args], through the generated argument parsing (as a script
     * would), and return its one result.
     */
    fun call(target: Any, name: String, vararg args: Any?): Any? {
        val method = methods.getSelfMethods(target)[name] ?: throw IllegalArgumentException("No method $name on $target")
        return method.apply(target, context, ObjectArguments(*args)).result?.firstOrNull()
    }

    override fun close() {
        super.close()
        environment.shutdown()
    }

    companion object {
        private val methods = ApiMethodSupplier.create(listOf())


        fun runTest(timeout: Duration = 5.seconds, fn: suspend ScriptTaskRunner.() -> Unit) {
            runBlocking {
                withTimeout(timeout) {
                    ScriptTaskRunner().use { fn(it) }
                }
            }
        }
    }
}
