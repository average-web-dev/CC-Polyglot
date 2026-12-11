// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.shared.details.DetailHelpers;
import dev.averagewebdev.ccpolyglot.shared.details.FluidBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelperImpl;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.averagewebdev.ccpolyglot.shared.util.ArgumentHelpers.getRegistryEntry;

/**
 * Fluid methods for Fabric's {@link Storage}{@code <FluidVariant>}, in millibuckets as on NeoForge.
 */
public final class FluidMethods extends AbstractFluidMethods<FluidMethods.StorageWrapper> {
    private static final long DROPLETS_PER_MB = FabricFluidContainer.DROPLETS_PER_MB;

    /**
     * Wrapper over a fluid {@link Storage}, as generic sources dispatch on the (erased) class of their target.
     *
     * @param storage The fluid storage.
     */
    public record StorageWrapper(Storage<FluidVariant> storage) {
        public FluidContainer container() {
            return new FabricFluidContainer(storage);
        }
    }

    @Override
    @ScriptFunction(mainThread = true)
    public Map<@Index Integer, Detail<FluidBasicDetail>> tanks(StorageWrapper fluids) {
        Map<Integer, Detail<FluidBasicDetail>> result = new LinkedHashMap<>();
        var index = -1;
        for (var tank : fluids.container().tanks()) {
            index++;
            if (tank.isEmpty()) continue;
            result.put(index, new Detail<>(new FluidBasicDetail(DetailHelpers.getId(BuiltInRegistries.FLUID, tank.fluid()), tank.amount())));
        }
        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public List<TankInfo> getTanks(StorageWrapper fluids) {
        var result = new ArrayList<TankInfo>();
        for (var view : fluids.storage()) {
            var empty = view.isResourceBlank() || view.getAmount() <= 0;
            result.add(new TankInfo(
                empty ? null : DetailHelpers.getId(BuiltInRegistries.FLUID, view.getResource().getFluid()),
                empty ? 0 : view.getAmount() / DROPLETS_PER_MB, view.getCapacity() / DROPLETS_PER_MB
            ));
        }
        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public long getCapacity(StorageWrapper fluids) {
        return fluids.container().capacity();
    }

    @Override
    @ScriptFunction(mainThread = true)
    public FluidLimits getFluidLimits(StorageWrapper fluids, Optional<String> fluidName) throws ScriptException {
        var container = fluids.container();
        Fluid fluid = fluidName.isPresent() ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID) : null;
        if (fluid == null) {
            fluid = container.tanks().stream().filter(x -> !x.isEmpty()).map(FluidContainer.Amount::fluid).findFirst().orElse(null);
        }

        var storage = fluids.storage();
        if (fluid == null) return new FluidLimits(null, storage.supportsInsertion(), storage.supportsExtraction(), 0, 0);
        return new FluidLimits(
            DetailHelpers.getId(BuiltInRegistries.FLUID, fluid), storage.supportsInsertion(), storage.supportsExtraction(),
            container.insert(fluid, Integer.MAX_VALUE, true), container.extract(fluid, Integer.MAX_VALUE, true).amount()
        );
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushFluid(
        StorageWrapper from, IComputerAccess computer, String toName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        return move(from, find(computer, toName), limit, fluidName);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullFluid(
        StorageWrapper to, IComputerAccess computer, String fromName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        return move(find(computer, fromName), to, limit, fluidName);
    }

    private static int move(StorageWrapper from, StorageWrapper to, Optional<Integer> limit, Optional<String> fluidName) throws ScriptException {
        var fluid = fluidName.isPresent() ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID) : null;
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");
        return (int) FluidContainer.move(from.container(), to.container(), fluid, actualLimit).amount();
    }

    private static StorageWrapper find(IComputerAccess computer, String name) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");

        var storage = extractHandler(location);
        if (storage == null) throw new ScriptException("Target '" + name + "' is not a tank");
        return storage;
    }

    @SuppressWarnings("NullAway") // The sideless lookup takes a null direction.
    public static @Nullable StorageWrapper extractContainer(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var storage = FluidStorage.SIDED.find(level, pos, state, blockEntity, null);
        if (storage == null && direction != null) storage = FluidStorage.SIDED.find(level, pos, state, blockEntity, direction);
        return storage == null ? null : new StorageWrapper(storage);
    }

    public static @Nullable StorageWrapper extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) {
            var item = PlatformHelperImpl.equippedItem(equipment);
            var storage = item == null ? null : PlatformHelperImpl.itemFluidStorage(item);
            return storage == null ? null : new StorageWrapper(storage);
        }
        var target = peripheral.getTarget();
        if (target instanceof StorageWrapper wrapper) return wrapper;

        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;
        if (!(target instanceof BlockEntity blockEntity) || blockEntity.isRemoved()) return null;

        var level = blockEntity.getLevel();
        if (level == null) return null;
        return extractContainer(level, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
    }
}
