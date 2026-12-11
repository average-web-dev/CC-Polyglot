// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.shared.details.DetailHelpers;
import dev.averagewebdev.ccpolyglot.shared.details.FluidBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractFluidMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * The {@code fluid_storage} methods of an equipped item ({@link EquippedItem}), on any carrier.
 */
public final class EquipmentFluidMethods extends AbstractFluidMethods<EquippedItem> {
    @Override
    @ScriptFunction(mainThread = true)
    public Map<@Index Integer, Detail<FluidBasicDetail>> tanks(EquippedItem fluids) throws ScriptException {
        Map<Integer, Detail<FluidBasicDetail>> result = new LinkedHashMap<>();
        var index = -1;
        for (var tank : fluids.fluids().tanks()) {
            index++;
            if (!tank.isEmpty()) result.put(index, new Detail<>(new FluidBasicDetail(name(tank.fluid()), tank.amount())));
        }
        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public List<TankInfo> getTanks(EquippedItem fluids) throws ScriptException {
        var container = fluids.fluids();
        var tanks = container.tanks();
        var capacities = container.tankCapacities();
        var result = new ArrayList<TankInfo>(tanks.size());
        for (var i = 0; i < tanks.size(); i++) {
            var tank = tanks.get(i);
            result.add(new TankInfo(
                tank.isEmpty() ? null : name(tank.fluid()), tank.isEmpty() ? 0 : tank.amount(),
                i < capacities.size() ? capacities.get(i) : 0
            ));
        }
        return result;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public long getCapacity(EquippedItem fluids) throws ScriptException {
        return fluids.fluids().capacity();
    }

    @Override
    @ScriptFunction(mainThread = true)
    public FluidLimits getFluidLimits(EquippedItem fluids, Optional<String> fluidName) throws ScriptException {
        var container = fluids.fluids();
        var fluid = fluid(fluidName);
        if (fluid == null) {
            fluid = container.tanks().stream().filter(x -> !x.isEmpty()).map(FluidContainer.Amount::fluid).findFirst().orElse(null);
        }
        if (fluid == null) {
            return new FluidLimits(null, container.supportsInsertion(), container.supportsExtraction(), 0, 0);
        }

        return new FluidLimits(
            name(fluid), container.supportsInsertion(), container.supportsExtraction(),
            container.insert(fluid, Integer.MAX_VALUE, true), container.extract(fluid, Integer.MAX_VALUE, true).amount()
        );
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushFluid(
        EquippedItem from, IComputerAccess computer, String toName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        var fluids = from.fluids();
        return move(fluids, find(computer, toName, from, fluids), limit, fluidName);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullFluid(
        EquippedItem to, IComputerAccess computer, String fromName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException {
        var fluids = to.fluids();
        return move(find(computer, fromName, to, fluids), fluids, limit, fluidName);
    }

    private static int move(FluidContainer from, FluidContainer to, Optional<Integer> limit, Optional<String> fluidName) throws ScriptException {
        var fluid = fluid(fluidName);
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");
        return (int) FluidContainer.move(from, to, fluid, actualLimit).amount();
    }

    /** The other end of a move: the item's own container if it names the item itself (see {@link EquippedItem#isDevice}). */
    private static FluidContainer find(IComputerAccess computer, String name, EquippedItem self, FluidContainer own) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");
        if (self.isDevice(location)) return own;

        var container = PlatformHelper.get().getFluidContainer(location);
        if (container == null) throw new ScriptException("Target '" + name + "' is not a tank");
        return container;
    }

    private static @Nullable Fluid fluid(Optional<String> fluidName) throws ScriptException {
        return fluidName.isPresent() ? getRegistryEntry(fluidName.get(), "fluid", BuiltInRegistries.FLUID) : null;
    }

    private static String name(Fluid fluid) {
        return DetailHelpers.getId(BuiltInRegistries.FLUID, fluid);
    }
}
