// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.ForgeDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.shared.details.FluidBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.EquippedHandlers;
import dev.averagewebdev.ccpolyglot.shared.util.CapabilityUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.averagewebdev.ccpolyglot.shared.util.ArgumentHelpers.getRegistryEntry;

/**
 * Fluid methods for Forge's {@link IFluidHandler}.
 */
public final class FluidMethods extends AbstractFluidMethods<IFluidHandler> {
    @Override
    @ScriptFunction(mainThread = true)
    @SuppressWarnings("unchecked")
    public Map<@Index Integer, Detail<FluidBasicDetail>> tanks(IFluidHandler fluids) {
        Map<Integer, Detail<FluidBasicDetail>> result = new LinkedHashMap<>();
        var size = fluids.getTanks();
        for (var i = 0; i < size; i++) {
            var stack = fluids.getFluidInTank(i);
            if (!stack.isEmpty()) result.put(i, (Detail<FluidBasicDetail>) ForgeDetailRegistries.FLUID_STACK.getBasicDetails(stack));
        }

        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public List<TankInfo> getTanks(IFluidHandler fluids) {
        var size = fluids.getTanks();
        var result = new ArrayList<TankInfo>(size);
        for (var i = 0; i < size; i++) {
            var stack = fluids.getFluidInTank(i);
            result.add(new TankInfo(
                stack.isEmpty() ? null : BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString(),
                stack.getAmount(), fluids.getTankCapacity(i)
            ));
        }
        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public long getCapacity(IFluidHandler fluids) {
        long capacity = 0;
        for (var i = 0; i < fluids.getTanks(); i++) capacity += fluids.getTankCapacity(i);
        return capacity;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public FluidLimits getFluidLimits(IFluidHandler fluids, Optional<String> fluidName) throws ScriptException {
        Fluid fluid = fluidName.isPresent() ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID) : null;
        if (fluid == null) {
            for (var i = 0; i < fluids.getTanks() && fluid == null; i++) {
                var stack = fluids.getFluidInTank(i);
                if (!stack.isEmpty()) fluid = stack.getFluid();
            }
        }
        if (fluid == null) return new FluidLimits(null, true, true, 0, 0);

        var maxInsert = fluids.fill(new FluidStack(fluid, Integer.MAX_VALUE), IFluidHandler.FluidAction.SIMULATE);
        long maxExtract = 0;
        for (var i = 0; i < fluids.getTanks(); i++) {
            var stack = fluids.getFluidInTank(i);
            if (stack.getFluid() != fluid) continue;
            maxExtract = fluids.drain(stack.copyWithAmount(Integer.MAX_VALUE), IFluidHandler.FluidAction.SIMULATE).getAmount();
            break;
        }
        // NeoForge's fluid handlers do not say whether they accept fluids at all.
        return new FluidLimits(BuiltInRegistries.FLUID.getKey(fluid).toString(), true, true, maxInsert, maxExtract);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushFluid(
        IFluidHandler from, IComputerAccess computer,
        String toName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        var fluid = fluidName.isPresent()
            ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID)
            : null;

        // Find location to transfer to
        var location = computer.getAvailablePeripheral(toName);
        if (location == null) throw new ScriptException("Target '" + toName + "' does not exist");

        var to = extractHandler(location);
        if (to == null) throw new ScriptException("Target '" + toName + "' is not a tank");

        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");

        return fluid == null
            ? moveFluid(from, actualLimit, to)
            : moveFluid(from, fluid, actualLimit, to);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullFluid(
        IFluidHandler to, IComputerAccess computer,
        String fromName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        var fluid = fluidName.isPresent()
            ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID)
            : null;

        // Find location to transfer to
        var location = computer.getAvailablePeripheral(fromName);
        if (location == null) throw new ScriptException("Target '" + fromName + "' does not exist");

        var from = extractHandler(location);
        if (from == null) throw new ScriptException("Target '" + fromName + "' is not a tank");

        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");

        return fluid == null
            ? moveFluid(from, actualLimit, to)
            : moveFluid(from, fluid, actualLimit, to);
    }

    @Nullable
    public static IFluidHandler extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return EquippedHandlers.fluids(equipment);
        var object = peripheral.getTarget();
        var direction = peripheral instanceof dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral sided ? sided.side() : null;

        if (object instanceof BlockEntity blockEntity) {
            if (blockEntity.isRemoved()) return null;

            var level = blockEntity.getLevel();
            if (!(level instanceof ServerLevel serverLevel)) return null;

            var result = CapabilityUtil.getCapability(serverLevel, Capabilities.FluidHandler.BLOCK, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
            if (result != null) return result;
        }

        if (object instanceof IFluidHandler handler) return handler;
        return null;
    }

    /**
     * Move any fluid from one handler to another.
     *
     * @param from  The handler to move from.
     * @param limit The maximum amount of fluid to move.
     * @param to    The handler to move to.
     * @return The amount of fluid moved.
     */
    private static int moveFluid(IFluidHandler from, int limit, IFluidHandler to) {
        return moveFluid(from, from.drain(limit, IFluidHandler.FluidAction.SIMULATE), limit, to);
    }

    /**
     * Move a specific fluid from one handler to another.
     *
     * @param from  The handler to move from.
     * @param fluid The fluid to move.
     * @param limit The maximum amount of fluid to move.
     * @param to    The handler to move to.
     * @return The amount of fluid moved.
     */
    private static int moveFluid(IFluidHandler from, Fluid fluid, int limit, IFluidHandler to) {
        // Rather than constructing the FluidStack directly, we try to find a matching fluid (but with possibly
        // different NBT components) in the tank.
        for (int i = 0, len = from.getTanks(); i < len; i++) {
            var currentFluid = from.getFluidInTank(i);
            if (currentFluid.getFluid() != fluid) continue;

            var extracted = from.drain(currentFluid, IFluidHandler.FluidAction.SIMULATE);
            if (!extracted.isEmpty()) return moveFluid(from, extracted, limit, to);
        }

        return 0;
    }

    /**
     * Move fluid from one handler to another.
     *
     * @param from      The handler to move from.
     * @param extracted The fluid which is extracted from {@code from}.
     * @param limit     The maximum amount of fluid to move.
     * @param to        The handler to move to.
     * @return The amount of fluid moved.
     */
    private static int moveFluid(IFluidHandler from, FluidStack extracted, int limit, IFluidHandler to) {
        if (extracted.isEmpty()) return 0;

        // Limit the amount to extract.
        extracted = extracted.copy();
        extracted.setAmount(Math.min(extracted.getAmount(), limit));

        var inserted = to.fill(extracted.copy(), IFluidHandler.FluidAction.EXECUTE);
        if (inserted <= 0) return 0;

        // Remove the item from the original inventory. Technically this could fail, but there's little we can do
        // about that.
        extracted.setAmount(inserted);
        from.drain(extracted, IFluidHandler.FluidAction.EXECUTE);
        return inserted;
    }
}
