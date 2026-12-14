// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import dev.averagewebdev.ccpolyglot.core.methods.PeripheralMethod;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MilkBucketItem;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * An item equipped on a turtle or pocket computer, as a device that is addressed and behaves like its placed
 * counterpart: its primary type is that of the placed block ({@link #typeOf(ItemStack)}). It also has the type of its carrier ({@link EquipmentCarrier#deviceType()},
 * {@code turtle_equipment}) and of each thing the item holds, with that type's methods: {@code inventory} (a shulker
 * box), {@code fluid_storage} (a tank), {@code energy_storage} (a battery), plus the carrier's own methods of each
 * (moving between the item and the turtle, pumping and pouring).
 */
public final class EquipmentPeripheral implements IDynamicPeripheral {
    /** The type of an equipped item that holds items. */
    public static final String INVENTORY = "inventory";
    /** The type of an equipped item that holds fluids. */
    public static final String FLUID_STORAGE = "fluid_storage";
    /** The type of an equipped item that holds energy. */
    public static final String ENERGY_STORAGE = "energy_storage";

    private static final Logger LOG = LoggerFactory.getLogger(EquipmentPeripheral.class);

    /** The type of every equipped bucket, empty or filled. */
    public static final String BUCKET = "minecraft:bucket";
    private static final TagKey<Item> BUCKETS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "buckets"));

    private record BoundMethod(Object target, PeripheralMethod method) {
    }

    private final EquippedItem item;
    private final String type;
    private final Set<String> types;
    private final String[] names;
    private final List<BoundMethod> methods;

    private EquipmentPeripheral(EquippedItem item, String type, Set<String> types, List<String> names, List<BoundMethod> methods) {
        this.item = item;
        this.type = type;
        this.types = types;
        this.names = names.toArray(String[]::new);
        this.methods = methods;
    }

    /**
     * Create the device of an equipped item.
     *
     * @param carrier What the item is equipped on.
     * @param handle  The item's upgrade, or {@code null} if nothing is equipped.
     * @param holding Whether to make a device only if the item holds items, fluids or energy (a tool, which is a
     *                device for nothing else).
     * @return The device, or {@code null} if there is none.
     */
    public static @Nullable EquipmentPeripheral create(EquipmentCarrier carrier, @Nullable UpgradeHandle<?> handle, boolean holding) {
        var server = carrier.server();
        if (handle == null || server == null) return null;

        var item = new EquippedItem(carrier, handle);
        String type;
        try {
            type = typeOf(item.reference().get());
        } catch (ScriptException e) {
            return null;
        }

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
        var capabilities = Set.copyOf(types);
        types.add(carrier.deviceType());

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
        for (var extras : carrier.extras(item, capabilities)) supplier.forEachMethod(extras, add);

        return new EquipmentPeripheral(item, type, Set.copyOf(types), names, methods);
    }

    /**
     * The primary type of an equipped item: the type its placed block's device has (the block entity type, so every
     * colour of shulker box is a {@code minecraft:shulker_box}), else the item's id. Every bucket is a
     * {@code minecraft:bucket}: filling or emptying one swaps the item, and the device must keep its type and id.
     *
     * @param stack The item.
     * @return The type.
     */
    static String typeOf(ItemStack stack) {
        if (isBucket(stack)) return BUCKET;
        if (stack.getItem() instanceof BlockItem blockItem) {
            var state = blockItem.getBlock().defaultBlockState();
            for (var type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
                if (type.isValid(state)) return Objects.requireNonNull(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)).toString();
            }
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static boolean isBucket(ItemStack stack) {
        var item = stack.getItem();
        return item instanceof BucketItem || item instanceof MilkBucketItem || stack.is(BUCKETS);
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
        return type;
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
        return item.carrier().target();
    }
}
