// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import net.minecraft.util.StringRepresentable;

/**
 * How far a pocket computer may reach into the player carrying it (server option {@code pocket.player_access}).
 */
public enum PlayerAccessLevel implements StringRepresentable {
    /** Nothing: no reading, no charging (the {@code player} module and the charger fail with {@code EPERM}). */
    OFF("off"),

    /**
     * Read the player's items, state and target, and charge or discharge their items from an equipped energy item;
     * nothing is moved or used.
     */
    READ_ONLY("read_only"),

    /** Everything: moving, dropping and using the player's items too (with the player upgrade). */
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
