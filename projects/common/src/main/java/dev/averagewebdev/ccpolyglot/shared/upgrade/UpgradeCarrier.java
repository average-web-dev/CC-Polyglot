// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Something with upgrade slots (#97), as an {@link UpgradeHook} sees it.
 */
public interface UpgradeCarrier {
    /**
     * What kind of carrier this is.
     *
     * @return Its kind.
     */
    CarrierKind kind();

    /**
     * The level the carrier is in.
     *
     * @return Its level.
     */
    Level level();

    /**
     * Where the carrier is.
     *
     * @return Its position.
     */
    BlockPos position();

    /**
     * The carrier's attribute values, with its upgrades.
     *
     * @return Its values.
     */
    CarrierAttributeValues attributes();

    /**
     * The turtle, if the carrier is one.
     *
     * @return The turtle, or {@code null}.
     */
    @Nullable ITurtleAccess turtle();
}
