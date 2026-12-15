// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.client.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;

/**
 * A functional interface to register a {@link TurtleUpgradeModeller} for a class of turtle upgrades.
 * <p>
 * This interface is largely intended to be used from multi-loader code, to allow sharing registration code between
 * multiple loaders.
 * <p>
 * Turtles no longer draw upgrade modellers: a turtle's looks (#97 P6) replace them.
 */
// TODO(#125): replaced by the turtle looks in the mod API (#97 P7); kept until then.
@FunctionalInterface
public interface RegisterTurtleUpgradeModeller {
    /**
     * Register a {@link TurtleUpgradeModeller}.
     *
     * @param type     The turtle upgrade type.
     * @param modeller The upgrade modeller.
     * @param <T>      The type of the turtle upgrade.
     */
    <T extends ITurtleUpgrade> void register(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller);
}
