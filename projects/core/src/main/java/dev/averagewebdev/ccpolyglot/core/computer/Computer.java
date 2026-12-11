// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccpolyglot.api.scripting.Events;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptTask;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.apis.events.RedstoneEvent;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadScheduler;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.redstone.RedstoneState;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.tty.Screen;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents a computer which may exist in-world or elsewhere.
 * <p>
 * Note, this class has several (read: far, far too many) responsibilities, so can get a little unwieldy at times.
 *
 * <ul>
 * <li>Updates the {@link Environment}.</li>
 * <li>Keeps track of whether the computer is on and blinking.</li>
 * <li>Monitors whether the computer's visible state (redstone, on/off/blinking) has changed.</li>
 * <li>Passes commands and events to the {@link ComputerExecutor}.</li>
 * <li>Passes main thread tasks to the {@link MainThreadScheduler.Executor}.</li>
 * </ul>
 */
public class Computer {
    // Various properties of the computer
    private final int id;
    private @Nullable String label = null;

    // Read-only fields about the computer
    private final GlobalEnvironment globalEnvironment;
    private final Terminal terminal;
    private final Screen screen;
    private final ComputerExecutor executor;
    private final MainThreadScheduler.Executor serverExecutor;

    /**
     * An internal counter for {@link ScriptTask} ids.
     *
     * @see IContext#issueMainThreadTask(ScriptTask)
     * @see #getUniqueTaskId()
     */
    private final AtomicLong lastTaskId = new AtomicLong();

    // Additional state about the computer and its environment.
    private final Environment internalEnvironment;
    private final RedstoneState redstone = new RedstoneState();
    private volatile @Nullable ComputerLog log;

    public Computer(ComputerContext context, ComputerEnvironment environment, Terminal terminal, int id) {
        if (id < 0) throw new IllegalStateException("Id has not been assigned");
        this.id = id;
        globalEnvironment = context.globalEnvironment();
        this.terminal = terminal;
        screen = new Screen(terminal, terminal.isColour() ? Math.max(1, CoreConfig.advancedConsoles) : 1);
        screen.setOnShow(console -> queueEvent(new CoreEvents.ConsoleShow(console)));
        screen.setOnInterrupt(tty -> queueEvent(new CoreEvents.Terminate(tty)));
        screen.setOnSuspend(tty -> queueEvent(new CoreEvents.TtySuspend(tty)));

        internalEnvironment = new Environment(this, environment);
        executor = new ComputerExecutor(this, environment, context);
        serverExecutor = context.mainThreadScheduler().createExecutor(environment.getMetrics());
    }

    GlobalEnvironment getGlobalEnvironment() {
        return globalEnvironment;
    }

    FileSystem getFileSystem() {
        return executor.getFileSystem();
    }

    Terminal getTerminal() {
        return terminal;
    }

    /** The terminate button: stop the program on the visible console (every program while the screen is inactive). */
    public void terminate() {
        queueEvent(new CoreEvents.Terminate(screen.terminateTarget()));
    }

    /** The virtual consoles on this computer's screen. */
    public Screen getScreen() {
        return screen;
    }

    /**
     * Log what the computer does to {@code log} from now on (or stop with {@code null}, closing the one before): the
     * lines its consoles show, the processes' starts and ends, boots and failures.
     */
    public void setLog(@Nullable ComputerLog log) {
        var previous = this.log;
        if (previous == log) return;
        this.log = log;
        screen.setLineListener(log == null ? null : (console, text) -> log.write("tty" + console, text));
        if (previous != null) previous.close();
    }

    public @Nullable ComputerLog getLog() {
        return log;
    }

    /** Write {@code text} to the computer's log, if it has one. */
    void log(String source, String text) {
        var log = this.log;
        if (log != null) log.write(source, text);
    }

    public Environment getEnvironment() {
        return internalEnvironment;
    }

    public RedstoneState getRedstone() {
        return redstone;
    }

    public IAPIEnvironment getAPIEnvironment() {
        return internalEnvironment;
    }

    public boolean isOn() {
        return executor.isOn();
    }

    public void turnOn() {
        executor.queueDelayedStart();
    }

    public void shutdown() {
        executor.queueStop(false, false);
    }

    public void reboot() {
        executor.queueStop(true, false);
    }

    public void unload() {
        executor.queueStop(false, true);
    }

    /** The kernel while the computer is on. */
    @Nullable
    Kernel kernel() {
        return executor.kernel();
    }

    /** The process calling a native function now (see {@link IAPIEnvironment#callingProcess}). */
    int callingProcess() {
        return executor.callingProcess();
    }

    public void queueEvent(String event, @Nullable Object @Nullable [] args) {
        executor.queueEvent(event, args);
    }

    /**
     * Queue an event described by an {@link Event}-annotated record: the event name and arguments are
     * derived from the record's annotation and components. This is a typed convenience over
     * {@link #queueEvent(String, Object[])}, which remains available for dynamic events.
     *
     * @param event An {@code @Event} record, e.g. {@code new RedstoneEvent(side.getName(), strength)}.
     */
    public void queueEvent(Record event) {
        queueEvent(Events.name(event), Events.arguments(event));
    }

    /**
     * Queue a task to be run on the main thread, using {@link MainThreadScheduler}.
     *
     * @param runnable The task to run
     * @return If the task was successfully queued (namely, whether there is space on it).
     */
    public boolean queueMainThread(Runnable runnable) {
        return serverExecutor.enqueue(runnable);
    }

    public WorkMonitor getMainThreadMonitor() {
        return serverExecutor;
    }

    public int getID() {
        return id;
    }

    @Nullable
    public String getLabel() {
        return label;
    }

    public void setLabel(@Nullable String label) {
        this.label = label;
    }

    public void tick() {
        executor.tick();

        // Update the environment's internal state. We fire a separate "redstone" event for each side whose input has
        // changed, passing the side's name and current input strength along.
        var changedSides = redstone.pollInputChanges();
        for (var side : ComputerSide.values()) {
            if ((changedSides & (1 << side.ordinal())) != 0) {
                queueEvent(new RedstoneEvent(side.getName(), redstone.getInput(side)));
            }
        }
        internalEnvironment.tick();
        screen.tick();
    }

    /**
     * Get a bitmask returning which sides on the computer have changed, resetting the internal state.
     *
     * @return What sides on the computer have changed.
     */
    public int pollRedstoneChanges() {
        return redstone.updateOutput();
    }

    public boolean isBlinking() {
        if (!isOn() || !terminal.getCursorBlink()) return false;

        var cursorX = terminal.getCursorX();
        var cursorY = terminal.getCursorY();
        return cursorX >= 0 && cursorX < terminal.getWidth() && cursorY >= 0 && cursorY < terminal.getHeight();
    }

    public void addApi(IComputerAPI api) {
        executor.addApi(api);
    }

    public void addApi(IComputerAPI api, ApiLifecycle lifecycleHooks) {
        executor.addApi(api, lifecycleHooks);
    }

    public long getUniqueTaskId() {
        return lastTaskId.incrementAndGet();
    }
}
