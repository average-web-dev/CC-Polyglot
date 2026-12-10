// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import com.google.errorprone.annotations.concurrent.GuardedBy;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.*;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PtyAPI;
import dev.averagewebdev.ccpolyglot.core.apis.tty.ScreenAPI;
import dev.averagewebdev.ccpolyglot.core.computer.computerthread.ComputerScheduler;
import dev.averagewebdev.ccpolyglot.core.computer.computerthread.ComputerThread;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.engine.IMachine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.engine.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.engine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.engine.MachineException;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.core.util.Colour;
import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

/**
 * The main task queue and executor for a single computer. This handles turning on and off a computer, as well as
 * running events.
 * <p>
 * When the computer is instructed to turn on or off, or handle an event, we queue a task and register this to be
 * executed on the {@link ComputerThread}. Note, as we may be starting many events in a single tick, the external
 * cannot lock on anything which may be held for a long time.
 * <p>
 * The executor is effectively composed of two separate queues. Firstly, we have a "single element" queue
 * {@link #command} which determines which state the computer should transition too. This is set by
 * {@link #queueStart()} and {@link #queueStop(boolean, boolean)}.
 * <p>
 * When a computer is on, we simply push any events onto to the {@link #eventQueue}.
 * <p>
 * Both queues are run from the {@link #work()} method, which tries to execute a command if one exists, or resumes the
 * machine with an event otherwise.
 * <p>
 * One final responsibility for the executor is calling {@link IComputerAPI#update()} every tick, via the {@link #tick()}
 * method. This should only be called when the computer is actually on ({@link #isOn}).
 */
