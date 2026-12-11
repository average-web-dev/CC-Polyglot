// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * Our tank as NeoForge's fluid handler, over its {@link TankContents}: the placed tank's, or an item's
 * ({@link Item}). It only takes plain fluids (without data components).
 */
public class ForgeTankFluidHandler implements IFluidHandler {
    private final TankContents.Holder tank;

    public ForgeTankFluidHandler(TankContents.Holder tank) {
        this.tank = tank;
    }

    /**
     * Whether the tank may change: an item tank only when it is a single item.
     *
     * @return Whether fluid may be moved.
     */
    protected boolean canChange() {
        return true;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int slot) {
        var contents = tank.getContents();
        return contents.isEmpty() ? FluidStack.EMPTY : new FluidStack(contents.fluid(), contents.amount());
    }

    @Override
    public int getTankCapacity(int slot) {
        return TankContents.CAPACITY;
    }

    @Override
    public boolean isFluidValid(int slot, FluidStack stack) {
        return TankContents.accepts(stack.getFluid()) && stack.getComponentsPatch().isEmpty();
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (!canChange() || !isFluidValid(0, resource)) return 0;
        return TankContents.insert(tank, resource.getFluid(), resource.getAmount(), action.simulate());
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (!canChange() || resource.isEmpty() || !resource.getComponentsPatch().isEmpty()) return FluidStack.EMPTY;
        return toStack(TankContents.extract(tank, resource.getFluid(), resource.getAmount(), action.simulate()));
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (!canChange()) return FluidStack.EMPTY;
        return toStack(TankContents.extract(tank, Fluids.EMPTY, maxDrain, action.simulate()));
    }

    private static FluidStack toStack(FluidContainer.Amount amount) {
        return amount.isEmpty() ? FluidStack.EMPTY : new FluidStack(amount.fluid(), (int) amount.amount());
    }

    /**
     * A tank item as an item fluid handler.
     */
    public static final class Item extends ForgeTankFluidHandler implements IFluidHandlerItem {
        private final ItemStack container;

        public Item(ItemStack container) {
            super(TankContents.of(container));
            this.container = container;
        }

        @Override
        protected boolean canChange() {
            return container.getCount() == 1;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }
    }
}
