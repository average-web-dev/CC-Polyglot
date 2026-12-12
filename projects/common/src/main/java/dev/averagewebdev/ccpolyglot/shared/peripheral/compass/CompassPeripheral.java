// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.compass;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.TurtleAPI.DirectionVector;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;


/**
 * A compass equipped on a turtle or a pocket computer. It points where the compass in it would point: a compass towards
 * the world spawn, a lodestone compass towards its lodestone, a recovery compass (pocket computers only) towards the
 * holder's last death point.
 * <p>
 * Equipping a compass (or a wireless modem, which has a compass needle inside) also lets {@code turtle.getFacing()} and
 * {@code pocket.getFacing()} work.
 *
 * @cc.module compass
 */
public abstract class CompassPeripheral implements IPeripheral {
    /** The type of the peripheral. */
    public static final String TYPE = "compass";

    /** The error code thrown when a device needs a compass to know which way it faces. */
    public static final String ERR_NO_COMPASS = "ERR_NO_COMPASS";

    // The needle spins closer than this to its target, as in CompassItemPropertyFunction.
    private static final double MIN_DISTANCE = 1.0E-5;

    /** @return The level the compass is in. */
    protected abstract ServerLevel level();

    /** @return Where the compass is. */
    protected abstract Vec3 position();

    /** @return The equipped compass item. */
    protected abstract ItemStack compass();

    /**
     * Store the compass's changed components (a lodestone compass whose lodestone is gone).
     *
     * @param data The compass item's new component patch.
     */
    protected abstract void setCompassData(DataComponentPatch data);

    /** @return The player holding the compass, for a recovery compass. */
    protected @Nullable Player player() {
        return null;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    /**
     * Where the compass points, as a direction of length 1 (never a position or a distance).
     * <p>
     * A compass points towards the world spawn and a recovery compass towards the holder's last death point; both
     * point horizontally ({@code y} is 0), like their needle. A lodestone compass points straight at its lodestone,
     * also up or down.
     *
     * @return The direction, or {@code null} where the needle would spin: no spawn point in this dimension, the target
     * in another dimension, the lodestone destroyed, no death point, or standing on the target.
     */
    @ScriptFunction(value = "getTarget", mainThread = true)
    public final @Nullable DirectionVector getCompassTarget() {
        var level = level();
        var target = findTarget(level, compass());
        if (target == null || !target.pos().dimension().equals(level.dimension())) return null;

        var direction = Vec3.atCenterOf(target.pos().pos()).subtract(position());
        if (target.horizontal()) direction = new Vec3(direction.x, 0, direction.z);
        if (direction.length() < MIN_DISTANCE) return null;

        direction = direction.normalize();
        return new DirectionVector(direction.x, direction.y, direction.z);
    }

    private record Target(GlobalPos pos, boolean horizontal) {
    }

    private @Nullable Target findTarget(ServerLevel level, ItemStack compass) {
        if (compass.is(Items.RECOVERY_COMPASS)) {
            var player = player();
            return player == null ? null : player.getLastDeathLocation().map(pos -> new Target(pos, true)).orElse(null);
        }

        var tracker = compass.get(DataComponents.LODESTONE_TRACKER);
        if (tracker != null) {
            // Forget a destroyed lodestone, as a compass in an inventory does every tick.
            var updated = tracker.tick(level);
            if (!updated.equals(tracker)) {
                var copy = compass.copy();
                copy.set(DataComponents.LODESTONE_TRACKER, updated);
                setCompassData(copy.getComponentsPatch());
            }
            return updated.target().map(pos -> new Target(pos, false)).orElse(null);
        }

        // As vanilla's compass: the world spawn, while it is in this dimension.
        var spawn = level.getRespawnData().globalPos();
        return spawn.dimension() == level.dimension() ? new Target(spawn, true) : null;
    }

    /**
     * The error thrown when a device without a compass is asked which way it faces.
     *
     * @param device The device ("turtle", "pocket computer").
     * @return The error to throw.
     */
    public static ScriptException noCompass(String device) {
        return ScriptError.state(ERR_NO_COMPASS, "The " + device + " needs a compass or a wireless modem to know which way it faces").exception();
    }

    /**
     * A horizontal direction as a vector.
     *
     * @param direction The direction.
     * @return Its vector.
     */
    public static DirectionVector toVector(Direction direction) {
        return new DirectionVector(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }
}
