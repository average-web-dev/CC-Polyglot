// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

import dev.averagewebdev.ccpolyglot.api.scripting.Outcome
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnComputer
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPeripheral
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.sounds.SoundEvents
import org.junit.jupiter.api.Assertions.assertEquals
import java.util.Optional

class Speaker_Test {
    /**
     * [SpeakerPeripheral.playSound] plays nothing if there is already a sound queued.
     */
    @GameTest
    fun Fails_to_play_multiple_sounds(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
            val sound = SoundEvents.NOTE_BLOCK_HARP.key().location().toString()
            var results: List<Outcome<Boolean>>? = null
            // Both calls in one main-thread task: the speaker's tick plays a queued sound and frees the speaker, so a
            // tick between two calls from the computer thread (a busy server) would let the second one play too.
            context.executeMainThreadTask {
                val speaker = helper.getBlockEntity(BlockPos(1, 2, 2), ModRegistry.BlockEntities.SPEAKER.get()).peripheral() as SpeakerPeripheral
                results = listOf(
                    speaker.playSound(context, sound, Optional.empty(), Optional.empty()),
                    speaker.playSound(context, sound, Optional.empty(), Optional.empty()),
                )
                null
            }.await()

            assertEquals(listOf(Outcome.done(true), Outcome.nothing(false, "Another sound is already playing")), results)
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
