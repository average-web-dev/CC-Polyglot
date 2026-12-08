// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.gametest

import dev.averagewebdev.ccrhino.api.scripting.Result as ScriptResult
import dev.averagewebdev.ccrhino.gametest.api.sequence
import dev.averagewebdev.ccrhino.gametest.api.thenOnComputer
import dev.averagewebdev.ccrhino.gametest.api.tryMultipleTimes
import dev.averagewebdev.ccrhino.shared.peripheral.speaker.SpeakerPeripheral
import dev.averagewebdev.ccrhino.test.core.assertArrayEquals
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.sounds.SoundEvents

class Speaker_Test {
    /**
     * [SpeakerPeripheral.playSound] fails if there is already a sound queued.
     */
    @GameTest
    fun Fails_to_play_multiple_sounds(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().location().toString())
                .assertArrayEquals(ScriptResult.succeed())

            tryMultipleTimes(2) {
                // We could technically call this a tick later, so try twice
                callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().location().toString())
                    .assertArrayEquals(ScriptResult.fail("Another sound is already playing"))
            }
        }
    }

    /**
     * [SpeakerPeripheral.playSound] will not play records.
     */
    @GameTest
    fun Will_not_play_record(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            callPeripheral("right", "playSound", SoundEvents.MUSIC_DISC_PIGSTEP.key().location().toString())
                .assertArrayEquals(ScriptResult.fail("Cannot play music discs"))
        }
    }
}
