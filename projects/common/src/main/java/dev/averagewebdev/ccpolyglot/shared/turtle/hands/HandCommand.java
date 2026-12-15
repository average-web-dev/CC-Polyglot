// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.hands;

import dev.averagewebdev.ccpolyglot.api.turtle.*;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.InteractDirection;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TimedDig;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * {@code dig}, {@code attack} or {@code use} with a hand. Without a hand given, the one that fits, by Minecraft's
 * logic with the right hand as the main hand: {@code use} tries the right hand, then the left when the right did
 * nothing; {@code dig} the right hand, then the left when the right's item does not harvest the block;
 * {@code attack} the right hand, or the left when only the left holds an item.
 */
public final class HandCommand implements TurtleCommand {
    private final TurtleVerb verb;
    private final InteractDirection direction;
    private final @Nullable TurtleSide hand;
    private final HandAction.Options options;

    private HandCommand(TurtleVerb verb, InteractDirection direction, @Nullable TurtleSide hand, HandAction.Options options) {
        this.verb = verb;
        this.direction = direction;
        this.hand = hand;
        this.options = options;
    }

    public static HandCommand attack(InteractDirection direction, @Nullable TurtleSide hand) {
        return new HandCommand(TurtleVerb.ATTACK, direction, hand, HandAction.Options.DEFAULT);
    }

    public static HandCommand dig(InteractDirection direction, @Nullable TurtleSide hand, HandAction.Options options) {
        return new HandCommand(TurtleVerb.DIG, direction, hand, options);
    }

    public static HandCommand use(InteractDirection direction, @Nullable TurtleSide hand, HandAction.Options options) {
        return new HandCommand(TurtleVerb.USE, direction, hand, options);
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess access) {
        var turtle = (TurtleAccessInternal) access;
        if (!turtle.getHands().present()) return TurtleCommandResult.failure(TurtleErrorCodes.NO_HANDS, "The turtle has no hands");

        var world = direction.toWorldDir(turtle);
        TurtleCommandResult first = null;
        for (var hand : hands(turtle, world)) {
            var result = HandAction.act(turtle, hand, verb, world, options);
            if (result.isSuccess()) {
                var swing = TimedDig.swing(hand);
                // A dig takes its own time (TimedDig): its swing only shows it.
                if (verb == TurtleVerb.DIG && turtle instanceof TurtleBrain brain) {
                    brain.playCosmeticAnimation(swing);
                } else {
                    turtle.playAnimation(swing);
                }
                return result;
            }
            if (first == null) first = result;
        }
        return Objects.requireNonNull(first);
    }

    private List<TurtleSide> hands(TurtleAccessInternal turtle, Direction world) {
        if (hand != null) return List.of(hand);
        var hands = turtle.getHands();
        return switch (verb) {
            case USE -> List.of(TurtleSide.RIGHT, TurtleSide.LEFT);
            // The hand that digs it fastest and keeps its drops, as a player picks a tool; the right one on a tie.
            case DIG -> HandAction.digScore(turtle, TurtleSide.LEFT, world) > HandAction.digScore(turtle, TurtleSide.RIGHT, world)
                ? List.of(TurtleSide.LEFT) : List.of(TurtleSide.RIGHT);
            case ATTACK -> hands.get(TurtleSide.RIGHT).isEmpty() && !hands.get(TurtleSide.LEFT).isEmpty()
                ? List.of(TurtleSide.LEFT) : List.of(TurtleSide.RIGHT);
        };
    }
}
