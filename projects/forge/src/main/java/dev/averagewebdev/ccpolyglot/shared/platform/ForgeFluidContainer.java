// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link FluidContainer} over NeoForge's {@link IFluidHandler}, whose amounts are millibuckets already.
 *
 * @param handler  The fluid handler.
 * @param onChange Called after a change, e.g. to write an item handler's container back.
 */
record ForgeFluidContainer(IFluidHandler handler, Runnable onChange) implements FluidContainer {
    @Override
    public List<Amount> tanks() {
        var tanks = new ArrayList<Amount>(handler.getTanks());
        for (var i = 0; i < handler.getTanks(); i++) {
            var stack = handler.getFluidInTank(i);
            tanks.add(stack.isEmpty() ? Amount.EMPTY : new Amount(stack.getFluid(), stack.getAmount()));
        }
        return tanks;
    }

    @Override
    public long capacity() {
        long capacity = 0;
        for (var i = 0; i < handler.getTanks(); i++) capacity += handler.getTankCapacity(i);
        return capacity;
    }

    @Override
    public List<Long> tankCapacities() {
        var capacities = new ArrayList<Long>(handler.getTanks());
        for (var i = 0; i < handler.getTanks(); i++) capacities.add((long) handler.getTankCapacity(i));
        return capacities;
    }

    @Override
    public long insert(Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0) return 0;
        var inserted = handler.fill(new FluidStack(fluid, clamp(amount)), action(simulate));
        if (inserted > 0 && !simulate) onChange.run();
        return inserted;
    }

    @Override
    public Amount extract(@Nullable Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0) return Amount.EMPTY;
        var extracted = fluid == null
            ? handler.drain(clamp(amount), action(simulate))
            : handler.drain(new FluidStack(fluid, clamp(amount)), action(simulate));
        if (extracted.isEmpty()) return Amount.EMPTY;
        if (!simulate) onChange.run();
        return new Amount(extracted.getFluid(), extracted.getAmount());
    }

    private static int clamp(long amount) {
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }

    private static IFluidHandler.FluidAction action(boolean simulate) {
        return simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE;
    }
}
