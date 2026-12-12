// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.component.AdminComputer;
import dev.averagewebdev.ccpolyglot.api.component.ComputerComponent;
import dev.averagewebdev.ccpolyglot.api.component.ComputerComponents;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.core.computer.Computer;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerLog;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.input.EventComputerInput;
import dev.averagewebdev.ccpolyglot.core.input.UserComputerInput;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.impl.ApiFactories;
import dev.averagewebdev.ccpolyglot.shared.computer.menu.ComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.computer.terminal.NetworkedTerminal;
import dev.averagewebdev.ccpolyglot.shared.computer.terminal.TerminalState;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessage;
import dev.averagewebdev.ccpolyglot.shared.network.client.ClientNetworkContext;
import dev.averagewebdev.ccpolyglot.shared.network.client.ComputerTerminalClientMessage;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworking;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketComputerInternal;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

public class ServerComputer implements ComputerEnvironment {
    public static final ComputerComponent<MetricsObserver> METRICS = ComputerComponent.create("cc_polyglot", "metrics");

    private final UUID instanceUUID = UUID.randomUUID();

    private ServerLevel level;
    private BlockPos position;

    private final ComputerFamily family;
    private final MetricsObserver metrics;
    private final Computer computer;

    private final NetworkedTerminal terminal;
    private final AtomicBoolean terminalChanged = new AtomicBoolean(false);

    private final long storageCapacity;
    private final Map<ComputerComponent<?>, Object> components;

    private int ticksSincePing;
    /**
     * Whether this computer logs: switched on or off by {@code /ccpolyglot log}, or {@code null} to follow the server's
     * {@code log_computers}. Not kept across restarts: the option is for logging all the time.
     */
    private @Nullable Boolean logging;

    public ServerComputer(ServerLevel level, BlockPos position, Properties properties) {
        this.level = level;
        this.position = position;
        this.family = properties.family;

        var context = ServerContext.get(level.getServer());
        terminal = new NetworkedTerminal(properties.terminalWidth, properties.terminalHeight, family != ComputerFamily.NORMAL, this::markTerminalChanged);
        metrics = context.metrics().createMetricObserver(this);

        storageCapacity = properties.storageCapacity;

        properties.addComponent(METRICS, metrics);
        if (family == ComputerFamily.COMMAND) {
            properties.addComponent(ComputerComponents.ADMIN_COMPUTER, new AdminComputer() {
            });
        }
        components = Map.copyOf(properties.components);

        computer = new Computer(context.computerContext(), this, terminal, properties.computerID);
        computer.setLabel(properties.label);

        // Load in the externally registered APIs.
        for (var factory : ApiFactories.getAll()) {
            var system = new ComputerSystem(this, computer.getAPIEnvironment(), components);
            var api = factory.create(system);
            if (api == null) continue;

            system.activate();
            computer.addApi(api, system);
        }
    }

    public final ComputerFamily getFamily() {
        return family;
    }

    public final ServerLevel getLevel() {
        return level;
    }

    public final BlockPos getPosition() {
        return position;
    }

    public final void setPosition(ServerLevel level, BlockPos pos) {
        this.level = level;
        position = pos.immutable();
    }

    protected final void markTerminalChanged() {
        terminalChanged.set(true);
    }

    protected void tickServer() {
        ticksSincePing++;
        updateLog();
        computer.tick();
        if (terminalChanged.getAndSet(false)) onTerminalChanged();
    }

    protected void onTerminalChanged() {
        sendToAllInteracting(c -> new ComputerTerminalClientMessage(c, getTerminalState()));
    }

    public final TerminalState getTerminalState() {
        return TerminalState.create(terminal);
    }

    public final void keepAlive() {
        ticksSincePing = 0;
    }

    boolean hasTimedOut() {
        return ticksSincePing > 100;
    }

    /**
     * Get a bitmask returning which sides on the computer have changed, resetting the internal state.
     *
     * @return What sides on the computer have changed.
     */
    public final int pollRedstoneChanges() {
        return computer.pollRedstoneChanges();
    }

    public UUID register() {
        ServerContext.get(level.getServer()).registry().add(this);
        return instanceUUID;
    }

    void unload() {
        computer.unload();
    }

