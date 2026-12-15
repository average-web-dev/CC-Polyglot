// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The upgrade slots of a carrier (#97): items whose {@linkplain UpgradeDefinition definitions} change its attributes
 * and may run a hook. Changed only from outside the carrier (a player, a neighbour, crafting).
 */
public abstract class UpgradeSlots implements UpgradeCarrier {
    /** The most upgrade slots any tier has. */
    public static final int MAX_SLOTS = 8;

    private final NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
    private @Nullable CarrierAttributeValues values;
    private boolean attached;

    /**
     * The upgrade slots a tier has: 1 / 4 (netherite's 8 come with #97 P3).
     *
     * @param family The tier.
     * @return The number of slots.
     */
    public static int count(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? 4 : 1;
    }

    /**
     * The attribute values of a carrier with these upgrades, also for one that is an item.
     *
     * @param registries The registries, with the upgrade definitions.
     * @param kind       The kind of carrier.
     * @param family     Its tier.
     * @param upgrades   The items in its upgrade slots.
     * @return Its values.
     */
    public static CarrierAttributeValues values(HolderLookup.Provider registries, CarrierKind kind, ComputerFamily family, Iterable<ItemStack> upgrades) {
        var modifiers = new ArrayList<UpgradeModifier>();
        var slot = 0;
        for (var item : upgrades) {
            if (slot++ >= count(family)) break;
            var definition = UpgradeDefinition.find(registries, item, kind);
            if (definition != null) modifiers.addAll(definition.modifiers());
        }
        return new CarrierAttributeValues(kind, family, modifiers);
    }

    /**
     * The carrier's tier.
     *
     * @return Its tier.
     */
    protected abstract ComputerFamily family();

    /**
     * The module slots in use: the highest filled one plus one.
     *
     * @return The number of module slots that must stay.
     */
    protected abstract int usedModuleSlots();

    /** The items in the slots changed. */
    protected abstract void changed();

    private HolderLookup.Provider registries() {
        return level().registryAccess();
    }

    public int size() {
        return count(family());
    }

    public ItemStack get(int slot) {
        return slot >= 0 && slot < MAX_SLOTS ? items.get(slot) : ItemStack.EMPTY;
    }

    /**
     * Whether an upgrade with this hook is fitted, in a slot the tier has.
     *
     * @param hook The hook.
     * @return Whether it is.
     */
    public boolean hasHook(UpgradeHook hook) {
        for (var slot = 0; slot < size(); slot++) {
            if (hookOf(items.get(slot)) == hook) return true;
        }
        return false;
    }

    /**
     * Whether an item may go into an upgrade slot: an upgrade for this kind of carrier, one at a time.
     *
     * @param stack The item.
     * @return Whether it may.
     */
    public boolean accepts(ItemStack stack) {
        return stack.isEmpty() || (stack.getCount() == 1 && UpgradeDefinition.find(registries(), stack, kind()) != null);
    }

    /**
     * Put an item into an upgrade slot, or empty it.
     *
     * @param slot  The slot.
     * @param stack The upgrade, or an empty stack.
     * @return Whether it was put there: not for a slot the tier lacks, an item that is no upgrade for this carrier, or a
     * change that would leave something the carrier holds without its place ({@link #keepsContents}).
     */
    public boolean set(int slot, ItemStack stack) {
        if (slot < 0 || slot >= size() || !accepts(stack) || !keepsContents(slot, stack)) return false;

        var old = items.get(slot);
        items.set(slot, stack.copy());
        values = null;
        // Hooks see the slots as they are now: a removed upgrade is gone when it is told.
        if (attached) {
            hook(slot, old, false);
            hook(slot, stack, true);
        }
        changed();
        return true;
    }

    /**
     * Whether the carrier would keep what it holds with this item in an upgrade slot: a slot for each of its modules,
     * and whatever else {@link #keepsOthers} asks for.
     *
     * @param slot  The upgrade slot.
     * @param stack The new item, or an empty stack.
     * @return Whether nothing would lose its place.
     */
    public boolean keepsContents(int slot, ItemStack stack) {
        var changed = new ArrayList<>(items);
        changed.set(slot, stack);
        if (!keepsOthers(changed)) return false;

        var used = usedModuleSlots();
        if (used == 0) return true;
        var slots = values(registries(), kind(), family(), changed).getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get());
        return slots >= used;
    }

    /**
     * Whether the carrier keeps what it holds besides its modules with these upgrades.
     *
     * @param upgrades The items the upgrade slots would hold.
     * @return Whether nothing would lose its place.
     */
    protected boolean keepsOthers(List<ItemStack> upgrades) {
        return true;
    }

    /**
     * The items in the slots, as the carrier's item keeps them.
     *
     * @return The contents.
     */
    public ItemContainerContents contents() {
        var last = MAX_SLOTS;
        while (last > 0 && items.get(last - 1).isEmpty()) last--;
        return ItemContainerContents.fromItems(items.subList(0, last));
    }

    /**
     * Replace the items in the slots, when the carrier is loaded, placed or crafted. Hooks are told on the next tick.
     *
     * @param contents The items.
     */
    public void load(ItemContainerContents contents) {
        unload();
        for (var slot = 0; slot < MAX_SLOTS; slot++) items.set(slot, ItemStack.EMPTY);
        contents.copyInto(items);
        values = null;
    }

    /** Called every server tick: tell hooks the carrier is loaded, then update them. */
    public void tick() {
        if (!attached) {
            attached = true;
            for (var slot = 0; slot < MAX_SLOTS; slot++) hook(slot, items.get(slot), true);
        }

        for (var slot = 0; slot < size(); slot++) {
            var item = items.get(slot);
            var hook = hookOf(item);
            if (hook != null) hook.update(this, slot, item);
        }
    }

    /** The carrier is unloaded or removed: tell the hooks. */
    public void unload() {
        if (!attached) return;
        for (var slot = 0; slot < MAX_SLOTS; slot++) hook(slot, items.get(slot), false);
        attached = false;
    }

    private void hook(int slot, ItemStack item, boolean attach) {
        if (slot >= size()) return;
        var hook = hookOf(item);
        if (hook == null) return;
        if (attach) {
            hook.attached(this, slot, item);
        } else {
            hook.detached(this, slot, item);
        }
    }

    /**
     * The hook of an upgrade.
     *
     * @param item The upgrade's item.
     * @return Its hook, if it is an upgrade for this carrier with one.
     */
    protected @Nullable UpgradeHook hookOf(ItemStack item) {
        if (item.isEmpty()) return null;
        var definition = UpgradeDefinition.find(registries(), item, kind());
        return definition == null ? null : definition.hook().map(x -> x.value()).orElse(null);
    }

    @Override
    public CarrierAttributeValues attributes() {
        var values = this.values;
        if (values == null) values = this.values = values(registries(), kind(), family(), items);
        return values;
    }
}
