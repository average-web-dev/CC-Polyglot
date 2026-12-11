// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * How the blocks around a turtle reach a fluid item equipped on it (a tank), only while it is equipped on a turtle.
 * Pipes and pumps next to the turtle fill and drain the tank through the turtle's sides, each side at most at its fill
 * and drain rate for this tank (in millibuckets per tick, capped by the server's maximum). By default every side may
 * fill the tank and none may drain it; the rates go back to the defaults whenever the tank is equipped again. A player
 * with a bucket fills and empties the tanks without rates.
 * <p>
 * {@code transferFluid} and {@code absorbFluid} move fluid between this tank and the block on a side at once, without
 * the side's rate.
 *
 * @cc.module turtle_equipment.fluid_storage.exchange
 */
public final class EquipmentFluidExchange {
    private final EquippedItem item;
    private final TurtleEquipmentCarrier carrier;

    EquipmentFluidExchange(EquippedItem item, TurtleEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    private TurtleAccessInternal turtle() {
        return (TurtleAccessInternal) carrier.turtle();
    }

    /**
     * Set how much fluid (mB/t) a block on a side of the turtle may put into this tank.
     *
     * @param side The turtle-relative side ("front", "back", "left", "right", "top", "bottom").
     * @param rate The fill rate in mB/t; {@code 0} closes that side for filling.
     * @throws ScriptException If the rate is negative.
     */
    // Main thread: storing the rate marks the block entity changed, which touches the level.
    @ScriptFunction(mainThread = true)
    public void setFillRate(ComputerSide side, int rate) throws ScriptException {
        if (rate < 0) throw new ScriptException("Rate must be 0 or more");
        turtle().setFluidFillRate(carrier.side(), side, rate);
    }

    /**
     * Get how much fluid (mB/t) a block on a side of the turtle may put into this tank.
     *
     * @param side The turtle-relative side.
     * @return The fill rate in mB/t ({@code 0} if that side cannot fill it).
     */
    @ScriptFunction
    public int getFillRate(ComputerSide side) {
        return turtle().getFluidFillRate(carrier.side(), side);
    }

    /**
     * Set how much fluid (mB/t) a block on a side of the turtle may take out of this tank.
     *
     * @param side The turtle-relative side.
     * @param rate The drain rate in mB/t; {@code 0} closes that side for draining.
     * @throws ScriptException If the rate is negative.
     */
    // Main thread: storing the rate marks the block entity changed, which touches the level.
    @ScriptFunction(mainThread = true)
    public void setDrainRate(ComputerSide side, int rate) throws ScriptException {
        if (rate < 0) throw new ScriptException("Rate must be 0 or more");
        turtle().setFluidDrainRate(carrier.side(), side, rate);
    }

    /**
     * Get how much fluid (mB/t) a block on a side of the turtle may take out of this tank.
     *
     * @param side The turtle-relative side.
     * @return The drain rate in mB/t ({@code 0} if that side cannot drain it).
     */
    @ScriptFunction
    public int getDrainRate(ComputerSide side) {
        return turtle().getFluidDrainRate(carrier.side(), side);
    }

    /**
     * Get the server's maximum fill rate (mB/t): a higher fill rate is capped to it.
     *
     * @return The maximum fill rate in mB/t.
     */
    @ScriptFunction
    public int getMaxFillRate() {
        return Config.turtleMaxFluidFillRate;
    }

    /**
     * Get the server's maximum drain rate (mB/t): a higher drain rate is capped to it.
     *
     * @return The maximum drain rate in mB/t.
     */
    @ScriptFunction
    public int getMaxDrainRate() {
        return Config.turtleMaxFluidDrainRate;
    }

    /**
     * Move fluid from this tank into the block on a side of the turtle (a tank, a machine). The side's drain rate does
     * not apply, the server's maximum drain rate does.
     *
     * @param side   The turtle-relative side.
     * @param amount The most to move, in millibuckets. Defaults to the server's maximum drain rate.
     * @param fluid  The fluid to move (such as {@code "minecraft:water"}). Defaults to any.
     * @return The amount moved, {@code 0} if nothing moved (no block that holds fluids, an empty tank, no room).
     * @throws ScriptException If the amount is negative or the fluid unknown.
     */
    @ScriptFunction(mainThread = true)
    public int transferFluid(ComputerSide side, Optional<Integer> amount, Optional<String> fluid) throws ScriptException {
        var limit = limit(amount, Config.turtleMaxFluidDrainRate);
        var filter = fluid(fluid);
        var neighbour = neighbour(side);
        if (limit == 0 || neighbour == null) return 0;
        return (int) FluidContainer.move(item.fluids(), neighbour, filter, limit).amount();
    }

    /**
     * Move fluid from the block on a side of the turtle into this tank. The side's fill rate does not apply, the
     * server's maximum fill rate does.
     *
     * @param side   The turtle-relative side.
     * @param amount The most to move, in millibuckets. Defaults to the server's maximum fill rate.
     * @param fluid  The fluid to move (such as {@code "minecraft:water"}). Defaults to any.
     * @return The amount moved, {@code 0} if nothing moved (no block that holds fluids, nothing to take, no room).
     * @throws ScriptException If the amount is negative or the fluid unknown.
     */
    @ScriptFunction(mainThread = true)
    public int absorbFluid(ComputerSide side, Optional<Integer> amount, Optional<String> fluid) throws ScriptException {
        var limit = limit(amount, Config.turtleMaxFluidFillRate);
        var filter = fluid(fluid);
        var neighbour = neighbour(side);
        if (limit == 0 || neighbour == null) return 0;
        return (int) FluidContainer.move(neighbour, item.fluids(), filter, limit).amount();
    }

    private @Nullable FluidContainer neighbour(ComputerSide side) {
        var turtle = carrier.turtle();
        var dir = DirectionUtil.toWorld(turtle.getDirection(), side);
        return PlatformHelper.get().getFluidContainer((ServerLevel) turtle.getLevel(), turtle.getPosition().relative(dir), dir.getOpposite());
    }

    private static long limit(Optional<Integer> amount, int max) throws ScriptException {
        if (amount.isEmpty()) return max;
        if (amount.get() < 0) throw new ScriptException("Amount must be 0 or more");
        return Math.min(amount.get(), max);
    }

    private static @Nullable Fluid fluid(Optional<String> name) throws ScriptException {
        if (name.isEmpty()) return null;
        var id = ResourceLocation.tryParse(name.get());
        var fluid = id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
        if (fluid == null || fluid == Fluids.EMPTY) throw new ScriptException("Unknown fluid " + name.get());
        return fluid;
    }
}
