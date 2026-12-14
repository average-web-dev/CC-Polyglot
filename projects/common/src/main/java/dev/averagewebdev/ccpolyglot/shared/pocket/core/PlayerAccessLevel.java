// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import net.minecraft.util.StringRepresentable;

/**
 * How far a pocket computer may reach into the player carrying it (server option {@code pocket.player_access}).
 */
public enum PlayerAccessLevel implements StringRepresentable {
    /** Nothing: no reading, no charging. */
    OFF("off"),

    /** Read the player's items and charge or discharge them from an equipped energy item; nothing is moved. */
    READ_ONLY("read_only"),

    /** Everything, moving items included (with the player upgrade). */
    FULL("full");

    private final String serialisedName;

    PlayerAccessLevel(String serialisedName) {
        this.serialisedName = serialisedName;
    }

    @Override
    public String getSerializedName() {
        return serialisedName;
    }
}
