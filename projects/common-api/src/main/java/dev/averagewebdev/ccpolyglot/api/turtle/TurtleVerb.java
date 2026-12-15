// Copyright Daniel Ratcliffe, 2011-2022. This API may be redistributed unmodified and in full only.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.api.turtle;

/**
 * The actions a turtle's hands perform with the items they hold: digging and attacking.
 */
public enum TurtleVerb {
    /**
     * The turtle called {@code turtle.dig()}, {@code turtle.digUp()} or {@code turtle.digDown()}.
     */
    DIG,

    /**
     * The turtle called {@code turtle.attack()}, {@code turtle.attackUp()} or {@code turtle.attackDown()}.
     */
    ATTACK,

    /**
     * The turtle called {@code turtle.use()}, {@code turtle.useUp()} or {@code turtle.useDown()}: a right click with
     * the tool, such as tilling dirt with a hoe or stripping a log with an axe.
     */
    USE,
}
