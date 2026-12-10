// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import net.minecraft.core.Direction;

public enum MoveDirection {
    FORWARD,
    BACK,
    UP,
    DOWN;

    public Direction toWorldDir(ITurtleAccess turtle) {
        return switch (this) {
            case FORWARD -> turtle.getDirection();
            case BACK -> turtle.getDirection().getOpposite();
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
        };
    }
}
