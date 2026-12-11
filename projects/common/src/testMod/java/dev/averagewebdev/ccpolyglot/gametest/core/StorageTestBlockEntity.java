// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The state of a {@link StorageTestBlock}: one tank (in millibuckets) and an energy buffer (in FE). The loaders' own
 * storage adapters read and write these fields.
 */
public final class StorageTestBlockEntity extends BlockEntity {
    public static final long FLUID_CAPACITY = 4000;
    public static final long ENERGY_CAPACITY = 10000;

    private static @Nullable BlockEntityType<StorageTestBlockEntity> type;

    public Fluid fluid = Fluids.EMPTY;
    public long fluidAmount;
    public long energy;

    /** The loader's storages of this block (Fabric's), made once: a new one on each lookup would be another device. */
    public final Map<String, Object> storages = new HashMap<>();

    public StorageTestBlockEntity(BlockPos pos, BlockState state) {
        super(Objects.requireNonNull(type, "Block entity type not registered"), pos, state);
    }

    public static void setType(BlockEntityType<StorageTestBlockEntity> type) {
        StorageTestBlockEntity.type = type;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var id = ResourceLocation.tryParse(tag.getString("Fluid"));
        fluid = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
        fluidAmount = fluid == Fluids.EMPTY ? 0 : tag.getLong("Amount");
        energy = tag.getLong("Energy");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Fluid", BuiltInRegistries.FLUID.getKey(fluid).toString());
        tag.putLong("Amount", fluidAmount);
        tag.putLong("Energy", energy);
    }

    /**
     * Insert a fluid.
     *
     * @param inserted The fluid.
     * @param amount   The most to insert, in millibuckets.
     * @param simulate Only report what would be inserted.
     * @return The amount inserted.
     */
    public long insertFluid(Fluid inserted, long amount, boolean simulate) {
        if (inserted == Fluids.EMPTY || amount <= 0 || (fluid != Fluids.EMPTY && fluid != inserted)) return 0;
        var accepted = Math.min(amount, FLUID_CAPACITY - fluidAmount);
        if (accepted > 0 && !simulate) {
            fluid = inserted;
            fluidAmount += accepted;
            setChanged();
        }
        return accepted;
    }

    /**
     * Extract the fluid in the tank.
     *
     * @param amount   The most to extract, in millibuckets.
     * @param simulate Only report what would be extracted.
     * @return The amount extracted.
     */
    public long extractFluid(long amount, boolean simulate) {
        var extracted = Math.min(amount, fluidAmount);
        if (extracted > 0 && !simulate) {
            fluidAmount -= extracted;
            if (fluidAmount == 0) fluid = Fluids.EMPTY;
            setChanged();
        }
        return extracted;
    }

    /**
     * Change the energy by an amount, within 0 and {@link #ENERGY_CAPACITY}.
     *
     * @param delta    The energy to add (positive) or take (negative).
     * @param simulate Only report what would change.
     * @return The energy added or taken, as a positive number.
     */
    public long moveEnergy(long delta, boolean simulate) {
        var moved = delta >= 0 ? Math.min(delta, ENERGY_CAPACITY - energy) : Math.min(-delta, energy);
        if (moved > 0 && !simulate) {
            energy += delta >= 0 ? moved : -moved;
            setChanged();
        }
        return moved;
    }
}
