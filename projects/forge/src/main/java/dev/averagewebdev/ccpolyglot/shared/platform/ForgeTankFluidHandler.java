// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * Our tank item as NeoForge's item fluid handler, over its {@link TankContents} component. It only takes plain
 * fluids (without data components).
 *
 * @param container The tank, changed in place.
 */
public record ForgeTankFluidHandler(ItemStack container) implements IFluidHandlerItem {
    @Override
    public ItemStack getContainer() {
        return container;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        var contents = TankContents.get(container);
        return contents.isEmpty() ? FluidStack.EMPTY : new FluidStack(contents.fluid(), contents.amount());
    }

    @Override
    public int getTankCapacity(int tank) {
        return TankContents.CAPACITY;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return TankContents.accepts(stack.getFluid()) && stack.getComponentsPatch().isEmpty();
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (container.getCount() != 1 || !isFluidValid(0, resource)) return 0;
        return TankContents.insert(container, resource.getFluid(), resource.getAmount(), action.simulate());
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (container.getCount() != 1 || resource.isEmpty() || !resource.getComponentsPatch().isEmpty()) return FluidStack.EMPTY;
        return toStack(TankContents.extract(container, resource.getFluid(), resource.getAmount(), action.simulate()));
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (container.getCount() != 1) return FluidStack.EMPTY;
        return toStack(TankContents.extract(container, Fluids.EMPTY, maxDrain, action.simulate()));
    }

    private static FluidStack toStack(FluidContainer.Amount amount) {
        return amount.isEmpty() ? FluidStack.EMPTY : new FluidStack(amount.fluid(), (int) amount.amount());
    }
}
