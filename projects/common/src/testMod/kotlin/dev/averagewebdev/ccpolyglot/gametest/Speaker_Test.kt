// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest

<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException
import dev.averagewebdev.ccpolyglot.gametest.api.getBlockEntity
=======
import dev.averagewebdev.ccpolyglot.gametest.api.GameTest
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.gametest.api.sequence
import dev.averagewebdev.ccpolyglot.gametest.api.thenOnComputer
import dev.averagewebdev.ccpolyglot.shared.ModRegistry
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPeripheral
<<<<<<< HEAD
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
=======
import dev.averagewebdev.ccpolyglot.test.core.assertArrayEquals
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
<<<<<<< HEAD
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
=======
            callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().identifier().toString())
                .assertArrayEquals(true)

            tryMultipleTimes(2) {
                // We could technically call this a tick later, so try twice
                callPeripheral("right", "playSound", SoundEvents.NOTE_BLOCK_HARP.key().identifier().toString())
                    .assertArrayEquals(false)
            }
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        }
    }

    /**
     * [SpeakerPeripheral.playSound] will not play records.
     */
    @GameTest
    fun Will_not_play_record(helper: GameTestHelper) = helper.sequence {
        thenOnComputer {
<<<<<<< HEAD
            val error = try {
                callPeripheral("right", "playSound", SoundEvents.MUSIC_DISC_PIGSTEP.key().location().toString())
                null
            } catch (e: ScriptException) {
                e.error
            }
            assertEquals(ScriptError.Kind.ARGUMENT_VALUE, error?.kind(), "Music discs are refused")
=======
            callPeripheral("right", "playSound", SoundEvents.MUSIC_DISC_PIGSTEP.key().identifier().toString())
                .assertArrayEquals(false)
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        }
    }
}
