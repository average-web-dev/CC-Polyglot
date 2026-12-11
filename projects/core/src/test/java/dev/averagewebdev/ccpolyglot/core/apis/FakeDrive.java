// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A disk drive with (or without) a music disc, recording what it was asked to do ({@link #log}). */
public class FakeDrive implements IPeripheral {
    private final @Nullable String title;
    private final List<String> log = new ArrayList<>();

    public FakeDrive(@Nullable String title) {
        this.title = title;
    }

    @Override
    public String getType() {
        return "drive";
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return this == other;
    }

    @ScriptFunction
    public final boolean hasAudio() {
        return title != null;
    }

    @ScriptFunction
    public final @Nullable String getAudioTitle() {
        return title;
    }

    @ScriptFunction
    public final synchronized void playAudio() {
        log.add("play");
    }

    @ScriptFunction
    public final synchronized void stopAudio() {
        log.add("stop");
    }

    @ScriptFunction
    public final synchronized List<String> log() {
        return new ArrayList<>(log);
    }
}
