// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.core.apis;

import dev.averagewebdev.ccrhino.api.peripheral.IPeripheral;
import dev.averagewebdev.ccrhino.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccrhino.api.scripting.Events;
import dev.averagewebdev.ccrhino.core.computer.ComputerEnvironment;
import dev.averagewebdev.ccrhino.core.computer.ComputerSide;
import dev.averagewebdev.ccrhino.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.metrics.Metric;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
import dev.averagewebdev.ccrhino.core.metrics.OperationTimer;
import dev.averagewebdev.ccrhino.core.terminal.Terminal;
import dev.averagewebdev.ccrhino.core.tty.Screen;
import org.jspecify.annotations.Nullable;

public interface IAPIEnvironment {
    String TIMER_EVENT = "timer";

    @FunctionalInterface
    interface IPeripheralChangeListener {
        void onPeripheralChanged(ComputerSide side, @Nullable IPeripheral newPeripheral);
    }

    int getComputerID();

    ComputerEnvironment getComputerEnvironment();

    GlobalEnvironment getGlobalEnvironment();

    WorkMonitor getMainThreadMonitor();

    Terminal getTerminal();

    /** The virtual consoles on the computer's screen. */
    Screen getScreen();

    FileSystem getFileSystem();

    void shutdown();

    void reboot();

    void queueEvent(String event, @Nullable Object... args);

    /** Queue an {@link dev.averagewebdev.ccrhino.api.scripting.Event @Event} record (see {@link Events}). */
    default void queueEvent(Record event) {
        queueEvent(Events.name(event), Events.arguments(event));
    }

    /** The engine the computer runs on ({@link dev.averagewebdev.ccrhino.core.engine.MachineEngines#NAMES}). */
    default String engine() {
        return dev.averagewebdev.ccrhino.core.engine.MachineEngines.DEFAULT;
    }

    /** The server's default engine, which computers without a choice of their own boot with. */
    default String defaultEngine() {
        return dev.averagewebdev.ccrhino.core.engine.MachineEngines.DEFAULT;
    }

    /**
     * The process calling a native function now ({@link dev.averagewebdev.ccrhino.core.kernel.Kernel#caller}), for
     * functions only the OS (the root process) may call. Without a kernel (tests) the root.
     */
    default int callingProcess() {
        return dev.averagewebdev.ccrhino.core.kernel.Kernel.ROOT;
    }

    /** The computer's kernel while it is on, or {@code null} (off, or tests without one). */
    default dev.averagewebdev.ccrhino.core.kernel.@Nullable Kernel kernel() {
        return null;
    }

    void setPeripheralChangeListener(@Nullable IPeripheralChangeListener listener);

    @Nullable
    IPeripheral getPeripheral(ComputerSide side);

    @Nullable
    String getLabel();

    void setLabel(@Nullable String label);

    int startTimer(long ticks);

    void cancelTimer(int id);

    MetricsObserver metrics();

    default void observe(Metric.Event event, long change) {
        metrics().observe(event, change);
    }

    default void observe(Metric.Counter counter) {
        metrics().observe(counter);
    }

    default OperationTimer time(Metric.Event event) {
        return OperationTimer.start(metrics(), event);
    }
}
