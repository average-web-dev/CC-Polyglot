// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.gametest.api.*
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPeripheral
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import org.junit.jupiter.api.Assertions.assertFalse

/** The audio programs of M9; the test programs are in `ts/computer/tests/audio_test.*.ts`. */
class Audio_Test {
    /**
     * A DFPWM file plays on two speakers (`Audio`, streamed with back-pressure), and stops: on `pause()` and when the
     * program playing it is ended with Ctrl+C.
     */
    @GameTest(timeoutTicks = LONG)
    fun Plays_dfpwm(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
        // The speakers apply a stop with their next update.
        thenIdle(40)
        thenExecute {
            for (x in listOf(1, 3)) {
                val speaker = helper.getBlockEntity(BlockPos(x, 2, 2), ModRegistry.BlockEntities.SPEAKER.get())
                assertFalse((speaker.peripheral() as SpeakerPeripheral).madeSound(), "The speaker at x=$x is silent")
            }
        }
    }

    /** `dj play` and `dj stop` with a music disc in the drive. */
    @GameTest(timeoutTicks = LONG)
    fun Dj(helper: GameTestHelper) = helper.sequence {
        thenComputerOk()
    }
}

/** Programs start a cold ROM. */
// The speakers play in real time; test ticks can run faster, so the tick timeout has to be generous.
private const val LONG: Int = Timeouts.SECOND * 1200
