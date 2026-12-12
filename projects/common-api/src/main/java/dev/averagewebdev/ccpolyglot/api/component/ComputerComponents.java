// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.component;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.PocketComputer;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;

/**
 * The {@link ComputerComponent}s provided by CC: Polyglot.
 */
public class ComputerComponents {
    /**
     * The {@link ITurtleAccess} associated with a turtle.
     */
    public static final ComputerComponent<ITurtleAccess> TURTLE = ComputerComponent.create(CCPolyglotAPI.MOD_ID, "turtle");

    /**
     * The {@link IPocketAccess} associated with a pocket computer.
     */
    public static final ComputerComponent<PocketComputer> POCKET = ComputerComponent.create(CCPolyglotAPI.MOD_ID, "pocket");

    /**
     * This component is only present on "command computers", and other computers with admin capabilities.
     */
    public static final ComputerComponent<AdminComputer> ADMIN_COMPUTER = ComputerComponent.create(CCPolyglotAPI.MOD_ID, "admin_computer");
}
