// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.core.apis;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.Screen;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;

public abstract class BasicApiEnvironment implements IAPIEnvironment {
    private final BasicEnvironment environment;
    private @Nullable String label;

    public BasicApiEnvironment(BasicEnvironment environment) {
        this.environment = environment;
    }

    @Override
    public int getComputerID() {
        return 0;
    }

    @Override
    public ComputerEnvironment getComputerEnvironment() {
        return environment;
    }

    @Override
    public GlobalEnvironment getGlobalEnvironment() {
        return environment;
    }

    @Override
    public WorkMonitor getMainThreadMonitor() {
        throw new IllegalStateException("Main thread monitor not available");
    }

    @Override
    public Terminal getTerminal() {
        throw new IllegalStateException("Terminal not available");
    }

    @Override
    public Screen getScreen() {
        throw new IllegalStateException("Screen not available");
    }

    @Override
    public FileSystem getFileSystem() {
        throw new IllegalStateException("Filesystem not available");
    }

    @Override
    public void shutdown() {
    }

    @Override
    public void reboot() {
    }

    @Override
    public void setPeripheralChangeListener(@Nullable IPeripheralChangeListener listener) {
    }

    @Nullable
    @Override
    public IPeripheral getPeripheral(ComputerSide side) {
        return null;
    }

    @Nullable
    @Override
    public String getLabel() {
        return label;
    }

    @Override
    public void setLabel(@Nullable String label) {
        this.label = label;
    }

    @Override
    public int startTimer(long ticks) {
        throw new IllegalStateException("Cannot start timers");
    }

    @Override
    public void cancelTimer(int id) {
    }

    @Override
    public MetricsObserver metrics() {
        return environment.getMetrics();
    }
}
