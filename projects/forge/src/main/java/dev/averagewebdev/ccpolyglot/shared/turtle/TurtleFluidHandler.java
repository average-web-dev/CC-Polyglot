// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.TurtleTanks;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The fluid items equipped on a turtle (its tanks) as an {@link IFluidHandler} on one face, or for a player's bucket.
 * Each tank has its own fill and drain rate per turtle-relative side (set through its {@code turtle_equipment} device),
 * which caps every operation; a face without a side may fill up to the server's maximum and never drain. Filling goes
 * to a tank that already holds the fluid first, then left before right.
 * <p>
 * The tanks are looked up on every call, as callers may keep the handler.
 */
public final class TurtleFluidHandler implements IFluidHandler {
    private final TurtleAccessInternal turtle;
    private final @Nullable Direction side;
    private final boolean player;

    private record Part(TurtleTanks.Tank tank, IFluidHandlerItem handler) {
        void store() {
            tank.item().set(handler.getContainer());
        }
    }

    public TurtleFluidHandler(TurtleAccessInternal turtle, @Nullable Direction side, boolean player) {
        this.turtle = turtle;
        this.side = side;
        this.player = player;
    }

    private List<Part> parts() {
        var tanks = player ? TurtleTanks.forPlayer(turtle) : TurtleTanks.from(turtle, side);
        var parts = new ArrayList<Part>(tanks.size());
        for (var tank : tanks) {
            var handler = tank.item().get().getCapability(Capabilities.FluidHandler.ITEM);
            if (handler != null) parts.add(new Part(tank, handler));
        }
        return parts;
    }

    @Override
    public int getTanks() {
        var count = 0;
        for (var part : parts()) count += part.handler().getTanks();
        return count;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        for (var part : parts()) {
            var tanks = part.handler().getTanks();
            if (tank < tanks) return part.handler().getFluidInTank(tank);
            tank -= tanks;
        }
        return FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        for (var part : parts()) {
            var tanks = part.handler().getTanks();
            if (tank < tanks) return part.handler().getTankCapacity(tank);
            tank -= tanks;
        }
        return 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        for (var part : parts()) {
            var tanks = part.handler().getTanks();
            if (tank < tanks) return part.tank().fillRate() > 0 && part.handler().isFluidValid(tank, stack);
            tank -= tanks;
        }
        return false;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) return 0;

        var parts = parts();
        // A tank that already holds the fluid first.
        parts.sort((a, b) -> Boolean.compare(holds(b, resource), holds(a, resource)));

        var remaining = resource.getAmount();
        for (var part : parts) {
            if (remaining <= 0) break;
            var rate = part.tank().fillRate();
            if (rate <= 0) continue;

            var filled = part.handler().fill(resource.copyWithAmount(Math.min(remaining, rate)), action);
            if (filled <= 0) continue;
            if (action.execute()) part.store();
            remaining -= filled;
        }
        return resource.getAmount() - remaining;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) return FluidStack.EMPTY;

        var remaining = resource.getAmount();
        for (var part : parts()) {
            if (remaining <= 0) break;
            var rate = part.tank().drainRate();
            if (rate <= 0) continue;

            var drained = part.handler().drain(resource.copyWithAmount(Math.min(remaining, rate)), action);
            if (drained.isEmpty()) continue;
            if (action.execute()) part.store();
            remaining -= drained.getAmount();
        }
        var total = resource.getAmount() - remaining;
        return total <= 0 ? FluidStack.EMPTY : resource.copyWithAmount(total);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) return FluidStack.EMPTY;
        for (var part : parts()) {
            var rate = part.tank().drainRate();
            if (rate <= 0) continue;
            var available = part.handler().drain(Math.min(maxDrain, rate), FluidAction.SIMULATE);
            if (!available.isEmpty()) return drain(available.copyWithAmount(maxDrain), action);
        }
        return FluidStack.EMPTY;
    }

    private static boolean holds(Part part, FluidStack fluid) {
        var handler = part.handler();
        for (var i = 0; i < handler.getTanks(); i++) {
            if (FluidStack.isSameFluidSameComponents(handler.getFluidInTank(i), fluid)) return true;
        }
        return false;
    }
}
