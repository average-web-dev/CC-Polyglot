// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.filesystem.WritableFileMount;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public interface ComputerEnvironment {
    /**
     * Get the current in-game day.
     *
     * @return The current day.
     */
    int getDay();

    /**
     * Get the current in-game time of day.
     *
     * @return The current time.
     */
    double getTimeOfDay();

    /**
     * Get the {@link MetricsObserver} for this computer. This should be constant for the duration of this
     * {@link ComputerEnvironment}.
     *
     * @return This computer's {@link MetricsObserver}.
     */
    MetricsObserver getMetrics();

    /**
     * Construct the mount for this computer's user-writable data.
     *
     * @return The constructed mount or {@code null} if the mount could not be created.
     * @see WritableFileMount
     */
    @Nullable
    WritableMount createRootMount();

    /**
     * The id of a device attached to one of this computer's sides: a name for the device that is the same on every
     * computer and wherever it is attached (see {@code DeviceIds} in the mod). Devices reached through a wired network
     * are attached with their id ({@link dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess#attachDevice}).
     * <p>
     * The default, for computers outside a world, is {@code <type>_<side>}.
     *
     * @param side       The side the device is attached to.
     * @param peripheral The device.
     * @return The device's id.
     */
    default String deviceId(ComputerSide side, IPeripheral peripheral) {
        return peripheral.getType() + "_" + side.getName();
    }

    /**
     * The UUID of a device, kept with the device next to its id ({@link #deviceId}), like a Linux file system's UUID.
     * Asked for when a device is attached, right after its id was made.
     * <p>
     * The default, for computers outside a world, is derived from the id.
     *
     * @param id The device's id.
     * @return The device's UUID.
     */
    default UUID deviceUuid(String id) {
        return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The JavaScript engine this computer boots with (one of {@link MachineEngines#NAMES}), or {@code null} for the
     * server's default ({@link dev.averagewebdev.ccpolyglot.core.ComputerContext#machineFactory()}). Read at every boot.
     *
     * @return The chosen engine, or {@code null}.
     */
    default @Nullable String engine() {
        return null;
    }

    /**
     * Choose the engine of the next boots ({@link #engine()}). Computers outside a world cannot keep a choice.
     *
     * @param engine One of {@link MachineEngines#NAMES}, or {@code null} for the server's default.
     * @return Whether the choice was kept.
     */
    default boolean setEngine(@Nullable String engine) {
        return false;
    }
}
