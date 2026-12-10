// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.*;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleHand;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

public class TurtleToolCommand implements TurtleCommand {
    private final TurtleVerb verb;
    private final InteractDirection direction;
    private final @Nullable TurtleSide side;
    private final TurtleHand.Options options;

    public TurtleToolCommand(TurtleVerb verb, InteractDirection direction, @Nullable TurtleSide side) {
        this(verb, direction, side, TurtleHand.Options.DEFAULT);
    }

    private TurtleToolCommand(TurtleVerb verb, InteractDirection direction, @Nullable TurtleSide side, TurtleHand.Options options) {
        this.verb = verb;
        this.direction = direction;
        this.side = side;
        this.options = options;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        TurtleCommandResult firstFailure = null;
        for (var side : TurtleSide.values()) {
            if (this.side != null && this.side != side) continue;

            var upgrade = turtle.getUpgrade(side);
            if (upgrade == null || !upgrade.getUpgradeType().isTool()) continue;
            // Only a hand breaks blocks by force.
            if (options.force() && !(upgrade instanceof TurtleHand)) continue;

            var result = upgrade instanceof TurtleHand hand
                ? hand.act(turtle, side, verb, direction.toWorldDir(turtle), options)
                : upgrade.useTool(turtle, side, verb, direction.toWorldDir(turtle));
            if (result.isSuccess()) {
                var swing = side == TurtleSide.LEFT ? TurtleAnimation.SWING_LEFT_TOOL : TurtleAnimation.SWING_RIGHT_TOOL;
                // A dig takes its own time (TimedDig): its swing only shows it.
                if (verb == TurtleVerb.DIG && turtle instanceof TurtleBrain brain) {
                    brain.playCosmeticAnimation(swing);
                } else {
                    turtle.playAnimation(swing);
                }
                return result;
            } else if (firstFailure == null && !(result.isFailure() && result.getErrorCode() == null)) {
                // A failure without a code means this upgrade does not do the verb.
                firstFailure = result;
            }
        }
        if (firstFailure != null) return firstFailure;
        return options.force() ? TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Only a mechanical hand can dig by force")
            : TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "No tool to " + verb.name().toLowerCase(Locale.ROOT) + " with");
    }

    public static TurtleToolCommand attack(InteractDirection direction, @Nullable TurtleSide side) {
        return new TurtleToolCommand(TurtleVerb.ATTACK, direction, side);
    }

    public static TurtleToolCommand dig(InteractDirection direction, @Nullable TurtleSide side) {
        return new TurtleToolCommand(TurtleVerb.DIG, direction, side);
    }

    public static TurtleToolCommand dig(InteractDirection direction, @Nullable TurtleSide side, TurtleHand.Options options) {
        return new TurtleToolCommand(TurtleVerb.DIG, direction, side, options);
    }

    public static TurtleToolCommand use(InteractDirection direction, @Nullable TurtleSide side, TurtleHand.Options options) {
        return new TurtleToolCommand(TurtleVerb.USE, direction, side, options);
    }
}
