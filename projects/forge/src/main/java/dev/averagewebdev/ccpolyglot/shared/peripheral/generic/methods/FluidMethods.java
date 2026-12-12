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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static dev.averagewebdev.ccpolyglot.shared.util.ArgumentHelpers.getRegistryEntry;

/**
 * Fluid methods for Forge's fluid {@link ResourceHandler}.
 */
public final class FluidMethods extends AbstractFluidMethods<FluidMethods.StorageWrapper> {
    private final MinecraftServer server;

    public FluidMethods(MinecraftServer server) {
        this.server = server;
    }

    public record StorageWrapper(ResourceHandler<FluidResource> storage) {
    }

    @Override
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    @SuppressWarnings("unchecked")
    public Map<@Index Integer, Detail<FluidBasicDetail>> tanks(IFluidHandler fluids) {
        Map<Integer, Detail<FluidBasicDetail>> result = new LinkedHashMap<>();
        var size = fluids.getTanks();
        for (var i = 0; i < size; i++) {
            var stack = fluids.getFluidInTank(i);
            if (!stack.isEmpty()) result.put(i, (Detail<FluidBasicDetail>) ForgeDetailRegistries.FLUID_STACK.getBasicDetails(stack));
=======
    @LuaFunction(mainThread = true)
    public Map<Integer, Map<String, ?>> tanks(FluidMethods.StorageWrapper wrapper) {
        var storage = wrapper.storage();
        Map<Integer, Map<String, ?>> result = new HashMap<>();
        var size = storage.size();
        for (var i = 0; i < size; i++) {
            var stack = storage.getResource(i).toStack(storage.getAmountAsInt(i));
            if (!stack.isEmpty()) {
                result.put(i + 1, ForgeDetailRegistries.FLUID_STACK.getBasicDetails(server.registryAccess(), stack));
            }
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
        FluidMethods.StorageWrapper from, IComputerAccess computer,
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

        return moveFluid(from.storage(), to, fluid, actualLimit);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullFluid(
        FluidMethods.StorageWrapper to, IComputerAccess computer,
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

        return moveFluid(from, to.storage(), fluid, actualLimit);
    }

    public static @Nullable StorageWrapper extractContainer(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var storage = CapabilityUtil.getCapability(level, Capabilities.Fluid.BLOCK, pos, state, blockEntity, direction);
        return storage == null ? null : new StorageWrapper(storage);
    }

    @Nullable
<<<<<<< HEAD
    public static IFluidHandler extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return EquippedHandlers.fluids(equipment);
=======
    private static ResourceHandler<FluidResource> extractHandler(IPeripheral peripheral) {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        var object = peripheral.getTarget();
        var direction = peripheral instanceof dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral sided ? sided.side() : null;

        if (object instanceof BlockEntity blockEntity) {
            if (blockEntity.isRemoved()) return null;

            var level = blockEntity.getLevel();
            if (!(level instanceof ServerLevel serverLevel)) return null;

            var result = CapabilityUtil.getCapability(serverLevel, Capabilities.Fluid.BLOCK, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
            if (result != null) return result;
        }

        return null;
    }

    /**
     * Move fluid from one handler to another.
     *
     * @param from  The handler to move from.
     * @param fluid The fluid to extract.
     * @param limit The maximum amount of fluid to move.
     * @param to    The handler to move to.
     * @return The amount of fluid moved.
     */
    private static int moveFluid(ResourceHandler<FluidResource> from, ResourceHandler<FluidResource> to, @Nullable Fluid fluid, int limit) {
        Predicate<FluidResource> predicate = fluid == null ? x -> true : x -> x.is(fluid);
        var moved = ResourceHandlerUtil.moveFirst(from, to, predicate, limit, null);
        return moved == null ? 0 : moved.amount();
    }
}
