// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/**
 * The details of the entity in front of, above or below a turtle: the one an attack would hit. Players are passed
 * over, as a pocket computer's target does (#104 E11).
 */
public class TurtleInspectEntityCommand implements TurtleCommand {
    /** How far the ray reaches from the turtle's centre, as an attack's. */
    private static final double REACH = 1.5;

    private final InteractDirection direction;

    public TurtleInspectEntityCommand(InteractDirection direction) {
        this.direction = direction;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        var direction = this.direction.toWorldDir(turtle);
        var player = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction).player();
        var from = player.position();
        var to = from.add(player.getViewVector(1.0f).scale(REACH));
        var hit = WorldUtil.clip(turtle.getLevel(), from, to, null, entity -> !(entity instanceof Player));
        if (!(hit instanceof EntityHitResult entityHit)) return TurtleCommandResult.nothing(null, "No entity to inspect");
        return TurtleCommandResult.success(new Object[]{ EntityDetails.details(entityHit.getEntity()) });
    }
}
