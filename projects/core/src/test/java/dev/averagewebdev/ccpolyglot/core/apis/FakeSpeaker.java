// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.peripheral.AttachedComputerSet;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * A stand-in for the speaker block: it buffers one chunk of audio at a time like the real one, reports room with
 * {@code speaker_audio_empty} a few milliseconds after taking a chunk, and records what it was given ({@link #log}).
 */
public class FakeSpeaker implements IPeripheral {
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        var thread = new Thread(r, "fake-speaker");
        thread.setDaemon(true);
        return thread;
    });

    private final AttachedComputerSet computers = new AttachedComputerSet();
    private final List<String> log = new ArrayList<>();
    private final long emptyAfterMillis;
    private boolean buffered;

    public FakeSpeaker(long emptyAfterMillis) {
        this.emptyAfterMillis = emptyAfterMillis;
    }

    @Override
    public String getType() {
        return "speaker";
    }

    @Override
    public void attach(IComputerAccess computer) {
        computers.add(computer);
    }

    @Override
    public void detach(IComputerAccess computer) {
        computers.remove(computer);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return this == other;
    }

    @ScriptFunction
    public final synchronized Outcome<Boolean> playNote(String instrument, Optional<Double> volume, Optional<Double> pitch) {
        log.add("note " + instrument + " " + number(volume.orElse(1.0)) + " " + number(pitch.orElse(1.0)));
        return Outcome.done(true);
    }

    @ScriptFunction
    public final synchronized Outcome<Boolean> playSound(String name, Optional<Double> volume, Optional<Double> pitch) {
        log.add("sound " + name + " " + number(volume.orElse(1.0)) + " " + number(pitch.orElse(1.0)));
        if (name.endsWith("busy")) return Outcome.nothing(false, "Another sound is already playing");
        return Outcome.done(true);
    }

    @ScriptFunction
    public final Outcome<Boolean> playAudio(IContext context, ByteBuffer audio, Optional<Double> volume) throws ScriptException {
        synchronized (this) {
            if (buffered) return Outcome.nothing(false, "Audio buffer is full");
            buffered = true;
            log.add("audio " + audio.remaining() + " " + number(volume.orElse(1.0)));
        }
        TIMER.schedule(() -> {
            synchronized (this) {
                buffered = false;
            }
            computers.forEach(c -> c.queueEvent("speaker_audio_empty", c.getAttachmentName()));
        }, emptyAfterMillis, TimeUnit.MILLISECONDS);
        return Outcome.done(true);
    }

    @ScriptFunction
    public final synchronized void stop() {
        log.add("stop");
        buffered = false;
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** What the speaker was asked to do, in order. */
    @ScriptFunction
    public final synchronized List<String> log() {
        return new ArrayList<>(log);
    }
}
