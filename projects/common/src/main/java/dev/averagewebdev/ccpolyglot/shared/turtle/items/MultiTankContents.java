// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

/**
 * The fluids in a {@linkplain MultiTankItem multi-tank}, the item's {@code cc_polyglot:multi_tank_contents}
 * component: up to {@value #MAX_FLUIDS} different fluids, {@value #CAPACITY} mB in all. A multi-tank without the
 * component is empty.
 * <p>
 * The fluids keep the order they came in; a fluid that runs out leaves its place to the ones after it. The loaders'
 * fluid APIs are built on {@link #insert} and {@link #extract}.
 *
 * @param fluids The fluids, each a different source fluid with an amount above 0.
 */
public record MultiTankContents(List<TankContents> fluids) {
    /** How many different fluids a multi-tank holds. */
    public static final int MAX_FLUIDS = 8;
    /** How much a multi-tank holds in all, in millibuckets. */
    public static final int CAPACITY = 8 * FluidContainer.BUCKET;

    public static final MultiTankContents EMPTY = new MultiTankContents(List.of());

    public static final Codec<MultiTankContents> CODEC = TankContents.CODEC.listOf(0, MAX_FLUIDS)
        .xmap(MultiTankContents::of, MultiTankContents::fluids);

    public static final StreamCodec<RegistryFriendlyByteBuf, MultiTankContents> STREAM_CODEC = TankContents.STREAM_CODEC
        .apply(ByteBufCodecs.list(MAX_FLUIDS)).map(MultiTankContents::of, MultiTankContents::fluids);

    public MultiTankContents {
        fluids = List.copyOf(fluids);
    }

    /**
     * The contents of a list of fluids: empty entries are dropped, a fluid listed twice is added up, and nothing goes
     * over the limits.
     *
     * @param fluids The fluids.
     * @return The contents.
     */
    public static MultiTankContents of(List<TankContents> fluids) {
        var contents = EMPTY;
        for (var fluid : fluids) {
            if (fluid.isEmpty()) continue;
            var amount = contents.insertable(fluid.fluid(), fluid.amount());
            if (amount > 0) contents = contents.with(fluid.fluid(), contents.amountOf(fluid.fluid()) + amount);
        }
        return contents;
    }

    public boolean isEmpty() {
        return fluids.isEmpty();
    }

    /**
     * How much fluid there is in all.
     *
     * @return The amount in millibuckets.
     */
    public int total() {
        var total = 0;
        for (var fluid : fluids) total += fluid.amount();
        return total;
    }

    /**
     * How many tanks the loaders' fluid APIs show: one per fluid, and one more for a new fluid while there is a place
     * for it.
     *
     * @return The number of tanks.
     */
    public int tankCount() {
        return Math.min(fluids.size() + 1, MAX_FLUIDS);
    }

    /**
     * The capacity the loaders' fluid APIs show for a tank, so that all of them add up to {@link #CAPACITY}: a fluid's
     * tank is as big as its fluid, the tank for a new fluid as big as the room left (with all places taken, the last
     * fluid's tank has that room).
     *
     * @param tank The tank, from {@code 0}.
     * @return Its capacity in millibuckets.
     */
    public int tankCapacity(int tank) {
        var room = CAPACITY - total();
        if (tank < 0 || tank >= tankCount()) return 0;
        if (tank >= fluids.size()) return room;
        var amount = fluids.get(tank).amount();
        return fluids.size() == MAX_FLUIDS && tank == MAX_FLUIDS - 1 ? amount + room : amount;
    }

    /**
     * How much of one fluid there is.
     *
     * @param fluid The fluid.
     * @return The amount in millibuckets, {@code 0} if there is none.
     */
    public int amountOf(Fluid fluid) {
        for (var held : fluids) {
            if (held.fluid() == fluid) return held.amount();
        }
        return 0;
    }

    /**
     * How much of a fluid would fit.
     *
     * @param fluid  The fluid.
     * @param amount The most to put in.
     * @return The amount that fits: {@code 0} for a fluid a tank does not take, or a new fluid when all places are taken.
     */
    public int insertable(Fluid fluid, int amount) {
        if (amount <= 0 || !TankContents.accepts(fluid)) return 0;
        if (amountOf(fluid) == 0 && fluids.size() >= MAX_FLUIDS) return 0;
        return Math.max(0, Math.min(amount, CAPACITY - total()));
    }

    /**
     * These contents with another amount of one fluid.
     *
     * @param fluid  The fluid.
     * @param amount Its new amount; {@code 0} removes it.
     * @return The changed contents.
     */
    public MultiTankContents with(Fluid fluid, int amount) {
        var changed = new ArrayList<TankContents>(fluids.size() + 1);
        var found = false;
        for (var held : fluids) {
            if (held.fluid() != fluid) {
                changed.add(held);
            } else {
                found = true;
                if (amount > 0) changed.add(TankContents.of(fluid, amount));
            }
        }
        if (!found && amount > 0) changed.add(TankContents.of(fluid, amount));
        return new MultiTankContents(changed);
    }

    public static MultiTankContents get(ItemStack stack) {
        return stack.getOrDefault(ModRegistry.DataComponents.MULTI_TANK_CONTENTS.get(), EMPTY);
    }

    public static void set(ItemStack stack, MultiTankContents contents) {
        if (contents.isEmpty()) {
            stack.remove(ModRegistry.DataComponents.MULTI_TANK_CONTENTS.get());
        } else {
            stack.set(ModRegistry.DataComponents.MULTI_TANK_CONTENTS.get(), contents);
        }
    }

    /**
     * Insert a fluid into a multi-tank.
     *
     * @param stack    The multi-tank, changed in place.
     * @param fluid    The fluid.
     * @param amount   The most to insert.
     * @param simulate Only report what would be inserted.
     * @return The amount inserted.
     */
    public static int insert(ItemStack stack, Fluid fluid, int amount, boolean simulate) {
        var contents = get(stack);
        var inserted = contents.insertable(fluid, amount);
        if (inserted > 0 && !simulate) set(stack, contents.with(fluid, contents.amountOf(fluid) + inserted));
        return inserted;
    }

    /**
     * Extract a fluid from a multi-tank.
     *
     * @param stack    The multi-tank, changed in place.
     * @param fluid    The fluid to extract, or {@link Fluids#EMPTY} for the first one it holds.
     * @param amount   The most to extract.
     * @param simulate Only report what would be extracted.
     * @return The fluid and amount extracted.
     */
    public static FluidContainer.Amount extract(ItemStack stack, Fluid fluid, int amount, boolean simulate) {
        var contents = get(stack);
        if (amount <= 0 || contents.isEmpty()) return FluidContainer.Amount.EMPTY;
        var which = fluid == Fluids.EMPTY ? contents.fluids().getFirst().fluid() : fluid;
        var held = contents.amountOf(which);
        if (held == 0) return FluidContainer.Amount.EMPTY;

        var extracted = Math.min(amount, held);
        if (!simulate) set(stack, contents.with(which, held - extracted));
        return new FluidContainer.Amount(which, extracted);
    }
}
