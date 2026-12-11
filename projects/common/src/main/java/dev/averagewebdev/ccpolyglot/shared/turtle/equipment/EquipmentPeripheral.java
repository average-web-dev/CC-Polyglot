// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import dev.averagewebdev.ccpolyglot.core.methods.PeripheralMethod;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * An item equipped on a turtle, as a device of type {@code turtle_equipment}. It also has the type of each thing the
 * item holds, with that type's methods: {@code inventory} (a shulker box), {@code fluid_storage} (a tank),
 * {@code energy_storage} (a battery), plus the turtle-only methods of each (moving between the item and the turtle,
 * pumping and pouring).
 */
public final class EquipmentPeripheral implements IDynamicPeripheral {
    /** The type of every equipped item. */
    public static final String TYPE = "turtle_equipment";
    /** The type of an equipped item that holds items. */
    public static final String INVENTORY = "inventory";
    /** The type of an equipped item that holds fluids. */
    public static final String FLUID_STORAGE = "fluid_storage";
    /** The type of an equipped item that holds energy. */
    public static final String ENERGY_STORAGE = "energy_storage";

    private static final Logger LOG = LoggerFactory.getLogger(EquipmentPeripheral.class);

    private record BoundMethod(Object target, PeripheralMethod method) {
    }

    private final EquippedItem item;
    private final Set<String> types;
    private final String[] names;
    private final List<BoundMethod> methods;

    private EquipmentPeripheral(EquippedItem item, Set<String> types, List<String> names, List<BoundMethod> methods) {
        this.item = item;
        this.types = types;
        this.names = names.toArray(String[]::new);
        this.methods = methods;
    }

    /**
     * Create the device of the item equipped on one side of a turtle.
     *
     * @param turtle The turtle.
     * @param side   The side the item is on.
     * @return The device, or {@code null} if nothing is equipped there.
     */
    public static @Nullable EquipmentPeripheral create(ITurtleAccess turtle, TurtleSide side) {
        return create(turtle, side, false);
    }

    /**
     * Create the device of an item equipped for something else (a tool), if it holds items, fluids or energy.
     *
     * @param turtle The turtle.
     * @param side   The side the item is on.
     * @return The device, or {@code null} if nothing is equipped there or the item holds nothing.
     */
    public static @Nullable EquipmentPeripheral createHolding(ITurtleAccess turtle, TurtleSide side) {
        return create(turtle, side, true);
    }

    private static @Nullable EquipmentPeripheral create(ITurtleAccess turtle, TurtleSide side, boolean holding) {
        var handle = turtle.getUpgradeHandle(side);
        var server = turtle.getLevel().getServer();
        if (handle == null || server == null) return null;

        var item = new EquippedItem(turtle, side, handle);
        var types = new HashSet<String>();
        try {
            var platform = PlatformHelper.get();
            if (platform.getContainer(item.reference()) != null) types.add(INVENTORY);
            if (platform.getFluidContainer(item.reference()) != null) types.add(FLUID_STORAGE);
            if (platform.getEnergyStorage(item.reference()) != null) types.add(ENERGY_STORAGE);
        } catch (ScriptException e) {
            return null;
        }
        if (holding && types.isEmpty()) return null;

        var names = new ArrayList<String>();
        var methods = new ArrayList<BoundMethod>();
        MethodSupplier.TargetedConsumer<PeripheralMethod> add = (target, name, method, info) -> {
            if (!target.equals(item) || hasType(info, types)) {
                if (names.contains(name)) {
                    LOG.error("Equipped item {} has two methods called {}", handle.getItem(), name);
                    return;
                }
                names.add(name);
                methods.add(new BoundMethod(target, method));
            }
        };

        var supplier = ServerContext.get(server).peripheralMethods();
        supplier.forEachMethod(item, add);
        if (types.contains(INVENTORY)) supplier.forEachMethod(new EquipmentInventoryExtras(item), add);
        if (types.contains(FLUID_STORAGE)) supplier.forEachMethod(new EquipmentTankExtras(item), add);
        if (types.contains(FLUID_STORAGE)) supplier.forEachMethod(new EquipmentFluidExchange(item), add);
        if (types.contains(ENERGY_STORAGE)) supplier.forEachMethod(new EquipmentEnergyExtras(item), add);

        return new EquipmentPeripheral(item, Set.copyOf(types), names, methods);
    }

    private static boolean hasType(@Nullable NamedMethod<PeripheralMethod> info, Set<String> types) {
        var type = info == null ? null : info.genericType();
        if (type == null) return false;
        for (var additional : type.getAdditionalTypes()) {
            if (types.contains(additional)) return true;
        }
        return false;
    }

    /**
     * The item this device is.
     *
     * @return The equipped item.
     */
    public EquippedItem item() {
        return item;
    }

    /**
     * The items of the equipped item, for another device that moves items to or from it.
     *
     * @return The items, or {@code null} if it holds none or is no longer equipped.
     */
    public @Nullable ItemContainer items() {
        try {
            return types.contains(INVENTORY) ? item.items() : null;
        } catch (ScriptException e) {
            return null;
        }
    }

    /**
     * The fluids of the equipped item, for another device that moves fluids to or from it.
     *
     * @return The fluids, or {@code null} if it holds none or is no longer equipped.
     */
    public @Nullable FluidContainer fluids() {
        try {
            return types.contains(FLUID_STORAGE) ? item.fluids() : null;
        } catch (ScriptException e) {
            return null;
        }
    }

    /**
     * The energy of the equipped item, for another device that moves energy to or from it.
     *
     * @return The energy storage, or {@code null} if it holds none or is no longer equipped.
     */
    public @Nullable EnergyHandle energy() {
        try {
            return types.contains(ENERGY_STORAGE) ? item.energy() : null;
        } catch (ScriptException e) {
            return null;
        }
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public Set<String> getAdditionalTypes() {
        return types;
    }

    @Override
    public String[] getMethodNames() {
        return names;
    }

    @Override
    public MethodResult callMethod(IComputerAccess computer, IContext context, int method, IArguments arguments) throws ScriptException {
        var bound = methods.get(method);
        return bound.method().apply(bound.target(), context, computer, arguments);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof EquipmentPeripheral o && item.handle() == o.item.handle();
    }

    @Override
    public Object getTarget() {
        return item.turtle();
    }
}