final class ComputerExecutor implements ComputerScheduler.Worker {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerExecutor.class);
    private static final int QUEUE_LIMIT = 256;

    /**
     * The minimum number of ticks between two starts requested through {@link #queueDelayedStart()}.
     *
     * @see #ticksSinceStart
     */
    private static final int START_DELAY = 50;

    private final Computer computer;
    private final ComputerEnvironment computerEnvironment;
    private final MetricsObserver metrics;
    private final List<ApiWrapper> apis = new ArrayList<>();
    private final MethodSupplier<ApiMethod> scriptMethods;

    private @Nullable FileSystem fileSystem;

    /** The computer's kernel, which hosts the machine (the engine) while the computer is on. */
    private @Nullable Kernel kernel;

    /**
     * Whether the computer is currently on. This is set to false when a shutdown starts, or when turning on completes
     * (but just before the machine is started).
     *
     * @see #isOnLock
     */
    private volatile boolean isOn = false;

    /**
     * The lock to acquire when you need to modify the "on state" of a computer.
     * <p>
     * We hold this lock when running any command, and attempt to hold it when updating APIs. This ensures you don't
     * update APIs while also starting/stopping them.
     *
     * @see #isOn
     * @see #tick()
     * @see #turnOn()
     * @see #shutdown()
     */
    private final ReentrantLock isOnLock = new ReentrantLock();

    /**
     * A lock used for any changes to {@link #eventQueue} or {@link #command}. This will be used on the main thread,
     * so locks should be kept as brief as possible.
     */
    private final Object queueLock = new Object();

    /**
     * The command that {@link #work()} should execute on the computer thread.
     * <p>
     * One sets the command with {@link #queueStart()} and {@link #queueStop(boolean, boolean)}. Neither of these will
     * queue a new event if there is an existing one in the queue.
     * <p>
     * Note, if command is not {@code null}, then some command is scheduled to be executed. Otherwise it is not
     * currently in the queue (or is currently being executed).
     */
    @GuardedBy("queueLock")
    private volatile @Nullable StateCommand command;

    /**
     * The queue of events which should be executed when this computer is on.
     * <p>
     * Note, this should be empty if this computer is off - it is cleared on shutdown and when turning on again.
     */
    @GuardedBy("queueLock")
    private final Queue<Event> eventQueue = new ArrayDeque<>(4);

    /**
     * Whether this computer was paused (and so should resume without pulling an event) or not.
     *
     * @see #timeRemaining
     * @see #work()
     * @see #resumeMachine(String, Object[])
     */
    private boolean wasPaused;

    /**
     * The amount of time this computer can run for before being interrupted. This is only defined when
     * {@link #wasPaused} is set.
     */
    private long timeRemaining = 0;

    /**
     * Whether this executor has been closed, and will no longer accept any incoming commands or events.
     *
     * @see #queueStop(boolean, boolean)
     */
    @GuardedBy("queueLock")
    private boolean closed;

    private @Nullable WritableMount rootMount;

    /** The server's default engine. */
    private final IMachine.Factory defaultFactory;
    /** The engine of the current (or last) boot: the computer's choice or the default, fixed at {@link #turnOn}. */
    private volatile IMachine.Factory machineFactory;

    private final ComputerScheduler.Executor executor;

    /**
     * Whether the computer will be {@linkplain #queueStart() started} once the start delay has passed. Cleared on
     * shutdown, so that a start requested just before a shutdown does not turn the computer back on.
     *
     * @see #queueDelayedStart()
     */
    private volatile boolean startRequested;

    /**
     * Number of ticks since a start was last queued, used to debounce {@link #queueDelayedStart()}. Only updated on
     * the main thread, so this counts from when {@link StateCommand#TURN_ON} was <em>queued</em>, not from when the
     * computer finished starting.
     *
     * @see #START_DELAY
     */
    private int ticksSinceStart = -1;

    ComputerExecutor(Computer computer, ComputerEnvironment computerEnvironment, ComputerContext context) {
        this.computer = computer;
        this.computerEnvironment = computerEnvironment;
        metrics = computerEnvironment.getMetrics();
        machineFactory = defaultFactory = context.machineFactory();
        scriptMethods = context.scriptMethods();
        executor = context.computerScheduler().createExecutor(this, metrics);

        var environment = computer.getAPIEnvironment();

        // Add all default APIs to the loaded list.
        addApi(new RedstoneAPI(computer.getRedstone()));
        addApi(new FSAPI(environment));
        addApi(new PeripheralAPI(environment, context.peripheralMethods()));
        addApi(new SystemAPI(environment));
        addApi(new PtyAPI(environment));
        addApi(new CodecAPI());
        addApi(new ScreenAPI(environment));
        if (CoreConfig.httpEnabled) addApi(new HTTPAPI(environment));
    }

    @Override
    public int getComputerID() {
        return computer.getID();
    }

    boolean isOn() {
        return isOn;
    }

    FileSystem getFileSystem() {
        var fileSystem = this.fileSystem;
        if (fileSystem == null) throw new IllegalStateException("FileSystem has not been created yet");
        return fileSystem;
    }

    void addApi(IComputerAPI api) {
        apis.add(new ApiWrapper(api, null));
    }

    void addApi(IComputerAPI api, ApiLifecycle lifecycleHooks) {
        apis.add(new ApiWrapper(api, lifecycleHooks));
    }

    /**
     * Schedule this computer to be started if not already on.
     */
    private void queueStart() {
        startRequested = false;

        synchronized (queueLock) {
            // We should only schedule a start if we're not currently on and there's turn on.
            if (closed || isOn || command != null) return;

            command = StateCommand.TURN_ON;
            ticksSinceStart = 0;
        }
        enqueue();
    }

    /**
     * Schedule this computer to be started if not already on, with some debouncing between requests.
     */
    void queueDelayedStart() {
        startRequested = true;
    }

    /**
     * Schedule this computer to be stopped if not already on.
     *
     * @param reboot Reboot the computer after stopping
     * @param close  Close the computer after stopping.
     * @see #closed
     */
    void queueStop(boolean reboot, boolean close) {
        synchronized (queueLock) {
            if (closed) return;
            closed = close;

            var newCommand = reboot ? StateCommand.REBOOT : StateCommand.SHUTDOWN;

            // We should only schedule a stop if we're currently on and there's no shutdown pending.
            if (!isOn || command != null) {
                // If we're closing, set the command just in case.
                if (close) command = newCommand;
                return;
            }

            command = newCommand;
        }
        enqueue();
    }

    /**
     * Abort this whole computer due to a timeout. This will immediately destroy the machine,
     * and then schedule a shutdown.
     */
    @Override
    public void abortWithTimeout() {
        immediateFail(StateCommand.ABORT_WITH_TIMEOUT);
    }

    /**
     * Abort this whole computer due to an internal error. This will immediately destroy the machine,
     * and then schedule a shutdown.
     */
    @Override
    public void abortWithError() {
        immediateFail(StateCommand.ABORT_WITH_ERROR);
    }

    @Override
    public void unload() {
        queueStop(false, true);
    }

    private void immediateFail(StateCommand command) {
        var kernel = this.kernel;
        if (kernel != null) kernel.close();

        synchronized (queueLock) {
            if (closed) return;
            this.command = command;
            if (isOn) enqueue();
        }
    }

    @Nullable
    Kernel kernel() {
        return kernel;
    }

    /** The process calling a native function now ({@link Kernel#caller}), the root without a kernel. */
    int callingProcess() {
        var kernel = this.kernel;
        return kernel == null ? Kernel.ROOT : kernel.caller();
    }

    /**
     * Queue an event if the computer is on.
     *
     * @param event The event's name
     * @param args  The event's arguments
     */
    void queueEvent(String event, @Nullable Object @Nullable [] args) {
        // Events should be skipped if we're not on.
        if (!isOn) return;

        synchronized (queueLock) {
            // And if we've got some command in the pipeline, then don't queue events - they'll
            // probably be disposed of anyway.
            // We also limit the number of events which can be queued.
            if (closed || command != null || eventQueue.size() >= QUEUE_LIMIT) return;

            eventQueue.offer(new Event(event, args));
        }
        enqueue();
    }

    /** The queued events, for a machine that takes them all at once (see {@link MachineEnvironment#events()}). */
    private MachineEnvironment.PendingEvents pendingEvents() {
        return new MachineEnvironment.PendingEvents() {
            @Override
            public boolean next(Predicate<MachineEnvironment.PendingEvent> wanted) {
                synchronized (queueLock) {
                    var event = eventQueue.peek();
                    return command == null && event != null && wanted.test(new MachineEnvironment.PendingEvent(event.name, event.args));
                }
            }

            @Override
            public MachineEnvironment.@Nullable PendingEvent poll(Predicate<MachineEnvironment.PendingEvent> wanted) {
                synchronized (queueLock) {
                    // A pending command (shutdown, reboot) goes first: the events behind it are dropped anyway.
                    var event = eventQueue.peek();
                    if (command != null || event == null) return null;
                    var pending = new MachineEnvironment.PendingEvent(event.name, event.args);
                    if (!wanted.test(pending)) return null;
                    eventQueue.poll();
                    return pending;
                }
            }
        };
    }

    /**
     * Add this executor to the {@link ComputerThread} if not already there.
     */
    private void enqueue() {
        executor.submit();
    }

    /**
     * Update the internals of the executor.
     */
    void tick() {
        if (ticksSinceStart >= 0 && ticksSinceStart < START_DELAY) {
            ticksSinceStart++;
        } else if (startRequested) {
            queueStart();
        }

        if (isOn && isOnLock.tryLock()) {
            // This horrific structure means we don't try to update APIs while the state is being changed
            // (and so they may be running startup/shutdown).
            // We use tryLock here, as it has minimal delay, and it doesn't matter if we miss an advance at the
            // beginning or end of a computer's lifetime.
            try {
                if (isOn) {
                    // Advance our APIs.
                    for (var api : apis) api.update();
                }
            } finally {
                isOnLock.unlock();
            }
        }
    }

    /**
     * For developing the ROM: a directory holding the build ({@code js/}, see {@link IMachine.Factory#romDirectory()})
     * with {@code bios.js} and {@code rom/} (the output of {@code :core:transpileTypeScript}: the directory is
     * {@code projects/core/build/generated}), to load instead of the mod's
     * resources, read afresh on every boot. The dev run configurations set it, so a rebuilt ROM only needs a reboot of
     * the computer. Never set in production.
     */
    private static final @Nullable Path DEV_ROM_DIR = devRomDir();

    private static @Nullable Path devRomDir() {
        var dir = System.getProperty("cc-polyglot.rom-dir");
        if (dir == null || dir.isEmpty()) return null;
        LOG.info("Loading the bios and ROM from {} (cc-polyglot.rom-dir)", dir);
        return Path.of(dir);
    }

    @Nullable
    private Mount getRomMount() {
        var directory = machineFactory.romDirectory();
        if (DEV_ROM_DIR != null) return new FileMount(DEV_ROM_DIR.resolve(directory).resolve("rom"));
        return computer.getGlobalEnvironment().createResourceMount("cc_polyglot", directory + "/rom");
    }

    @Nullable
    private WritableMount getRootMount() {
        if (rootMount == null) rootMount = computerEnvironment.createRootMount();
        return rootMount;
    }

    @Nullable
    private FileSystem createFileSystem() {
        FileSystem filesystem = null;
        try {
            var mount = getRootMount();
            if (mount == null) {
                displayFailure("Cannot mount computer mount", null);
                return null;
            }

            filesystem = new FileSystem("hdd", mount);

            var romMount = getRomMount();
            if (romMount == null) {
                displayFailure("Cannot mount ROM", null);
                return null;
            }

            filesystem.mountRom("rom", "rom", romMount);
            return filesystem;
        } catch (FileSystemException e) {
            if (filesystem != null) filesystem.close();
            LOG.error("Cannot mount computer filesystem", e);

            displayFailure("Cannot mount computer system", null);
            return null;
        }
    }

    @Nullable
    private Kernel createJSMachine() {
        // Load the bios resource
        InputStream biosStream = null;
        try {
            var directory = machineFactory.romDirectory();
            biosStream = DEV_ROM_DIR != null
                ? Files.newInputStream(DEV_ROM_DIR.resolve(directory).resolve("bios.js"))
                : computer.getGlobalEnvironment().createResourceFile("cc_polyglot", directory + "/bios.js");
        } catch (Exception e) {
            LOG.error("Failed to load BIOS", e);
        }

        if (biosStream == null) {
            displayFailure("Error loading bios.js", null);
            return null;
        }

        // Create the kernel and the JS machine hosting its processes
        var screen = computer.getScreen();
        var kernel = new Kernel(() -> screen.visible().tty().id());
        try (var bios = biosStream) {
            kernel.boot(machineFactory.create(new MachineEnvironment(
                new MainThreadContext(computer), metrics, executor.timeoutState(),
                () -> apis.stream().map(ApiWrapper::api).iterator(),
                scriptMethods,
                computer.getGlobalEnvironment().getHostString(),
                computer.getFileSystem(),
                () -> queueEvent("cc:js-tick", null),
                computer.getEnvironment(),
                kernel,
                pendingEvents()
            ), bios));
            return kernel;
        } catch (IOException e) {
            LOG.error("Failed to read bios.js", e);
            displayFailure("Error loading bios.js", null);
            return null;
        } catch (MachineException e) {
            LOG.error("Failed to load bios.js", e);
            displayFailure("Error loading bios.js", e.getMessage());
            return null;
        }
    }

    /** The engine this boot runs on: the computer's choice ({@link ComputerEnvironment#engine()}) or the default. */
    private IMachine.Factory chooseFactory() {
        var chosen = MachineEngines.canonical(computerEnvironment.engine());
        if (chosen == null || chosen.equals(defaultFactory.name())) return defaultFactory;
        var factory = MachineEngines.byName(chosen);
        factory.warmUp();
        return factory;
    }

    /** The name of the engine the computer runs on (or ran on last), {@link IMachine.Factory#name()}. */
    String engine() {
        return machineFactory.name();
    }

    /** The name of the server's default engine. */
    String defaultEngine() {
        return defaultFactory.name();
    }

    private void turnOn() throws InterruptedException {
        isOnLock.lockInterruptibly();
        try {
            // Reset the terminal and event queue
            computer.getTerminal().reset();
            computer.getScreen().reset();
            synchronized (queueLock) {
                eventQueue.clear();
            }

            machineFactory = chooseFactory();

            // Init filesystem
            if ((fileSystem = createFileSystem()) == null) {
                shutdown();
                return;
            }

            // Init APIs
            computer.getEnvironment().reset();
            for (var api : apis) api.startup();

            // Init JavaScript
            if ((kernel = createJSMachine()) == null) {
                shutdown();
                return;
            }

            // Initialisation has finished, so let's mark ourselves as on.
            isOn = true;
        } finally {
            isOnLock.unlock();
        }

        // Mark the VM as ready to be executed next time.
        wasPaused = true;
        timeRemaining = TimeoutState.TIMEOUT;
    }

    private void shutdown() throws InterruptedException {
        isOnLock.lockInterruptibly();
        try {
            isOn = wasPaused = startRequested = false;
            synchronized (queueLock) {
                eventQueue.clear();
            }

            // Shutdown machine
            if (kernel != null) {
                kernel.close();
                kernel = null;
            }

            // Shutdown our APIs
            for (var api : apis) api.shutdown();
            computer.getEnvironment().reset();
            computer.getRedstone().clearOutput();

            // Unload filesystem
            if (fileSystem != null) {
                fileSystem.close();
                fileSystem = null;
            }
        } finally {
            isOnLock.unlock();
        }
    }

    /**
     * The main worker function, called by {@link ComputerThread}.
     * <p>
     * This either executes a {@link StateCommand} or attempts to run an event
     *
     * @throws InterruptedException If various locks could not be acquired.
     * @see #command
     * @see #eventQueue
     */
    @Override
    public void work() throws InterruptedException {
        workImpl();
        synchronized (queueLock) {
            if (wasPaused || command != null || !eventQueue.isEmpty()) enqueue();
        }
    }

    private void workImpl() throws InterruptedException {
        StateCommand command;
        Event event = null;
        synchronized (queueLock) {
            command = this.command;
            this.command = null;

            // If we've no command, pull something from the event queue instead.
            if (command == null && !wasPaused) {
                if (!isOn) {
                    // We're not on and had no command, but we had work queued. This should never happen, so clear
                    // the event queue just in case.
                    eventQueue.clear();
                    return;
                }

                event = eventQueue.poll();
            }
        }

        if (command != null) {
            wasPaused = false;
            switch (command) {
                case TURN_ON -> {
                    if (isOn) return;
                    turnOn();
                }
                case SHUTDOWN -> {
                    if (!isOn) return;
                    computer.getTerminal().reset();
                    computer.getScreen().reset();
                    shutdown();
                }
                case REBOOT -> {
                    if (!isOn) return;
                    computer.getTerminal().reset();
                    computer.getScreen().reset();
                    shutdown();
                    computer.turnOn();
                }
                case ABORT_WITH_TIMEOUT -> {
                    if (!isOn) return;
                    displayFailure("Error running computer", TimeoutState.ABORT_MESSAGE);
                    shutdown();
                }
                case ABORT_WITH_ERROR -> {
                    if (!isOn) return;
                    displayFailure("Error running computer", "An internal error occurred, see logs.");
                    shutdown();
                }
            }
        } else if (wasPaused) {
            executor.setRemainingTime(timeRemaining);
            resumeMachine(null, null);
        } else if (event != null) {
            executor.setRemainingTime(TimeoutState.TIMEOUT);
            resumeMachine(event.name, event.args);
        }
    }

    @Override
    @SuppressWarnings("GuardedBy")
    public void writeState(StringBuilder out) {
        out.append("Enqueued command: ").append(command).append('\n');
        out.append("Enqueued events: ").append(eventQueue.size()).append('\n');

        var kernel = this.kernel;
        if (kernel != null) kernel.printExecutionState(out);
    }

    private void displayFailure(String message, @Nullable String extra) {
        var terminal = computer.getTerminal();
        terminal.reset();

        // Display our primary error message
        if (terminal.isColour()) terminal.setTextColour(15 - Colour.RED.ordinal());
        terminal.write(message);

        if (extra != null) {
            // Display any additional information. This generally comes from the Machine, such as compilation or
            // runtime errors.
            terminal.setCursorPos(0, terminal.getCursorY() + 1);
            terminal.write(extra);
        }
    }

    private void resumeMachine(@Nullable String event, @Nullable Object @Nullable [] args) throws InterruptedException {
        var result = Nullability.assertNonNull(kernel).handleEvent(event, args);
        if (result.isError()) {
            System.err.println("Error running computer: " + result.getMessage());
            displayFailure("Error running computer", result.getMessage());
            shutdown();
        } else if (result.isPause()) {
            wasPaused = true;
            timeRemaining = executor.getRemainingTime();
        } else {
            wasPaused = false;
        }
    }

    private enum StateCommand {
        TURN_ON,
        SHUTDOWN,
        REBOOT,
        ABORT_WITH_TIMEOUT,
        ABORT_WITH_ERROR,
    }

    @SuppressWarnings("ArrayRecordComponent")
    private record Event(String name, @Nullable Object @Nullable [] args) {
    }
}