    public final void close() {
        unload();
        computer.setLog(null);
        ServerContext.get(level.getServer()).registry().remove(this);
    }

    /** Switch this computer's log on or off ({@code null}: as the server's {@code log_computers} says). */
    public final void setLogging(@Nullable Boolean logging) {
        this.logging = logging;
        updateLog();
    }

    /** Whether this computer writes its log ({@link #logFile()}). */
    public final boolean isLogging() {
        return computer.getLog() != null;
    }

    /** Where this computer's log goes: {@code <world>/cc_polyglot/logs/computer-<id>.log}. */
    public final Path logFile() {
        return ServerContext.get(level.getServer()).storageDir().resolve("logs").resolve("computer-" + getID() + ".log");
    }

    private void updateLog() {
        var wanted = logging != null ? logging : Config.logComputers;
        if (wanted == isLogging()) return;
        computer.setLog(wanted ? new ComputerLog(logFile()) : null);
    }

    /**
     * Check whether this computer is usable by a player.
     *
     * @param player The player trying to use this computer.
     * @return Whether this computer can be used.
     */
    public final boolean checkUsable(Player player) {
        return ServerContext.get(level.getServer()).registry().get(instanceUUID) == this
            && getFamily().checkUsable(player);
    }

    private void sendToAllInteracting(Function<AbstractContainerMenu, NetworkMessage<ClientNetworkContext>> createPacket) {
        var server = level.getServer();

        for (var player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof ComputerMenu menu && menu.getComputer() == this) {
                ServerNetworking.sendToPlayer(createPacket.apply(player.containerMenu), player);
            }
        }
    }

    protected void onRemoved() {
    }

    public final UUID getInstanceUUID() {
        return instanceUUID;
    }

    public final int getID() {
        return computer.getID();
    }

    public final @Nullable String getLabel() {
        return computer.getLabel();
    }

    public final boolean isOn() {
        return computer.isOn();
    }

    public final ComputerState getState() {
        if (!computer.isOn()) return ComputerState.OFF;
        return computer.isBlinking() ? ComputerState.BLINKING : ComputerState.ON;
    }

    public final void turnOn() {
        computer.turnOn();
    }

    public final void shutdown() {
        computer.shutdown();
    }

    public final void reboot() {
        computer.reboot();
    }

    public final void queueEvent(String event, @Nullable Object @Nullable [] arguments) {
        computer.queueEvent(event, arguments);
    }

    public final void queueEvent(String event) {
        queueEvent(event, null);
    }

    /** The terminate button: stop the program on the visible console. */
    public final void terminate() {
        computer.terminate();
    }

    /** Queue an {@link dev.averagewebdev.ccpolyglot.api.scripting.Event @Event} record (see {@link Computer#queueEvent(Record)}). */
    public final void queueEvent(Record event) {
        computer.queueEvent(event);
    }

    /** A task id unique to this computer, shared with main-thread tasks so {@code task_complete} ids never collide. */
    public final long getUniqueTaskId() {
        return computer.getUniqueTaskId();
    }

    /** The computer's kernel while it is on, or {@code null}. */
    public final @Nullable Kernel kernel() {
        return computer.getAPIEnvironment().kernel();
    }

    public final UserComputerInput createComputerInput() {
        // Players type through a client, which tells the characters its keyboard layout composed (TerminalWidget).
        return new UserComputerInput(new EventComputerInput(computer, true), terminal);
    }

    public final int getRedstoneOutput(ComputerSide side) {
        return computer.isOn() ? computer.getRedstone().getExternalOutput(side) : 0;
    }

    public final void setRedstoneInput(ComputerSide side, int level, int bundledState) {
        computer.getRedstone().setInput(side, level, bundledState);
    }

    public final int getBundledRedstoneOutput(ComputerSide side) {
        return computer.isOn() ? computer.getRedstone().getExternalBundledOutput(side) : 0;
    }

    public final void setPeripheral(ComputerSide side, @Nullable IPeripheral peripheral) {
        computer.getEnvironment().setPeripheral(side, peripheral);
    }

    @Nullable
    public final IPeripheral getPeripheral(ComputerSide side) {
        return computer.getEnvironment().getPeripheral(side);
    }

    public final void setLabel(@Nullable String label) {
        computer.setLabel(label);
    }

    @Override
    public final double getTimeOfDay() {
        return (level.getDefaultClockTime() + 6000) % 24000 / 1000.0;
    }

    @Override
    public final int getDay() {
        return (int) ((level.getDefaultClockTime() + 6000) / 24000) + 1;
    }

    @Override
    public final MetricsObserver getMetrics() {
        return metrics;
    }

    public final WorkMonitor getMainThreadMonitor() {
        return computer.getMainThreadMonitor();
    }

    @Override
    public final String deviceId(ComputerSide side, IPeripheral peripheral) {
        var ids = ServerContext.get(level.getServer()).deviceIds();
        var type = peripheral.getType();

        if (components.get(ComputerComponents.TURTLE) instanceof ITurtleAccess turtle) {
            var turtleSide = side == ComputerSide.LEFT ? TurtleSide.LEFT : side == ComputerSide.RIGHT ? TurtleSide.RIGHT : null;
            if (turtleSide != null && turtle.getPeripheral(turtleSide) == peripheral) {
                return ids.upgradeId(turtle.getUpgradeData(turtleSide), peripheral, data -> turtle.setUpgradeData(turtleSide, data));
            }
        }
        if (components.get(ComputerComponents.POCKET) instanceof PocketComputerInternal pocket) {
            var pocketSide = side == ComputerSide.BACK ? PocketSide.BACK : side == ComputerSide.BOTTOM ? PocketSide.BOTTOM : null;
            if (pocketSide != null) {
                var access = pocket.getAccess(pocketSide);
                return ids.upgradeId(access.getUpgradeData(), peripheral, access::setUpgradeData);
            }
        }

        // A device whose target is this computer's own block is part of the computer, not a block of its own.
        var holder = DeviceIds.holderOf(peripheral.getTarget());
        if (holder != null && !(holder.getLevel() == level && holder.getBlockPos().equals(position))) {
            return ids.blockId(holder, type);
        }
        return ids.transientId(DeviceIds.computerKey(getID(), side.getName()), type);
    }

    @Override
    public final UUID deviceUuid(String id) {
        var uuid = ServerContext.get(level.getServer()).deviceIds().uuidOf(id);
        return uuid != null ? uuid : ComputerEnvironment.super.deviceUuid(id);
    }

    @Override
    public final @Nullable String os() {
        return ServerContext.get(level.getServer()).computerSettings().os(getID());
    }

    @Override
    public final WritableMount createRootMount() {
        var capacity = storageCapacity <= 0 ? ConfigSpec.computerSpaceLimit.get() : storageCapacity;
        return CCPolyglotAPI.createSaveDirMount(level.getServer(), family.getSaveFolder() + "/" + computer.getID(), capacity);
    }

    public static Properties properties(int computerID, ComputerFamily family) {
        return new Properties(computerID, family);
    }

    public static final class Properties {
        private final int computerID;
        private @Nullable String label;
        private final ComputerFamily family;

        private int terminalWidth = Config.DEFAULT_COMPUTER_TERM_WIDTH;
        private int terminalHeight = Config.DEFAULT_COMPUTER_TERM_HEIGHT;
        private long storageCapacity = -1;
        private final Map<ComputerComponent<?>, Object> components = new HashMap<>();

        private Properties(int computerID, ComputerFamily family) {
            this.computerID = computerID;
            this.family = family;
        }

        public Properties label(@Nullable String label) {
            this.label = label;
            return this;
        }

        public Properties terminalSize(TerminalSize size) {
            this.terminalWidth = size.width();
            this.terminalHeight = size.height();
            return this;
        }

        /**
         * Override the storage capacity for this computer.
         *
         * @param capacity The capacity for this computer's drive, or {@code -1} to use the default.
         * @return {@code this}, for chaining.
         */
        public Properties storageCapacity(long capacity) {
            storageCapacity = capacity;
            return this;
        }

        public <T> Properties addComponent(ComputerComponent<T> component, T value) {
            if (components.containsKey(component)) throw new IllegalArgumentException(component + " is already set");
            components.put(component, value);
            return this;
        }
    }
}
