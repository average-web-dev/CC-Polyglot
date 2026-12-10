// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.apis.FakeSpeaker;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The {@code speaker} program on the real boot (M9): it plays until the sound ends or Ctrl+C, then the speakers are silent. */
class StdioAudioTest {
    private static MemoryMount files() {
        var silence = new byte[8192 * 4];
        Arrays.fill(silence, (byte) 0x55);
        return new MemoryMount().addFile("music.dfpwm", silence);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    private static long count(FakeSpeaker speaker, String prefix) {
        return speaker.log().stream().filter(line -> line.startsWith(prefix)).count();
    }

    @Test
    void speaker_play_ends_on_ctrl_c_and_silences_the_speaker() {
        var speaker = new FakeSpeaker(20);
        try (var h = TerminalHarness.boot(files(), x -> x.getEnvironment().setPeripheral(ComputerSide.LEFT, speaker))) {
            waitForPrompt(h);
            h.enter("speaker play /music.dfpwm");
            h.waitFor("the speaker getting audio", x -> count(speaker, "audio") >= 1);
            h.ctrl('C');
            waitForPrompt(h);
            h.waitFor("the speaker being stopped", x -> count(speaker, "stop") >= 1);
            var chunks = count(speaker, "audio");
            h.ticks(40);
            assertEquals(chunks, count(speaker, "audio"), "no more audio after Ctrl+C\n" + h.dump());
            assertEquals(-1, h.rowOf("speaker:"), "Ctrl+C is no error\n" + h.dump());
        }
    }

    @Test
    void speaker_play_ends_when_its_speaker_is_detached() {
        // A speaker that never reports room: the program is waiting for it when it goes away.
        var speaker = new FakeSpeaker(600_000);
        var computer = new AtomicReference<Computer>();
        try (var h = TerminalHarness.boot(files(), x -> {
            computer.set(x);
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, speaker);
        })) {
            waitForPrompt(h);
            h.enter("speaker play /music.dfpwm");
            h.waitFor("the speaker getting audio", x -> count(speaker, "audio") >= 1);
            h.ticks(5);
            computer.get().getEnvironment().setPeripheral(ComputerSide.LEFT, null);
            h.waitFor("the error", x -> x.rowOf("All speakers were detached") >= 0, 20);
            waitForPrompt(h);
        }
    }

    @Test
    void speaker_play_reports_a_missing_file_once() {
        try (var h = TerminalHarness.boot(files(), x -> x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeSpeaker(20)))) {
            waitForPrompt(h);
            h.enter("speaker play /nothing.dfpwm");
            h.waitForText("speaker: /nothing.dfpwm:");
            waitForPrompt(h);
            h.ticks(10);
            var rows = 0;
            for (var y = 0; y < 19; y++) if (h.line(y).contains("speaker: /nothing.dfpwm:")) rows++;
            assertEquals(1, rows, h.dump());
        }
    }
}
