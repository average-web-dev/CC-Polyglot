// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.Screen;
import dev.averagewebdev.ccpolyglot.core.util.PeripheralHelpers;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Represents the "environment" that a {@link Computer} exists in.
 * <p>
 * This handles storing and updating of peripherals and timers.
 *
 * <h1>Peripheral</h1>
 * We also keep track of peripherals. These are read on both threads, and only written on the main thread.
 */
public final class Environment implements IAPIEnvironment, MachineTimers {
    private final Computer computer;
    private final ComputerEnvironment environment;
    private final MetricsObserver metrics;

    private final IPeripheral[] peripherals = new IPeripheral[ComputerSide.COUNT];
    /** The devices on no side ({@link #setDevice}), by id; guarded by {@link #peripherals}. */
    private final Map<String, IPeripheral> devices = new HashMap<>();
    private @Nullable IPeripheralChangeListener peripheralListener = null;

    private final Int2ObjectMap<Timer> timers = new Int2ObjectOpenHashMap<>();
    private int nextTimerToken = 0;
    // The tick clock of MachineTimers: advanced by every tick(), together with the timers' countdown.
    private long tickCount = 0;

    Environment(Computer computer, ComputerEnvironment environment) {
        this.computer = computer;
        this.environment = environment;
        metrics = environment.getMetrics();
    }

    @Override
    public int getComputerID() {
        return computer.getID();
    }

    @Override
    public ComputerEnvironment getComputerEnvironment() {
        return environment;
    }

    @Override
    public GlobalEnvironment getGlobalEnvironment() {
        return computer.getGlobalEnvironment();
    }

    @Override
    public WorkMonitor getMainThreadMonitor() {
        return computer.getMainThreadMonitor();
    }

    @Override
    public Terminal getTerminal() {
        return computer.getTerminal();
    }

    @Override
    public Screen getScreen() {
        return computer.getScreen();
    }

    @Override
    public FileSystem getFileSystem() {
        return computer.getFileSystem();
    }

    @Override
    public void shutdown() {
        computer.shutdown();
    }

    @Override
    public void reboot() {
        computer.reboot();
    }

    @Override
    public int callingProcess() {
        return computer.callingProcess();
    }

    @Override
    public @Nullable Kernel kernel() {
        return computer.kernel();
    }

    @Override
    public void queueEvent(String event, @Nullable Object... args) {
        computer.queueEvent(event, args);
    }

    /**
     * Called when the computer starts up or shuts down, to reset any internal state.
     *
     * @see IComputerAPI#startup()
     * @see IComputerAPI#shutdown()
     */
    void reset() {
        synchronized (timers) {
            timers.clear();
        }
    }

    /**
     * Called on the main thread to update the internal state of the computer.
     */
    void tick() {
        synchronized (timers) {
            tickCount++;
            // Countdown all of our active timers
            Iterator<Int2ObjectMap.Entry<Timer>> it = timers.int2ObjectEntrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                var timer = entry.getValue();
                timer.ticksLeft--;
                if (timer.ticksLeft <= 0) {
                    // Queue the "timer" event
                    queueEvent(new CoreEvents.Timer(entry.getIntKey()));
                    it.remove();
                }
            }
        }
    }

    @Nullable
    @Override
    public IPeripheral getPeripheral(ComputerSide side) {
        synchronized (peripherals) {
            return peripherals[side.ordinal()];
        }
    }

    public void setPeripheral(ComputerSide side, @Nullable IPeripheral peripheral) {
        synchronized (peripherals) {
            var index = side.ordinal();
            var existing = peripherals[index];
            if (!PeripheralHelpers.equals(existing, peripheral)) {
                peripherals[index] = peripheral;
                if (peripheralListener != null) peripheralListener.onPeripheralChanged(side, peripheral);
            }
        }
    }

    /**
     * Attach a device that is part of the computer but on none of its sides (a turtle's module) under its id, or
     * detach it ({@code null}). The id is the caller's: such a device has no side to derive one from.
     *
     * @param id         The device's id.
     * @param peripheral The device, or {@code null} to detach the one with this id.
     */
    public void setDevice(String id, @Nullable IPeripheral peripheral) {
        synchronized (peripherals) {
            var existing = devices.get(id);
            if (PeripheralHelpers.equals(existing, peripheral)) return;

            if (peripheral == null) {
                devices.remove(id);
            } else {
                devices.put(id, peripheral);
            }
            if (peripheralListener != null) peripheralListener.onDeviceChanged(id, peripheral);
        }
    }

    /**
     * The device on no side with this id ({@link #setDevice}).
     *
     * @param id The device's id.
     * @return The device, or {@code null}.
     */
    public @Nullable IPeripheral getDevice(String id) {
        synchronized (peripherals) {
            return devices.get(id);
        }
    }

    @Override
    public void setPeripheralChangeListener(@Nullable IPeripheralChangeListener listener) {
        synchronized (peripherals) {
            peripheralListener = listener;
        }
    }

    @Nullable
    @Override
    public String getLabel() {
        return computer.getLabel();
    }

    @Override
    public void setLabel(@Nullable String label) {
        computer.setLabel(label);
    }

    @Override
    public int startTimer(long ticks) {
        synchronized (timers) {
            timers.put(nextTimerToken, new Timer(ticks));
            return nextTimerToken++;
        }
    }

    @Override
    public void cancelTimer(int id) {
        synchronized (timers) {
            timers.remove(id);
        }
    }

    /**
     * Start a timer for the JS timers. A timer started for {@code ticks} ticks fires in the {@code ticks}-th call to
     * {@link #tick()} from now, which advances the clock to {@code tickCount + ticks}.
     */
    @Override
    public Started start(long ticks) {
        synchronized (timers) {
            var id = startTimer(ticks);
            return new Started(id, tickCount + ticks);
        }
    }

    @Override
    public void cancel(int id) {
        cancelTimer(id);
    }

    @Override
    public MetricsObserver metrics() {
        return metrics;
    }

    private static class Timer {
        long ticksLeft;

        Timer(long ticksLeft) {
            this.ticksLeft = ticksLeft;
        }
    }
}
