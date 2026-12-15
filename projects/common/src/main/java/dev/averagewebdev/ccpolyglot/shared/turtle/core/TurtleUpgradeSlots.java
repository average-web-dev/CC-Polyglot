// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeCarrier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;

/**
 * A turtle's upgrade slots (#97): items whose {@linkplain UpgradeDefinition definitions} change the turtle's attributes
 * and may run a hook. Changed only from outside the turtle; how a player reaches them comes with #97 P2a.
 */
public final class TurtleUpgradeSlots implements UpgradeCarrier {
    /** The most upgrade slots any tier has. */
    public static final int MAX_SLOTS = 8;

    private final TurtleBrain brain;
    private final NonNullList<ItemStack> items = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
    private @Nullable CarrierAttributeValues values;
    private boolean attached;

    TurtleUpgradeSlots(TurtleBrain brain) {
        this.brain = brain;
    }

    /**
     * The upgrade slots a tier has.
     *
     * @param family The tier.
     * @return The number of slots.
     */
    public static int count(ComputerFamily family) {
        return family == ComputerFamily.ADVANCED ? 4 : 1;
    }

    /**
     * The attribute values of a turtle with these upgrades, also for a turtle that is an item.
     *
     * @param registries The registries, with the upgrade definitions.
     * @param family     The turtle's tier.
     * @param upgrades   The items in its upgrade slots.
     * @return Its values.
     */
    public static CarrierAttributeValues values(HolderLookup.Provider registries, ComputerFamily family, Iterable<ItemStack> upgrades) {
        var modifiers = new ArrayList<UpgradeModifier>();
        var slot = 0;
        for (var item : upgrades) {
            if (slot++ >= count(family)) break;
            var definition = UpgradeDefinition.find(registries, item, CarrierKind.TURTLE);
            if (definition != null) modifiers.addAll(definition.modifiers());
        }
        return new CarrierAttributeValues(CarrierKind.TURTLE, family, modifiers);
    }

    public int size() {
        return count(brain.getFamily());
    }

    public ItemStack get(int slot) {
        return slot >= 0 && slot < MAX_SLOTS ? items.get(slot) : ItemStack.EMPTY;
    }

    /**
     * Whether an item may go into an upgrade slot: an upgrade for turtles, one at a time.
     *
     * @param stack The item.
     * @return Whether it may.
     */
    public boolean accepts(ItemStack stack) {
        return stack.isEmpty() || (stack.getCount() == 1 && UpgradeDefinition.find(brain.getLevel().registryAccess(), stack, CarrierKind.TURTLE) != null);
    }

    /**
     * Put an item into an upgrade slot, or empty it.
     *
     * @param slot  The slot.
     * @param stack The upgrade, or an empty stack.
     * @return Whether it was put there: not for a slot the tier lacks, an item that is no turtle upgrade, or a change
     * that would take module slots in use or hands holding items away ({@link #keepsContents}).
     */
    public boolean set(int slot, ItemStack stack) {
        if (slot < 0 || slot >= size() || !accepts(stack) || !keepsContents(slot, stack)) return false;

        var old = items.get(slot);
        if (attached) hook(slot, old, false);
        items.set(slot, stack.copy());
        values = null;
        if (attached) hook(slot, stack, true);
        brain.upgradeSlotsChanged();
        return true;
    }

    /**
     * Whether the turtle would keep what its slots hold with this item in an upgrade slot: a slot for each of its
     * modules, and its hands while they hold items.
     *
     * @param slot  The upgrade slot.
     * @param stack The new item, or an empty stack.
     * @return Whether nothing would lose its place.
     */
    public boolean keepsContents(int slot, ItemStack stack) {
        var changed = new ArrayList<>(items);
        changed.set(slot, stack);

        if (!brain.getHands().isEmpty() && changed.stream().noneMatch(x -> hookOf(x) == ModRegistry.UpgradeHooks.HANDS.get())) return false;

        var used = brain.getModules().usedSlots();
        if (used == 0) return true;
        var slots = values(brain.getLevel().registryAccess(), brain.getFamily(), changed).getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get());
        return slots >= used;
    }

    /**
     * Whether one of the upgrades runs a hook.
     *
     * @param hook The hook.
     * @return Whether an upgrade in a slot the turtle has runs it.
     */
    public boolean hasHook(UpgradeHook hook) {
        for (var slot = 0; slot < size(); slot++) {
            if (hookOf(items.get(slot)) == hook) return true;
        }
        return false;
    }

    /**
     * The items in the slots, as the turtle item keeps them.
     *
     * @return The contents.
     */
    public ItemContainerContents contents() {
        var last = MAX_SLOTS;
        while (last > 0 && items.get(last - 1).isEmpty()) last--;
        return ItemContainerContents.fromItems(items.subList(0, last));
    }

    /**
     * Replace the items in the slots, when the turtle is loaded or placed. Hooks are told on the next tick.
     *
     * @param contents The items.
     */
    public void load(ItemContainerContents contents) {
        if (attached) {
            for (var slot = 0; slot < MAX_SLOTS; slot++) hook(slot, items.get(slot), false);
            attached = false;
        }
        for (var slot = 0; slot < MAX_SLOTS; slot++) items.set(slot, ItemStack.EMPTY);
        contents.copyInto(items);
        values = null;
    }

    /** Called every server tick: tell hooks the turtle is loaded, then update them. */
    void tick() {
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

    /** The turtle is unloaded or removed: tell the hooks. */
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

    private @Nullable UpgradeHook hookOf(ItemStack item) {
        if (item.isEmpty()) return null;
        var definition = UpgradeDefinition.find(brain.getLevel().registryAccess(), item, CarrierKind.TURTLE);
        return definition == null ? null : definition.hook().map(x -> x.value()).orElse(null);
    }

    @Override
    public CarrierKind kind() {
        return CarrierKind.TURTLE;
    }

    @Override
    public Level level() {
        return brain.getLevel();
    }

    @Override
    public BlockPos position() {
        return brain.getPosition();
    }

    @Override
    public CarrierAttributeValues attributes() {
        var values = this.values;
        if (values == null) {
            values = this.values = values(brain.getLevel().registryAccess(), brain.getFamily(), items);
        }
        return values;
    }

    @Override
    public ITurtleAccess turtle() {
        return brain;
    }
}
