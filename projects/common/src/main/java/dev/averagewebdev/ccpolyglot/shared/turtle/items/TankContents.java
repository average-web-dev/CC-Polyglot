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
 * The fluid in a {@linkplain TankItem tank}, the item's {@code cc_polyglot:tank_contents} component. A tank without
 * the component is empty.
 * <p>
 * The loaders' fluid APIs (NeoForge's {@code IFluidHandlerItem}, Fabric's {@code FluidStorage.ITEM}) are built on
 * {@link #insert} and {@link #extract}.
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
     * Insert a fluid into the tank item.
     *
     * @param stack    The tank.
     * @param fluid    The fluid.
     * @param amount   The most to insert.
     * @param simulate Only report what would be inserted.
     * @return The amount inserted.
     */
    public static int insert(ItemStack stack, Fluid fluid, int amount, boolean simulate) {
        var contents = get(stack);
        if (amount <= 0 || !accepts(fluid) || (!contents.isEmpty() && contents.fluid() != fluid)) return 0;

        var inserted = Math.min(amount, CAPACITY - contents.amount());
        if (inserted > 0 && !simulate) set(stack, of(fluid, contents.amount() + inserted));
        return inserted;
    }

    /**
     * Extract a fluid from the tank item.
     *
     * @param stack    The tank.
     * @param fluid    The fluid to extract, or {@link Fluids#EMPTY} for whatever the tank holds.
     * @param amount   The most to extract.
     * @param simulate Only report what would be extracted.
     * @return The fluid and amount extracted.
     */
    public static FluidContainer.Amount extract(ItemStack stack, Fluid fluid, int amount, boolean simulate) {
        var contents = get(stack);
        if (amount <= 0 || contents.isEmpty() || (fluid != Fluids.EMPTY && contents.fluid() != fluid)) {
            return FluidContainer.Amount.EMPTY;
        }

        var extracted = Math.min(amount, contents.amount());
        if (!simulate) set(stack, of(contents.fluid(), contents.amount() - extracted));
        return new FluidContainer.Amount(contents.fluid(), extracted);
    }
}
