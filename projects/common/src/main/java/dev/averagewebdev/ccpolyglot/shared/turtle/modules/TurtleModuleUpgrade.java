// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.modules;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import org.jspecify.annotations.Nullable;

/**
 * A turtle upgrade that is a module (#97): in a module slot it is a device of the turtle, on none of its sides. Internal
 * until the module API of #97 P7.
 */
public interface TurtleModuleUpgrade {
    /**
     * Create the device of a module. Called again whenever the module is plugged in.
     *
     * @param module The module slot.
     * @return Its device, or {@code null} for none.
     */
    @Nullable IPeripheral createDevice(TurtleModule module);

    /**
     * Called every tick, on the client and the server, while the module is plugged in.
     *
     * @param module The module slot.
     */
    default void update(TurtleModule module) {
    }
}
