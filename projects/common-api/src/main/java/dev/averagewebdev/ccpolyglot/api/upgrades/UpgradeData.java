// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.upgrades;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * An upgrade (i.e. a {@link ITurtleUpgrade}) and its current upgrade data.
 *
 * @param <T> The type of upgrade, either {@link ITurtleUpgrade} or {@link IPocketUpgrade}.
 */
public final class UpgradeData<T extends UpgradeBase> implements DataComponentGetter {
    private final Holder.Reference<T> upgrade;
    private final DataComponentPatch data;
    private final @Nullable ItemStack stack;

    private UpgradeData(Holder.Reference<T> upgrade, DataComponentPatch data, @Nullable ItemStack stack) {
        if (!upgrade.isBound()) throw new IllegalArgumentException("Holder is not bound");

        this.upgrade = upgrade;
        this.data = data;
        this.stack = stack;

        if (stack != null) {
            if (stack.getCount() != 1) {
                throw new IllegalArgumentException(
                    "Error constructing UpgradeData for " + upgrade.key().identifier() + ": Item " + stack + " must be of size 1."
                );
            }

            if (!upgrade.value().isUpgradeItem(stack)) {
                throw new IllegalArgumentException(
                    "Error constructing UpgradeData for " + upgrade.key().identifier() + ": Item " + stack + " is not suitable for this upgrade."
                );
            }
        }
    }

    /**
     * Create a new {@link UpgradeData} with an item and upgrade data.
     *
     * @param upgrade The current upgrade.
     * @param data    The upgrade's data.
     */
    public UpgradeData(Holder.Reference<T> upgrade, DataComponentPatch data) {
        this(upgrade, data, null);
    }

    /**
     * A utility method to construct a new {@link UpgradeData} instance.
     *
     * @param upgrade The upgrade.
     * @param data    The upgrade's data. This is <strong>not</strong> copied, so should not be modified after use.
     * @param <T>     The type of upgrade.
     * @return The new {@link UpgradeData} instance.
     */
    public static <T extends UpgradeBase> UpgradeData<T> of(Holder.Reference<T> upgrade, DataComponentPatch data) {
        return new UpgradeData<>(upgrade, data);
    }

    /**
     * A utility method to construct a new {@link UpgradeData} instance.
     *
     * @param <T>     The type of upgrade.
     * @param upgrade An upgrade.
     * @param stack   The upgrade's stack. This is <strong>not</strong> copied, so should not be modified after use.
     * @param data    The upgrade's data. This is <strong>not</strong> copied, so should not be modified after use.
     * @return The new {@link UpgradeData} instance.
     */
    public static <T extends UpgradeBase> UpgradeData<T> of(Holder.Reference<T> upgrade, @Unmodifiable ItemStack stack, @Unmodifiable DataComponentPatch data) {
        return new UpgradeData<>(upgrade, data, stack.copy());
    }

    /**
     * Create an {@link UpgradeData} containing the default {@linkplain #data() data} for an upgrade.
     *
     * @param holder The upgrade instance.
     * @param <T>    The type of upgrade.
     * @return The default upgrade data.
     */
    public static <T extends UpgradeBase> UpgradeData<T> ofDefault(Holder.Reference<T> holder) {
        // No stack yet: it is made from the data when first asked for, as item components may not be bound yet (datagen).
        var upgrade = holder.value();
        return of(holder, upgrade.getUpgradeData(upgrade.getCraftingItem()));
    }

    /**
     * Get the current upgrade.
     *
     * @return The current upgrade
     */
    public Holder.Reference<T> holder() {
        return upgrade;
    }

    /**
     * Get the current upgrade.
     *
     * @return The current upgrade.
     */
    public T upgrade() {
        return holder().value();
    }

    /**
     * Get the upgrade data.
     *
     * @return The upgrade data.
     */
    public DataComponentPatch data() {
        return data;
    }

    /**
     * Get the {@linkplain UpgradeBase#getUpgradeItem(DataComponentPatch) upgrade item} for this upgrade.
     * <p>
     * This returns a defensive copy of the item, to prevent accidental mutation of the stack.
     *
     * @return This upgrade's item.
     */
    public ItemStack getUpgradeItem() {
        return getStack().copy();
    }

    /**
     * The item this upgrade data was made with ({@link #of(Holder.Reference, ItemStack, DataComponentPatch)}), if
     * any: not one {@linkplain #getUpgradeItem() made from the data}.
     *
     * @return A copy of the stored item, or empty.
     */
    public Optional<ItemStack> storedItem() {
        return Optional.ofNullable(stack).map(ItemStack::copy);
    }

    private ItemStack getStack() {
        return stack == null ? upgrade().getUpgradeItem(data).create() : stack;
    }

    /**
     * Get a component from the upgrade's {@link #data()} .
     *
     * @param component The component get.
     * @param <U>       The type of the component's value.
     * @return The component, or {@code null} if not present.
     */
    @Override
    public <U> @Nullable U get(DataComponentType<? extends U> component) {
        return data().get(DataComponentMap.EMPTY, component);
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj == this) return true;
        return obj instanceof UpgradeData<?> that
            && upgrade == that.upgrade && data.equals(that.data)
            && ((stack == null && that.stack == null) || ItemStack.matches(getStack(), that.getStack()));
    }

    @Override
    public int hashCode() {
        return 31 * upgrade.hashCode() + data.hashCode();
    }

    @Override
    public String toString() {
        return "UpgradeData[upgrade=" + upgrade.key().identifier() + ", data=" + data + ", stack=" + (stack == null ? "null" : stack.getItem().toString() + stack.getComponentsPatch()) + "]";
    }
}
