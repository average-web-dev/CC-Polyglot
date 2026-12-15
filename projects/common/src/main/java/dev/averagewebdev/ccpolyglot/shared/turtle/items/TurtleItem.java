// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.annotations.FabricOverride;
import dev.averagewebdev.ccpolyglot.annotations.ForgeOverride;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.HandNames;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
        if (!hasHands(stack)) return Component.translatable(baseString);
        return Component.translatable(baseString + ".upgraded", HandNames.adjective(getHand(stack, TurtleSide.LEFT), getHand(stack, TurtleSide.RIGHT)));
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
     * A turtle item with an upgrade in its first free upgrade slot, as crafting puts it there.
     *
     * @param stack      The turtle item.
     * @param registries The registries with the upgrade definitions.
     * @param upgrade    The upgrade's item.
     * @return A copy of one turtle with the upgrade, or an empty stack when the item is no upgrade for turtles, no
     * upgrade slot is free, or its modules would lose their slots.
     */
    public static ItemStack withUpgrade(ItemStack stack, HolderLookup.Provider registries, ItemStack upgrade) {
        if (!(stack.getItem() instanceof TurtleItem turtle)) return ItemStack.EMPTY;
        if (UpgradeDefinition.find(registries, upgrade, CarrierKind.TURTLE) == null) return ItemStack.EMPTY;

        var items = NonNullList.withSize(UpgradeSlots.MAX_SLOTS, ItemStack.EMPTY);
        stack.getOrDefault(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.EMPTY).copyInto(items);
        for (var slot = 0; slot < UpgradeSlots.count(turtle.getTier()); slot++) {
            if (!items.get(slot).isEmpty()) continue;
            items.set(slot, upgrade.copyWithCount(1));
            var last = items.size();
            while (last > 0 && items.get(last - 1).isEmpty()) last--;

            var result = stack.copyWithCount(1);
            result.set(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.fromItems(items.subList(0, last)));
            var moduleSlots = turtle.getAttributes(result, registries).getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get());
            var modules = result.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY).modules();
            return modules.stream().allMatch(x -> x.slot() < moduleSlots) ? result : ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }

    /**
     * A turtle item with an item in its first empty hand, the left one first, as crafting puts it there.
     *
     * @param stack The turtle item.
     * @param item  The item.
     * @return A copy of one turtle with one of the item in a hand, or an empty stack when the turtle has no hands,
     * both hold something or a hand cannot hold the item.
     */
    public static ItemStack withHand(ItemStack stack, ItemStack item) {
        if (!(stack.getItem() instanceof TurtleItem) || !hasHands(stack) || !TurtleHands.canHold(item)) return ItemStack.EMPTY;

        var hands = NonNullList.withSize(2, ItemStack.EMPTY);
        stack.getOrDefault(ModRegistry.DataComponents.TURTLE_HANDS.get(), ItemContainerContents.EMPTY).copyInto(hands);
        for (var hand = 0; hand < hands.size(); hand++) {
            if (!hands.get(hand).isEmpty()) continue;
            hands.set(hand, item.copyWithCount(1));
            var result = stack.copyWithCount(1);
            result.set(ModRegistry.DataComponents.TURTLE_HANDS.get(), ItemContainerContents.fromItems(hands));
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
            return CarrierAttributeValues.base(CarrierKind.TURTLE, getTier());
        }
        return UpgradeSlots.values(registries, CarrierKind.TURTLE, getTier(), upgrades.stream().toList());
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

    /**
     * The tier of the turtles this item places.
     *
     * @return Their tier.
     */
    public CarrierTier getTier() {
        return CarrierTier.of(getFamily());
    }

    @ForgeOverride
    public String getCreatorModId(ItemStack stack) {
        // The mod of the first item in a hand that is neither vanilla's nor ours, starting from the left.
        for (var hand : TurtleSide.values()) {
            var mod = BuiltInRegistries.ITEM.getKey(getHand(stack, hand).getItem()).getNamespace();
            if (!mod.equals(ResourceLocation.DEFAULT_NAMESPACE) && !mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }
        return CCPolyglotAPI.MOD_ID;
    }

    @FabricOverride
    public String getCreatorNamespace(ItemStack stack) {
        return getCreatorModId(stack);
    }

    /**
     * The item in one of a turtle item's hands.
     *
     * @param stack The turtle item.
     * @param hand  The hand.
     * @return A copy of its item, or an empty stack.
     */
    public static ItemStack getHand(ItemStack stack, TurtleSide hand) {
        var items = NonNullList.withSize(2, ItemStack.EMPTY);
        stack.getOrDefault(ModRegistry.DataComponents.TURTLE_HANDS.get(), ItemContainerContents.EMPTY).copyInto(items);
        return items.get(hand == TurtleSide.LEFT ? 0 : 1);
    }

    /**
     * Whether a turtle item has hands: the mechanical hand among its upgrades.
     *
     * @param stack The turtle item.
     * @return Whether it has hands.
     */
    public static boolean hasHands(ItemStack stack) {
        return stack.getOrDefault(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.EMPTY)
            .nonEmptyStream().anyMatch(x -> x.is(ModRegistry.Items.MECHANICAL_HAND.get()));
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
