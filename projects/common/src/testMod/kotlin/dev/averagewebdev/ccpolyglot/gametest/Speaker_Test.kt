// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.scripting.Outcome
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnComputer
import dev.averagewebdev.ccpolyglot.gametest.api.tryMultipleTimes
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPeripheral
import dev.averagewebdev.ccpolyglot.test.core.assertArrayEquals
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.sounds.SoundEvents
import org.junit.jupiter.api.Assertions.assertEquals

class Speaker_Test {
    /**
     * [SpeakerPeripheral.playSound] plays nothing if there is already a sound queued.
     */
    @GameTest
    fun Fails_to_play_multiple_sounds(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().location().toString())
                .assertArrayEquals(Outcome.done(true))

            tryMultipleTimes(2) {
                // We could technically call this a tick later, so try twice
                callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().location().toString())
                    .assertArrayEquals(Outcome.nothing(false, "Another sound is already playing"))
            }
        }
    }

    /**
     * [SpeakerPeripheral.playSound] will not play records.
     */
    @GameTest
    fun Will_not_play_record(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            val error = try {
                callPeripheral("right", "playSound", SoundEvents.MUSIC_DISC_PIGSTEP.key().location().toString())
                null
            } catch (e: ScriptException) {
                e.error
            }
            assertEquals(ScriptError.Kind.ARGUMENT_VALUE, error?.kind(), "Music discs are refused")
        }
    }
}
