// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.NotAttachedException;
import dev.averagewebdev.ccpolyglot.api.peripheral.WorkMonitor;
import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.computer.GuardedContext;
import dev.averagewebdev.ccpolyglot.core.filesystem.DevMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.methods.PeripheralMethod;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * The devices (peripherals) of a computer, by id: those on its sides, those that are part of it on no side (a turtle's
 * modules) and those reached through a network (a wired modem's remote peripherals, attached with
 * {@link IComputerAccess#attachDevice}) alike. A device's id is the same
 * wherever it is attached ({@link dev.averagewebdev.ccpolyglot.core.computer.ComputerEnvironment#deviceId}); a side name still
 * finds the device on that side. The ROM module {@code peripheral} wraps this one.
 *
 * @cc.module internal/peripheral
 * @hidden
 */
public class PeripheralAPI implements IComputerAPI, IAPIEnvironment.IPeripheralChangeListener {
    private static final Logger LOG = LoggerFactory.getLogger(PeripheralAPI.class);
    private static final String DEV = "/dev/";
    private static final String BY_UUID = "by-uuid";
    /** Where a device method's arguments start in {@link #call}'s. */
    private static final int FORWARDED_OFFSET = 2;

    private final class PeripheralWrapper extends ComputerAccess implements GuardedContext.Guard {
        private final String id;
        private final UUID uuid;
        private final IPeripheral peripheral;
        /** The device that attached this one ({@link #attachDevice}), or {@code null} for a device on a side. */
        private final @Nullable PeripheralWrapper owner;

        private final String type;
        private final Set<String> additionalTypes;
        private final Map<String, PeripheralMethod> methodMap;
        private boolean attached = false;

        private @Nullable GuardedContext contextWrapper;

        PeripheralWrapper(IPeripheral peripheral, String id, @Nullable PeripheralWrapper owner) {
            super(environment);
            this.id = id;
            uuid = environment.getComputerEnvironment().deviceUuid(id);
            this.peripheral = peripheral;
            this.owner = owner;

            type = Objects.requireNonNull(peripheral.getType(), "Peripheral type cannot be null");
            additionalTypes = peripheral.getAdditionalTypes();

            methodMap = peripheralMethods.getSelfMethods(peripheral);
        }

        private List<String> getTypes() {
            var types = new ArrayList<String>(1 + additionalTypes.size());
            types.add(type);
            types.addAll(additionalTypes);
            return types;
        }

        private boolean hasType(String type) {
            return this.type.equals(type) || additionalTypes.contains(type);
        }

        /** A list, not the key set: a set would reach scripts as a Set (in Lua a table of keys), not as the list. */
        private List<String> getMethods() {
            return List.copyOf(methodMap.keySet());
        }

        private synchronized boolean isAttached() {
            return attached;
        }

        private synchronized void attach() {
            attached = true;
            peripheral.attach(this);
        }

        private void detach() {
            // Call detach
            peripheral.detach(this);

            synchronized (this) {
                // Unmount everything the detach function forgot to do
                unmountAll();
            }

            attached = false;
        }

        private MethodResult call(IContext context, String methodName, IArguments arguments) throws ScriptException {
            PeripheralMethod method;
            synchronized (this) {
                method = methodMap.get(methodName);
            }

            if (method == null) throw new ScriptException("No such method " + methodName);

            // Wrap the IContext. We try to reuse the previous context where possible to avoid allocations - this
            // should be pretty common as IMachine uses a constant context.
            var contextWrapper = this.contextWrapper;
            if (contextWrapper == null || !contextWrapper.wraps(context)) {
                contextWrapper = this.contextWrapper = new GuardedContext(context, this);
            }

            try (var ignored = environment.time(Metrics.PERIPHERAL_OPS)) {
                return method.apply(peripheral, contextWrapper, this, arguments);
            }
        }

        @Override
        public boolean checkValid() {
            return isAttached();
        }

        // IComputerAccess implementation

        @Nullable
        @Override
        public synchronized String mount(String desiredLoc, Mount mount, String driveName) {
            if (!attached) throw new NotAttachedException();
            return super.mount(desiredLoc, mount, driveName);
        }

        @Nullable
        @Override
        public synchronized String mountWritable(String desiredLoc, WritableMount mount, String driveName) {
            if (!attached) throw new NotAttachedException();
            return super.mountWritable(desiredLoc, mount, driveName);
        }

        @Override
        public synchronized void unmount(@Nullable String location) {
            if (!attached) throw new NotAttachedException();
            super.unmount(location);
        }

        @Override
        public int getID() {
            if (!attached) throw new NotAttachedException();
            return super.getID();
        }

        @Override
        public void queueEvent(String event, @Nullable Object... arguments) {
            if (!attached) throw new NotAttachedException();
            super.queueEvent(event, arguments);
        }

        @Override
        public String getAttachmentName() {
            if (!attached) throw new NotAttachedException();
            return id;
        }

        @Override
        public void attachDevice(String id, IPeripheral peripheral) {
            if (!attached) throw new NotAttachedException();
            addDevice(new PeripheralWrapper(peripheral, id, this));
        }

        @Override
        public void detachDevice(String id) {
            if (!attached) throw new NotAttachedException();
            synchronized (devices) {
                var attachments = devices.get(id);
                if (attachments == null) return;
                for (var device : List.copyOf(attachments)) {
                    if (device.owner == this) removeDevice(device);
                }
            }
        }

        @Override
        public Map<String, IPeripheral> getAvailablePeripherals() {
            if (!attached) throw new NotAttachedException();

            Map<String, IPeripheral> peripherals = new HashMap<>();
            synchronized (devices) {
                for (var entry : devices.entrySet()) peripherals.put(entry.getKey(), entry.getValue().getFirst().peripheral);
            }
            return Collections.unmodifiableMap(peripherals);
        }

        @Nullable
        @Override
        public IPeripheral getAvailablePeripheral(String name) {
            if (!attached) throw new NotAttachedException();
            var device = find(name);
            return device == null ? null : device.peripheral;
        }

        @Override
        public WorkMonitor getMainThreadMonitor() {
            if (!attached) throw new NotAttachedException();
            return super.getMainThreadMonitor();
        }
    }

    private final IAPIEnvironment environment;
    private final MethodSupplier<PeripheralMethod> peripheralMethods;
    /** The device on each side. */
    private final @Nullable PeripheralWrapper[] sides = new PeripheralWrapper[6];
    /** The devices on no side ({@link IAPIEnvironment.IPeripheralChangeListener#onDeviceChanged}), by id. */
    private final Map<String, PeripheralWrapper> sideless = new HashMap<>();
    /**
     * Every device by id. A device reached in several ways (on a side and through a cable) is attached once: the
     * first of its attachments is the one in use, the next takes over when it goes.
     */
    private final Map<String, List<PeripheralWrapper>> devices = new HashMap<>();
    private boolean running;
    /** {@code /dev}, filled by the OS (a fresh one every boot). */
    private DevMount devMount = new DevMount();
    /** The devices the OS named in {@code /dev}, by id (guarded by {@link #devices}). */
    private final Map<String, DeviceName> names = new HashMap<>();

    private record DeviceName(String name, UUID uuid) {
    }

    public PeripheralAPI(IAPIEnvironment environment, MethodSupplier<PeripheralMethod> peripheralMethods) {
        this.environment = environment;
        this.peripheralMethods = peripheralMethods;
        this.environment.setPeripheralChangeListener(this);
        running = false;
    }

    // IPeripheralChangeListener

    @Override
    public void onPeripheralChanged(ComputerSide side, @Nullable IPeripheral newPeripheral) {
        synchronized (devices) {
            var index = side.ordinal();
            var old = sides[index];
            if (old != null) {
                sides[index] = null;
                removeDevice(old);
            }

            if (newPeripheral != null) {
                var id = environment.getComputerEnvironment().deviceId(side, newPeripheral);
                var device = sides[index] = new PeripheralWrapper(newPeripheral, id, null);
                addDevice(device);
            }
        }
    }

    @Override
    public void onDeviceChanged(String id, @Nullable IPeripheral newPeripheral) {
        synchronized (devices) {
            var old = sideless.remove(id);
            if (old != null) removeDevice(old);

            if (newPeripheral != null) {
                var device = new PeripheralWrapper(newPeripheral, id, null);
                sideless.put(id, device);
                addDevice(device);
            }
        }
    }

    private void addDevice(PeripheralWrapper device) {
        synchronized (devices) {
            var attachments = devices.computeIfAbsent(device.id, k -> new ArrayList<>(1));
            attachments.add(device);
            if (attachments.size() > 1) return;

            if (running) device.attach();
            environment.queueEvent(new CoreEvents.PeripheralAttach(device.id));
        }
    }

    private void removeDevice(PeripheralWrapper device) {
        synchronized (devices) {
            var attachments = devices.get(device.id);
            if (attachments == null) return;
            var inUse = !attachments.isEmpty() && attachments.getFirst() == device;
            if (!attachments.remove(device)) return;

            // Detaching a hub detaches the devices it attached; whatever it forgets goes with it too.
            if (device.isAttached()) device.detach();
            for (var attachmentsOfId : List.copyOf(devices.values())) {
                for (var other : List.copyOf(attachmentsOfId)) {
                    if (other.owner == device) removeDevice(other);
                }
            }

            if (attachments.isEmpty()) {
                devices.remove(device.id);
                environment.queueEvent(new CoreEvents.PeripheralDetach(device.id));
            } else if (inUse && running) {
                attachments.getFirst().attach();
            }
        }
    }

    /** The device in use with this id, with this UUID, or on this side. */
    private @Nullable PeripheralWrapper find(String name) {
        synchronized (devices) {
            var attachments = devices.get(name);
            if (attachments != null) return attachments.getFirst();

            var side = ComputerSide.valueOfInsensitive(name);
            var device = side == null ? null : sides[side.ordinal()];
            if (device != null) {
                attachments = devices.get(device.id);
                return attachments == null ? null : attachments.getFirst();
            }

            var uuid = parseUuid(name);
            if (uuid == null) return null;
            for (var attachmentsOfId : devices.values()) {
                if (!attachmentsOfId.isEmpty() && attachmentsOfId.getFirst().uuid.equals(uuid)) {
                    return attachmentsOfId.getFirst();
                }
            }
            return null;
        }
    }

    private static @Nullable UUID parseUuid(String name) {
        if (name.length() != 36) return null;
        try {
            return UUID.fromString(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/peripheral" };
    }

    @Override
    public void startup() {
        devMount = new DevMount();
        synchronized (devices) {
            names.clear();
        }
        try {
            environment.getFileSystem().mount("dev", "dev", devMount);
        } catch (FileSystemException e) {
            LOG.error("Cannot mount /dev", e);
        }

        synchronized (devices) {
            running = true;
            for (var attachments : List.copyOf(devices.values())) {
                var device = attachments.getFirst();
                if (!device.isAttached()) device.attach();
            }
        }
    }

    @Override
    public void shutdown() {
        synchronized (devices) {
            running = false;
            for (var attachments : List.copyOf(devices.values())) {
                if (attachments.isEmpty()) continue;
                var device = attachments.getFirst();
                if (device.isAttached()) device.detach();
            }
        }
    }

    /**
     * The ids of every attached device, on a side, on none (part of the computer) or reached through a network, sorted.
     *
     * @return The device ids.
     */
    @ScriptFunction("getNames")
    public final List<String> getDeviceNames() {
        synchronized (devices) {
            var names = new ArrayList<>(devices.keySet());
            names.sort(Comparator.naturalOrder());
            return names;
        }
    }

    /**
     * The id of the device on a side.
     *
     * @param sideName The side.
     * @return The device's id, or {@code null} if nothing is attached there.
     */
    @ScriptFunction
    public final @Nullable String getDeviceOn(String sideName) {
        var side = ComputerSide.valueOfInsensitive(sideName);
        if (side == null) return null;
        synchronized (devices) {
            var device = sides[side.ordinal()];
            return device == null ? null : device.id;
        }
    }

    /**
     * The UUID of a device: kept with the device next to its id, like a Linux file system's UUID. Unlike the id it is
     * hard to guess, and it stays the same as long as the id does.
     *
     * @param name The device's id (or a side, or its UUID).
     * @return The device's UUID, or {@code null} if it is not attached.
     */
    @ScriptFunction
    public final @Nullable String getUuid(String name) {
        var device = find(name);
        return device == null ? null : device.uuid.toString();
    }

    /**
     * Name an attached device in {@code /dev}: its file {@code /dev/<name>} and {@code /dev/by-uuid/<uuid>}, both
     * {@code { id, uuid, types }} as JSON. For the OS, which picks the names.
     *
     * @param id   The device's id.
     * @param name The file's name ({@code monitor0}).
     * @return Whether the device is attached (only then is it named).
     * @throws ScriptException If the caller is not the OS, or the name is not a plain file name.
     */
    @ScriptFunction
    public final boolean nameDevice(String id, String name) throws ScriptException {
        checkOs("nameDevice");
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.equals(BY_UUID) || name.contains("/")) {
            throw new ScriptException("Bad device file name: " + name);
        }
        synchronized (devices) {
            var attachments = devices.get(id);
            if (attachments == null || attachments.isEmpty()) return false;
            var device = attachments.getFirst();
            var old = names.put(id, new DeviceName(name, device.uuid));
            if (old != null) devMount.remove(old.name());
            var file = deviceFile(id, device.uuid, device.getTypes());
            devMount.put(name, file);
            devMount.put(BY_UUID + "/" + device.uuid, file);
            return true;
        }
    }

    /**
     * Remove a device's files from {@code /dev} (it was detached). For the OS.
     *
     * @param id The device's id.
     * @return The path it had, or {@code null} if it was not named.
     * @throws ScriptException If the caller is not the OS.
     */
    @ScriptFunction
    public final @Nullable String unnameDevice(String id) throws ScriptException {
        checkOs("unnameDevice");
        synchronized (devices) {
            var name = names.remove(id);
            if (name == null) return null;
            devMount.remove(name.name());
            devMount.remove(BY_UUID + "/" + name.uuid());
            return DEV + name.name();
        }
    }

    /**
     * The id of the attached device something names: its id, a side, its UUID, or its path in {@code /dev}
     * ({@code /dev/monitor0}, {@code /dev/by-uuid/<uuid>}).
     *
     * @param idOrPath What names the device.
     * @return The device's id, or {@code null} if no attached device has that name.
     */
    @ScriptFunction
    public final @Nullable String resolve(String idOrPath) {
        synchronized (devices) {
            if (idOrPath.startsWith(DEV)) {
                var name = idOrPath.substring(DEV.length());
                if (name.startsWith(BY_UUID + "/")) {
                    var device = find(name.substring(BY_UUID.length() + 1));
                    return device == null ? null : device.id;
                }
                for (var entry : names.entrySet()) {
                    if (entry.getValue().name().equals(name)) return devices.containsKey(entry.getKey()) ? entry.getKey() : null;
                }
                return null;
            }
            var device = find(idOrPath);
            return device == null ? null : device.id;
        }
    }

    /**
     * A device's path in {@code /dev}, once the OS named it.
     *
     * @param id The device's id.
     * @return Its path ({@code /dev/monitor0}), or {@code null}.
     */
    @ScriptFunction
    public final @Nullable String getPath(String id) {
        synchronized (devices) {
            var name = names.get(id);
            return name == null ? null : DEV + name.name();
        }
    }

    private static String deviceFile(String id, UUID uuid, Collection<String> types) {
        var out = new StringBuilder("{\"id\":");
        jsonString(out, id);
        out.append(",\"uuid\":");
        jsonString(out, uuid.toString());
        out.append(",\"types\":[");
        var first = true;
        for (var type : types) {
            if (!first) out.append(',');
            first = false;
            jsonString(out, type);
        }
        return out.append("]}").toString();
    }

    private static void jsonString(StringBuilder out, String value) {
        out.append('"');
        for (var i = 0; i < value.length(); i++) {
            var c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        out.append('"');
    }

    /** {@code /dev} is the OS's (the root process): another program could spoof a device otherwise. */
    private void checkOs(String operation) throws ScriptException {
        if (environment.callingProcess() != Kernel.ROOT) {
            throw ScriptError.of(ScriptError.Kind.PERMISSION, "EPERM", "EPERM: operation not permitted, peripheral." + operation).exception();
        }
    }

    /**
     * Whether a device is attached.
     *
     * @param name The device's id (or a side).
     * @return Whether the device is attached.
     */
    @ScriptFunction
    public final boolean isPresent(String name) {
        return find(name) != null;
    }

    /**
     * The types of a device: its primary type first, then any additional types.
     *
     * @param name The device's id (or a side).
     * @return The device's types, or {@code null} if it is not attached.
     */
    @ScriptFunction
    public final @Nullable List<String> getType(String name) {
        // A single List (one JS array) rather than an Object[], which the bridge would treat as multiple return values.
        var device = find(name);
        return device == null ? null : device.getTypes();
    }

    /**
     * Whether a device has a type (primary or additional).
     *
     * @param name The device's id (or a side).
     * @param type The type to look for.
     * @return Whether the device has that type, or {@code null} if it is not attached.
     */
    @ScriptFunction
    public final @Nullable Boolean hasType(String name, String type) {
        var device = find(name);
        return device == null ? null : device.hasType(type);
    }

    /**
     * The names of the methods a device provides.
     *
     * @param name The device's id (or a side).
     * @return The method names, or {@code null} if it is not attached.
     */
    @ScriptFunction
    public final @Nullable Collection<String> getMethods(String name) {
        var device = find(name);
        return device == null ? null : device.getMethods();
    }

    /**
     * Call a method of a device.
     * <p>
     * This is the one script function that keeps {@link IArguments}: it forwards the method's arguments unchanged to
     * the device's method, which declares (and checks) them itself. Argument errors of that method name it and point
     * past the device and method names ({@link ArgumentError#forwarded}).
     *
     * @param context The calling context.
     * @param args    The device's id (or a side), the method name, and the method's arguments.
     * @return Whatever the method returns.
     * @throws ScriptException If the device is not attached, there is no such method, or the method fails.
     * @cc-r.params {@code name: string, method: string, ...args: unknown[]}
     * @cc-r.return unknown
     */
    @ScriptFunction
    public final MethodResult call(IContext context, IArguments args) throws ScriptException {
        var name = args.getString(0);
        var methodName = args.getString(1);
        var methodArgs = args.drop(FORWARDED_OFFSET);

        var device = find(name);
        if (device == null) throw new ScriptException("No such device: " + name);

        try {
            return forwardErrors(device.call(context, methodName, methodArgs), methodName);
        } catch (ScriptException e) {
            throw ArgumentError.forwarded(e, methodName, FORWARDED_OFFSET);
        }
    }

    /**
     * A pending result whose errors (a main-thread method parses its arguments on the main thread) are forwarded
     * from {@code method}, as {@link #call}'s own.
     */
    private static MethodResult forwardErrors(MethodResult result, String method) {
        var callback = result.getCallback();
        var pending = result.getResult();
        if (callback == null || result.getDestination() != MethodResult.Bucket.IO || pending == null || pending.length == 0) {
            return result;
        }
        return MethodResult.pullEventRaw((String) pending[0], event -> {
            try {
                return forwardErrors(callback.resume(event), method);
            } catch (ScriptException e) {
                throw ArgumentError.forwarded(e, method, FORWARDED_OFFSET);
            }
        });
    }
}
