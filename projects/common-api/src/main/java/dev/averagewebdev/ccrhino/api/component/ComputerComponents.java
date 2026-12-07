// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.api.component;

import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.pocket.IPocketAccess;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;

/**
 * The {@link ComputerComponent}s provided by CC: Rhino.
 */
public class ComputerComponents {
    /**
     * The {@link ITurtleAccess} associated with a turtle.
     */
    public static final ComputerComponent<ITurtleAccess> TURTLE = ComputerComponent.create(CCRhinoAPI.MOD_ID, "turtle");

    /**
     * The {@link IPocketAccess} associated with a pocket computer.
     */
    public static final ComputerComponent<IPocketAccess> POCKET = ComputerComponent.create(CCRhinoAPI.MOD_ID, "pocket");

    /**
     * This component is only present on "command computers", and other computers with admin capabilities.
     */
    public static final ComputerComponent<AdminComputer> ADMIN_COMPUTER = ComputerComponent.create(CCRhinoAPI.MOD_ID, "admin_computer");
}
