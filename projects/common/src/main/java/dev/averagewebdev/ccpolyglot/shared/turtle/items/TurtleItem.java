// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import dev.averagewebdev.ccpolyglot.annotations.FabricOverride;
import dev.averagewebdev.ccpolyglot.annotations.ForgeOverride;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleUpgradeSlots;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TurtleItem extends BlockItem {
    public TurtleItem(TurtleBlock block, Properties settings) {
        super(block, settings);
    }

    @Override
    public Component getName(ItemStack stack) {
        var baseString = getDescriptionId(stack);
        var left = getUpgradeWithData(stack, TurtleSide.LEFT);
        var right = getUpgradeWithData(stack, TurtleSide.RIGHT);
        if (left != null && right != null) {
            return Component.translatable(baseString + ".upgraded_twice", adjective(right), adjective(left));
        } else if (left != null) {
            return Component.translatable(baseString + ".upgraded", adjective(left));
        } else if (right != null) {
            return Component.translatable(baseString + ".upgraded", adjective(right));
        } else {
            return Component.translatable(baseString);
        }
    }

    /** The translation key of the energy line in a turtle's tooltip. */
    public static final String ENERGY_TOOLTIP = "item.cc_polyglot.turtle.energy";

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        var stores = energyStores(stack, getAttributes(stack, context.registries()));
        if (stack.has(ModRegistry.DataComponents.FUEL.get()) || stores.size() > 1) {
            // The turtle's own energy with its batteries' (#133), as the placed turtle shows it.
            var energy = EnergyPool.clamp(EnergyPool.stored(stores));
            var capacity = EnergyPool.clamp(EnergyPool.capacity(stores));
            tooltip.add(Component.translatable(ENERGY_TOOLTIP, energy, capacity).withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * The energy of a turtle item as stores (#133): its own, then its batteries (modules with energy, in slot order). A charger shares energy over them by capacity ({@link EnergyPool}); the turtle's own store takes and
     * gives at most the placed turtle's rate per call, a battery that shows no rate as well. Changes are written into
     * the stack. Not for use inside a transaction (Fabric): reading is.
     *
     * @param stack The turtle item, a stack of one.
     * @return The stores, its own first.
     */
    public List<EnergyPool.Store> energyStores(ItemStack stack) {
        return energyStores(stack, getAttributes(stack));
    }

    private List<EnergyPool.Store> energyStores(ItemStack stack, CarrierAttributeValues attributes) {
        var stores = new ArrayList<EnergyPool.Store>(3);
        stores.add(ownEnergyStore(stack, attributes));
        var chargeRate = attributes.getInt(ModRegistry.CarrierAttributes.CHARGE_RATE.get());
        var dischargeRate = attributes.getInt(ModRegistry.CarrierAttributes.DISCHARGE_RATE.get());
        for (var entry : stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY).modules()) {
            var slot = entry.slot();
            var battery = getBattery(stack, slot);
            if (battery.isEmpty()) continue;
            var reference = new PlatformHelper.ItemReference() {
                private ItemStack item = battery;

                @Override
                public ItemStack get() {
                    return item;
                }

                @Override
                public void set(ItemStack item) {
                    this.item = item;
                    setBattery(stack, slot, item);
                }
            };
            var energy = PlatformHelper.get().getEnergyStorage(reference);
            if (energy != null) stores.add(EnergyPool.capped(EnergyPool.of(energy), chargeRate, dischargeRate));
        }
        return stores;
    }

    /**
     * The turtle item's own energy as a store: at most the placed turtle's rate per call.
     *
     * @param stack The turtle item, changed in place.
     * @return The store.
     */
    public EnergyPool.Store ownEnergyStore(ItemStack stack) {
        return ownEnergyStore(stack, getAttributes(stack));
    }

    private EnergyPool.Store ownEnergyStore(ItemStack stack, CarrierAttributeValues attributes) {
        var capacity = attributes.getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get());
        var chargeRate = attributes.getInt(ModRegistry.CarrierAttributes.CHARGE_RATE.get());
        var dischargeRate = attributes.getInt(ModRegistry.CarrierAttributes.DISCHARGE_RATE.get());
        return new EnergyPool.Store() {
            private int own() {
                return Math.min(stack.getOrDefault(ModRegistry.DataComponents.FUEL.get(), 0), capacity);
            }

            @Override
            public long stored() {
                return own();
            }

            @Override
            public long capacity() {
                return capacity;
            }

            @Override
            public long receive(long amount, boolean simulate) {
                var stored = own();
                var accepted = Math.max(0, Math.min(Math.min(amount, chargeRate), capacity - stored));
                if (!simulate && accepted > 0) setEnergy(stack, stored + (int) accepted);
                return accepted;
            }

            @Override
            public long extract(long amount, boolean simulate) {
                var stored = own();
                var given = Math.max(0, Math.min(Math.min(amount, dischargeRate), stored));
                if (!simulate && given > 0) setEnergy(stack, stored - (int) given);
                return given;
            }
        };
    }

    /**
     * The module in a slot of a turtle item, if it holds items, fluids or energy ({@code cc_polyglot:equipment}): it may
     * be a battery.
     *
     * @param stack The turtle item.
     * @param slot  The module slot.
     * @return A copy of the module's item, or empty.
     */
    public static ItemStack getBattery(ItemStack stack, int slot) {
        var module = getModule(stack, slot);
        if (module == null || !(module.upgrade() instanceof TurtleEquipment)) return ItemStack.EMPTY;
        return module.getUpgradeItem().copy();
    }

    /**
     * Replace the item of a module ({@code cc_polyglot:equipment}) in a slot of a turtle item.
     *
     * @param stack The turtle item, changed in place.
     * @param slot  The module slot.
     * @param item  The module's new item.
     */
    public static void setBattery(ItemStack stack, int slot, ItemStack item) {
        var contents = stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY);
        var entries = new ArrayList<TurtleModuleContents.Entry>(contents.modules().size());
        for (var entry : contents.modules()) {
            var module = entry.module();
            entries.add(entry.slot() == slot
                ? new TurtleModuleContents.Entry(slot, UpgradeData.of(module.holder(), item.copy(), module.data()))
                : entry);
        }
        stack.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), new TurtleModuleContents(entries));
    }

    /**
     * A turtle item with a module in its first free module slot, as crafting puts it there.
     *
     * @param stack      The turtle item.
     * @param registries The registries with the upgrade definitions, which give the module slots.
     * @param module     The module.
     * @return A copy of one turtle with the module, or an empty stack when no module slot is free.
     */
    public static ItemStack withModule(ItemStack stack, HolderLookup.Provider registries, UpgradeData<ITurtleUpgrade> module) {
        if (!(stack.getItem() instanceof TurtleItem turtle)) return ItemStack.EMPTY;
        var size = Math.min(TurtleModules.MAX_SLOTS, turtle.getAttributes(stack, registries).getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get()));
        var contents = stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY);
        var used = new boolean[TurtleModules.MAX_SLOTS];
        for (var entry : contents.modules()) used[entry.slot()] = true;

        for (var slot = 0; slot < size; slot++) {
            if (used[slot]) continue;
            var entries = new ArrayList<>(contents.modules());
            entries.add(new TurtleModuleContents.Entry(slot, module));
            entries.sort(Comparator.comparingInt(TurtleModuleContents.Entry::slot));
            var result = stack.copyWithCount(1);
            result.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), new TurtleModuleContents(entries));
            return result;
        }
        return ItemStack.EMPTY;
    }

    /**
     * The module in a slot of a turtle item.
     *
     * @param stack The turtle item.
     * @param slot  The module slot.
     * @return The module, or {@code null}.
     */
    public static @Nullable UpgradeData<ITurtleUpgrade> getModule(ItemStack stack, int slot) {
        for (var entry : stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY).modules()) {
            if (entry.slot() == slot) return entry.module();
        }
        return null;
    }

    /**
     * The attribute values of a turtle item: its tier's, changed by the upgrades it carries (#97).
     *
     * @param stack The turtle item.
     * @return Its values.
     */
    public CarrierAttributeValues getAttributes(ItemStack stack) {
        return getAttributes(stack, null);
    }

    /**
     * The attribute values of a turtle item, looking its upgrades up in the given registries: the server's when
     * none are given; without both, the tier's values.
     *
     * @param stack      The turtle item.
     * @param registries The registries with the upgrade definitions, if known.
     * @return Its values.
     */
    public CarrierAttributeValues getAttributes(ItemStack stack, HolderLookup.@Nullable Provider registries) {
        var upgrades = stack.getOrDefault(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.EMPTY);
        if (registries == null) {
            var server = CommonHooks.getServer();
            if (server != null) registries = server.registryAccess();
        }
        if (upgrades.equals(ItemContainerContents.EMPTY) || registries == null) {
            return CarrierAttributeValues.base(CarrierKind.TURTLE, getFamily());
        }
        return TurtleUpgradeSlots.values(registries, getFamily(), upgrades.stream().toList());
    }

    /**
     * The energy a turtle item holds at most, with its upgrades.
     *
     * @param stack The turtle item.
     * @return Its capacity in FE.
     */
    public int getEnergyCapacity(ItemStack stack) {
        return getAttributes(stack).getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get());
    }

    /**
     * The energy a turtle item holds, at most its capacity (an item from before a lower capacity may say more).
     *
     * @param stack The turtle item.
     * @return Its energy in FE.
     */
    public int getEnergy(ItemStack stack) {
        return Math.min(stack.getOrDefault(ModRegistry.DataComponents.FUEL.get(), 0), getEnergyCapacity(stack));
    }

    /**
     * Set the energy a turtle item holds, which the turtle has once placed.
     *
     * @param stack  The turtle item.
     * @param energy Its energy in FE.
     */
    public static void setEnergy(ItemStack stack, int energy) {
        stack.set(ModRegistry.DataComponents.FUEL.get(), energy);
    }

    /**
     * How much energy a turtle item's own store takes in a tick: as much as the placed turtle's.
     *
     * @param stack The turtle item.
     * @return The rate in FE/t.
     */
    public int getMaxChargeRate(ItemStack stack) {
        return getAttributes(stack).getInt(ModRegistry.CarrierAttributes.CHARGE_RATE.get());
    }

    /**
     * How much energy a turtle item's own store gives out in a tick: as much as the placed turtle's.
     *
     * @param stack The turtle item.
     * @return The rate in FE/t.
     */
    public int getMaxDischargeRate(ItemStack stack) {
        return getAttributes(stack).getInt(ModRegistry.CarrierAttributes.DISCHARGE_RATE.get());
    }

    /**
     * The kind of turtle this item places.
     *
     * @return Its family.
     */
    public ComputerFamily getFamily() {
        return getBlock() == ModRegistry.Blocks.TURTLE_ADVANCED.get() ? ComputerFamily.ADVANCED : ComputerFamily.NORMAL;
    }

    private static Component adjective(UpgradeData<ITurtleUpgrade> upgrade) {
        return upgrade.upgrade().getAdjective(upgrade.getUpgradeItem());
    }

    @ForgeOverride
    public String getCreatorModId(ItemStack stack) {
        // Determine our "creator mod" from the upgrades. We attempt to find the first non-vanilla/non-CC
        // upgrade (starting from the left).

        var left = getUpgradeWithData(stack, TurtleSide.LEFT);
        if (left != null) {
            var mod = TurtleUpgrades.instance().getOwner(left.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        var right = getUpgradeWithData(stack, TurtleSide.RIGHT);
        if (right != null) {
            var mod = TurtleUpgrades.instance().getOwner(right.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        return CCPolyglotAPI.MOD_ID;
    }

    @FabricOverride
    public String getCreatorNamespace(ItemStack stack) {
        return getCreatorModId(stack);
    }

    public static @Nullable ITurtleUpgrade getUpgrade(ItemStack stack, TurtleSide side) {
        var upgrade = getUpgradeWithData(stack, side);
        return upgrade == null ? null : upgrade.upgrade();
    }

    public static @Nullable UpgradeData<ITurtleUpgrade> getUpgradeWithData(ItemStack stack, TurtleSide side) {
        return stack.get(side == TurtleSide.LEFT ? ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get() : ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get());
    }

    public static @Nullable TurtleOverlay getOverlay(ItemStack stack) {
        var overlay = stack.get(ModRegistry.DataComponents.OVERLAY.get());
        return overlay == null ? null : overlay.value();
    }

    public static final CauldronInteraction CAULDRON_INTERACTION = (blockState, level, pos, player, hand, stack) -> {
        if (!stack.has(DataComponents.DYED_COLOR)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            stack.remove(DataComponents.DYED_COLOR);
            LayeredCauldronBlock.lowerFillLevel(blockState, level, pos);
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    };
}
