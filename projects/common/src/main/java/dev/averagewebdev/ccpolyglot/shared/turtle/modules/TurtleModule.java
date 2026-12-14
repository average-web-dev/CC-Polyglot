// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.modules;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A filled module slot of a turtle (#97): the module, its data and its device.
 */
public interface TurtleModule {
    /** The turtle. */
    TurtleAccessInternal turtle();

    /** The slot, from 0. */
    int slot();

    /** The module's upgrade. */
    ITurtleUpgrade upgrade();

    /** The module's item. */
    ItemStack item();

    /** The module's data. */
    DataComponentPatch data();

    /**
     * Change the module's data, and send it to clients.
     *
     * @param data The new data.
     */
    void updateData(DataComponentPatch data);

    /** A handle on the module, which may be passed to another thread, invalid once the module is gone. */
    UpgradeHandle<ITurtleUpgrade> handle();

    /** The module's device, or {@code null} while it has none (no device, or a slot the turtle no longer has). */
    @Nullable IPeripheral device();

    /** The device's id, or {@code null} while it is not attached to the turtle's computer. */
    @Nullable String deviceId();
}
