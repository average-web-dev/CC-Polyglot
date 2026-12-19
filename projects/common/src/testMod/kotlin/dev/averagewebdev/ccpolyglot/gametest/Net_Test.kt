// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/**
 * The networking of M5 (`dgram`, `dns`, `rednet`, `ping`, `rednet-repeat`, `gps`) between several computers. The
 * computers have ids 2 to 14, so that their addresses differ (see CCTestCommand); the test programs are in
 * `ts/computer/tests/net_test.*.ts`.
 */
class Net_Test {
    /** Unicast and broadcast datagrams, hostname lookup (and its timeout), ping and rednet between two computers. */
    @GameTest(timeoutTicks = NETWORK)
    fun Messages(helper: GameTestHelper) = helper.sequence {
        thenComputerOk("a")
    }

    /** Two computers on separate wired networks talk through a third that runs the repeater as a service (systemctl). */
    @GameTest(timeoutTicks = NETWORK)
    fun Repeater(helper: GameTestHelper) = helper.sequence {
        thenComputerOk("a")
    }

    /**
     * The same wire format from JS and Lua: dgram values, a hostname lookup and rednet between a JS computer and a Lua
     * one, in both directions (`net_test.lua_wire.js.ts`, `lua/computer/tests/net_test.lua_wire.lua.lua`). A wired
     * network of their own, apart from the wireless tests; GPS needs wireless modems (`Craftos_Test.Mixed_network`).
     */
    @GameTest(timeoutTicks = LUA_NETWORK)
    fun Lua_wire(helper: GameTestHelper) = helper.sequence {
        thenComputerOk("js")
        thenComputerOk("lua")
    }

    /**
     * `gps locate` with four hosts finds the client's modem, also one that is not in the plane of the first three hosts
     * (their two mirrored answers are told apart by the fourth). In a batch of its own, as every wireless GPS test (the
     * formats of CraftOS and the JS OS are one since 20.7): their hosts would answer each other's clients (and they lose
     * their modems at the end, for the same reason).
     */
    @GameTest(timeoutTicks = NETWORK, batch = "net_gps")
    fun Gps(helper: GameTestHelper) = helper.sequence {
        helper.removeWirelessModemsAtEnd()
        thenComputerOk("client")
        thenComputerOk("space")
    }
}

/** Cold ROM starts and datagrams that are repeated until they are answered. */
private const val NETWORK: Int = Timeouts.SECOND * 120

/** A cold Lua start and a JS netd beside it take real time, in which the game ticks run fast. */
private const val LUA_NETWORK: Int = Timeouts.SECOND * 600
