// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * The fluid in a {@linkplain TankItem tank}, the item's {@code cc_polyglot:tank_contents} component and the placed
 * tank's {@link dev.averagewebdev.ccpolyglot.shared.tank.TankBlockEntity}. A tank without the component is
 * empty.
 * <p>
 * The loaders' fluid APIs (NeoForge's {@code IFluidHandler}, Fabric's {@code FluidStorage}) are built on
 * {@link #insert} and {@link #extract}, for the item and the block alike (a {@link Holder}).
 *
 * @param fluid  The fluid, a source fluid ({@link Fluids#WATER}, not the flowing one).
 * @param amount The amount in millibuckets.
 */
public record TankContents(Fluid fluid, int amount) {
    /** How much a tank holds, in millibuckets. */
    public static final int CAPACITY = 8 * FluidContainer.BUCKET;

    public static final TankContents EMPTY = new TankContents(Fluids.EMPTY, 0);

    public static final Codec<TankContents> CODEC = RecordCodecBuilder.create(i -> i.group(
        BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(TankContents::fluid),
        ExtraCodecs.NON_NEGATIVE_INT.fieldOf("amount").forGetter(TankContents::amount)
    ).apply(i, TankContents::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, TankContents> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.registry(Registries.FLUID), TankContents::fluid,
        ByteBufCodecs.VAR_INT, TankContents::amount,
        TankContents::of
    );

    public static TankContents of(Fluid fluid, int amount) {
        return fluid == Fluids.EMPTY || amount <= 0 ? EMPTY : new TankContents(fluid, amount);
    }

    public boolean isEmpty() {
        return amount <= 0;
    }

    public static TankContents get(ItemStack stack) {
        return stack.getOrDefault(ModRegistry.DataComponents.TANK_CONTENTS.get(), EMPTY);
    }

    public static void set(ItemStack stack, TankContents contents) {
        if (contents.isEmpty()) {
            stack.remove(ModRegistry.DataComponents.TANK_CONTENTS.get());
        } else {
            stack.set(ModRegistry.DataComponents.TANK_CONTENTS.get(), contents);
        }
    }

    /**
     * Whether a tank takes a fluid at all: only source fluids, not their flowing forms or the empty fluid.
     *
     * @param fluid The fluid.
     * @return Whether it may go into a tank.
     */
    public static boolean accepts(Fluid fluid) {
        return fluid != Fluids.EMPTY && fluid.isSource(fluid.defaultFluidState());
    }

    /**
     * Where a tank's contents are kept: an item's component or a placed tank.
     */
    public interface Holder {
        TankContents getContents();

        void setContents(TankContents contents);
    }

    /**
     * The contents of a tank item.
     *
     * @param stack The tank, changed in place.
     * @return The item as a {@link Holder}.
     */
    public static Holder of(ItemStack stack) {
        return new Holder() {
            @Override
            public TankContents getContents() {
                return get(stack);
            }

            @Override
            public void setContents(TankContents contents) {
                set(stack, contents);
            }
        };
    }

    /**
     * Insert a fluid into a tank.
     *
     * @param tank     The tank.
     * @param fluid    The fluid.
     * @param amount   The most to insert.
     * @param simulate Only report what would be inserted.
     * @return The amount inserted.
     */
    public static int insert(Holder tank, Fluid fluid, int amount, boolean simulate) {
        var contents = tank.getContents();
        if (amount <= 0 || !accepts(fluid) || (!contents.isEmpty() && contents.fluid() != fluid)) return 0;
        var inserted = Math.min(amount, CAPACITY - contents.amount());
        if (inserted > 0 && !simulate) tank.setContents(of(fluid, contents.amount() + inserted));
        return inserted;
    }

    /**
     * Extract a fluid from a tank.
     *
     * @param tank     The tank.
     * @param fluid    The fluid to extract, or {@link Fluids#EMPTY} for whatever the tank holds.
     * @param amount   The most to extract.
     * @param simulate Only report what would be extracted.
     * @return The fluid and amount extracted.
     */
    public static FluidContainer.Amount extract(Holder tank, Fluid fluid, int amount, boolean simulate) {
        var contents = tank.getContents();
        if (amount <= 0 || contents.isEmpty() || (fluid != Fluids.EMPTY && contents.fluid() != fluid)) {
            return FluidContainer.Amount.EMPTY;
        }
        var extracted = Math.min(amount, contents.amount());
        if (!simulate) tank.setContents(of(contents.fluid(), contents.amount() - extracted));
        return new FluidContainer.Amount(contents.fluid(), extracted);
    }

    /**
     * The comparator output of a tank: 0 when empty, else 1 to 15 with the fill.
     *
     * @return The signal strength.
     */
    public int comparatorOutput() {
        return isEmpty() ? 0 : 1 + 14 * amount / CAPACITY;
    }
}
