// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A modem without a world, for the tests of the networking libraries: it records what is transmitted, and the test
 * program lets it "receive" messages. The method names are those of the real modem.
 */
public class FakeModem implements IPeripheral {
    private final boolean wireless;
    private final Set<Integer> channels = new HashSet<>();
    private final List<Object> sent = new ArrayList<>();
    private final List<Object> transmissions = new ArrayList<>();
    private volatile boolean full;

    public FakeModem(boolean wireless) {
        this.wireless = wireless;
    }

    @Override
    public String getType() {
        return "modem";
    }

    @ScriptFunction
    public final synchronized void open(int channel) throws ScriptException {
        if (full) throw new ScriptException("Too many open channels");
        channels.add(channel);
    }

    @ScriptFunction
    public final synchronized boolean isOpen(int channel) {
        return channels.contains(channel);
    }

    @ScriptFunction
    public final synchronized void close(int channel) {
        channels.remove(channel);
    }

    @ScriptFunction
    public final synchronized void closeAll() {
        channels.clear();
    }

    /** Behave like a modem with every channel in use. */
    @ScriptFunction
    public final void setFull(boolean value) {
        full = value;
    }

    @ScriptFunction
    public final boolean isWireless() {
        return wireless;
    }

    @ScriptFunction
    public final synchronized void transmit(int channel, int replyChannel, ScriptValue payload) {
        sent.add(payload);
        transmissions.add(Arrays.asList(channel, replyChannel, payload));
    }

    @ScriptFunction
    public final synchronized List<Object> sent() {
        return new ArrayList<>(sent);
    }

    /** What was transmitted, each as {@code [channel, replyChannel, payload]}. */
    @ScriptFunction
    public final synchronized List<Object> transmissions() {
        return new ArrayList<>(transmissions);
    }

    @ScriptFunction
    public final synchronized void clearSent() {
        sent.clear();
        transmissions.clear();
    }

    /** Queue a {@code modem_message} with a reply channel of its own. */
    @ScriptFunction
    public final void deliverReply(IComputerAccess computer, String name, int channel, int replyChannel, ScriptValue payload, double distance) {
        computer.queueEvent("modem_message", name, channel, replyChannel, payload, distance);
    }

    /** Queue a {@code modem_message} as if a modem with the name {@code name} had heard {@code payload}. */
    @ScriptFunction
    public final void deliver(IComputerAccess computer, String name, int channel, ScriptValue payload, double distance) {
        computer.queueEvent("modem_message", name, channel, channel, payload, distance);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return this == other;
    }
}
