// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.google.common.annotations.VisibleForTesting;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.network.PacketNetwork;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.methods.PeripheralMethod;
import dev.averagewebdev.ccpolyglot.impl.AbstractCCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.impl.GenericSources;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.computer.metrics.GlobalMetrics;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wireless.WirelessNetwork;
import dev.averagewebdev.ccpolyglot.shared.util.IDAssigner;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Stores CC: Polyglot's server-side state for the lifetime of a {@link MinecraftServer}.
 * <p>
 * This is effectively a glorified singleton, holding references to most global state CC: Polyglot stores
 * (for instance, {@linkplain IDAssigner ID assignment} and {@linkplain  ServerComputerRegistry running computers}. Its
 * main purpose is to offer a single point of resetting the state ({@link ServerContext#close()} and ensure disciplined
 * access to the current state, by ensuring callers have a {@link MinecraftServer} to hand.
 *
 * @see CommonHooks for where the context is created and torn down.
 */
public final class ServerContext {
    private static final Logger LOG = LoggerFactory.getLogger(ServerContext.class);

    private static final LevelResource FOLDER = new LevelResource(CCPolyglotAPI.MOD_ID);

    /** The default engine's factory, set by tests; {@code null}: the one {@link #defaultFactory()} names. */
    @VisibleForTesting
    public static IMachine.@Nullable Factory machineFactory = null;

    private static @Nullable ServerContext instance;

    private final MinecraftServer server;

    private final ServerComputerRegistry registry = new ServerComputerRegistry();
    private final GlobalMetrics metrics = new GlobalMetrics();
    private final ComputerContext context;
    private final MainThread mainThread;
    private final IDAssigner idAssigner;
    private final DeviceIds deviceIds;
    private final ComputerSettings computerSettings;
    private final WirelessNetwork wirelessNetwork = new WirelessNetwork();
    private final Path storageDir;

    private ServerContext(MinecraftServer server) {
        this.server = server;
        storageDir = server.getWorldPath(FOLDER);
        mainThread = new MainThread(mainThreadConfig);
        var factory = machineFactory != null ? machineFactory : defaultFactory();
        context = ComputerContext.builder(new Environment(server))
            .computerThreads(ConfigSpec.computerThreads.get())
            .mainThreadScheduler(mainThread)
            .machineFactory(factory)
            .genericMethods(GenericSources.getAllMethods())
            .build();
        idAssigner = new IDAssigner(storageDir, () -> server.overworld().getDataStorage());
        deviceIds = new DeviceIds(idAssigner);
        computerSettings = new ComputerSettings(storageDir.resolve("computers.json"));
        // GraalJS: load and warm the engine while the world loads, not when the first computer boots.
        factory.warmUp();
        for (var engine : computerSettings.chosenEngines()) MachineEngines.byName(engine).warmUp();
    }

    /** The server's default engine: {@code -Dcc-polyglot.engine} if set, else the config's {@code default_engine}. */
    private static IMachine.Factory defaultFactory() {
        var property = System.getProperty(MachineEngines.PROPERTY);
        return MachineEngines.byName(property != null && !property.isBlank() ? property : ConfigSpec.defaultEngine.get());
    }

    /**
     * Start a new server context from the currently running Minecraft server.
     *
     * @param server The currently running Minecraft server.
     * @throws IllegalStateException If a context is already present.
     */
    public static void create(MinecraftServer server) {
        if (ServerContext.instance != null) throw new IllegalStateException("ServerContext already exists!");
        ServerContext.instance = new ServerContext(server);
    }

    /**
     * Stops the current server context, resetting any state and terminating all computers.
     */
    public static void close() {
        var instance = ServerContext.instance;
        if (instance == null) return;

        instance.registry.close();
        try {
            if (!instance.context.close(1, TimeUnit.SECONDS)) {
                LOG.error("Failed to stop computers under deadline.");
            }
        } catch (InterruptedException e) {
            LOG.error("Failed to stop computers.", e);
            Thread.currentThread().interrupt();
        }

        ServerContext.instance = null;
    }

    /**
     * Get the {@link ServerContext} instance for the currently running Minecraft server.
     *
     * @param server The current server.
     * @return The current server context.
     */
    public static ServerContext get(MinecraftServer server) {
        Objects.requireNonNull(server, "Server cannot be null");

        var instance = ServerContext.instance;
        if (instance == null) throw new IllegalStateException("ServerContext has not been started yet");
        if (instance.server != server) {
            throw new IllegalStateException("Incorrect server given. Did ServerContext shutdown correctly?");
        }

        return instance;
    }

    /**
     * Get the current {@link ComputerContext} computers should run under.
     *
     * @return The current {@link ComputerContext}.
     */
    ComputerContext computerContext() {
        return context;
    }

    /**
     * Get the {@link MethodSupplier} used to find methods on peripherals.
     *
     * @return The {@link PeripheralMethod} method supplier.
     * @see ComputerContext#peripheralMethods()
     */
    public MethodSupplier<PeripheralMethod> peripheralMethods() {
        return context.peripheralMethods();
    }

    /**
     * Tick all components of this server context. This should <em>NOT</em> be called outside of {@link CommonHooks}.
     */
    public void tick() {
        registry.update();
        mainThread.tick();
    }

    /**
     * Get the current {@link ServerComputerRegistry}.
     *
     * @return The global computer registry.
     */
    public ServerComputerRegistry registry() {
        return registry;
    }

    /**
     * Return the next available ID for a particular kind (for instance, a computer or particular peripheral type).
     * <p>
     * IDs are assigned incrementally, with one counter per kind in the overworld's saved data. An id whose folder
     * ({@code <kind>/<id>} in our {@linkplain #storageDir() storage folder}) already exists is skipped.
     *
     * @param kind The kind we're assigning an ID for, for instance {@code "computer"} or {@code "peripheral.monitor"}.
     * @return The next available ID.
     * @see CCPolyglotAPI#createUniqueNumberedSaveDir(MinecraftServer, String)
     */
    public int getNextId(String kind) {
        return idAssigner.getNextId(kind);
    }

    /**
     * Get the ids of devices (peripherals), which stay the same wherever a device is attached. They are stored with
     * the devices; this only makes new ones and keeps them unique.
     *
     * @return The device id store.
     */
    public DeviceIds deviceIds() {
        return deviceIds;
    }

    /**
     * Get the settings the server keeps per computer, such as the JavaScript engine it chose.
     *
     * @return The per-computer settings.
     */
    public ComputerSettings computerSettings() {
        return computerSettings;
    }

    /**
     * Get the directory used for all CC: Polyglot related information: the computers' and disks' files and the
     * per-computer settings.
     *
     * @return The storge directory for CC: Polyglot.
     */
    public Path storageDir() {
        return storageDir;
    }

    /**
     * Get the current global metrics store.
     *
     * @return The current metrics store.
     */
    public GlobalMetrics metrics() {
        return metrics;
    }

    /**
     * Get the global wireless network.
     * <p>
     * Use {@link CCPolyglotAPI#getWirelessNetwork(MinecraftServer)} instead of this method.
     *
     * @return The wireless network.
     */
    public PacketNetwork wirelessNetwork() {
        return wirelessNetwork;
    }

    private record Environment(MinecraftServer server) implements GlobalEnvironment {
        @Override
        public @Nullable Mount createResourceMount(String domain, String subPath) {
            return CCPolyglotAPI.createResourceMount(server, domain, subPath);
        }

        @Override
        public @Nullable InputStream createResourceFile(String domain, String subPath) {
            return AbstractCCPolyglotAPI.getResourceFile(server, domain, subPath);
        }

        @Override
        public String getHostString() {
            var version = SharedConstants.getCurrentVersion().getName();
            return String.format("CC: Polyglot %s (Minecraft %s)", CCPolyglotAPI.getInstalledVersion(), version);
        }

        @Override
        public String getUserAgent() {
            return CCPolyglotAPI.MOD_ID + "/" + CCPolyglotAPI.getInstalledVersion();
        }
    }

    private static final MainThreadConfig mainThreadConfig = new MainThreadConfig() {
        @Override
        public long maxGlobalTime() {
            return TimeUnit.MILLISECONDS.toNanos(ConfigSpec.maxMainGlobalTime.get());
        }

        @Override
        public long maxComputerTime() {
            return TimeUnit.MILLISECONDS.toNanos(ConfigSpec.maxMainComputerTime.get());
        }
    };
}
