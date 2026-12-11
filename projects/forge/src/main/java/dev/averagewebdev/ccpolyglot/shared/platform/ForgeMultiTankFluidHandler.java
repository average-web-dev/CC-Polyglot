// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * Our multi-tank as NeoForge's item fluid handler, over its {@link MultiTankContents}: a tank per fluid and one for a
 * new fluid ({@link MultiTankContents#tankCapacity}). It only takes plain fluids (without data components).
 */
public final class ForgeMultiTankFluidHandler implements IFluidHandlerItem {
    private final ItemStack container;

    public ForgeMultiTankFluidHandler(ItemStack container) {
        this.container = container;
    }

    private boolean canChange() {
        return container.getCount() == 1;
    }

    @Override
    public ItemStack getContainer() {
        return container;
    }

    @Override
    public int getTanks() {
        return MultiTankContents.get(container).tankCount();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        var fluids = MultiTankContents.get(container).fluids();
        if (tank < 0 || tank >= fluids.size()) return FluidStack.EMPTY;
        var fluid = fluids.get(tank);
        return new FluidStack(fluid.fluid(), fluid.amount());
    }

    @Override
    public int getTankCapacity(int tank) {
        return MultiTankContents.get(container).tankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack.getComponentsPatch().isEmpty() && MultiTankContents.get(container).insertable(stack.getFluid(), 1) > 0;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (!canChange() || resource.isEmpty() || !resource.getComponentsPatch().isEmpty()) return 0;
        return MultiTankContents.insert(container, resource.getFluid(), resource.getAmount(), action.simulate());
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (!canChange() || resource.isEmpty() || !resource.getComponentsPatch().isEmpty()) return FluidStack.EMPTY;
        return toStack(MultiTankContents.extract(container, resource.getFluid(), resource.getAmount(), action.simulate()));
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (!canChange()) return FluidStack.EMPTY;
        return toStack(MultiTankContents.extract(container, Fluids.EMPTY, maxDrain, action.simulate()));
    }

    private static FluidStack toStack(FluidContainer.Amount amount) {
        return amount.isEmpty() ? FluidStack.EMPTY : new FluidStack(amount.fluid(), (int) amount.amount());
    }
}
