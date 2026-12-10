// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.tank;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;

/**
 * A placed {@linkplain TankBlock tank}: its fluid, kept as the item's {@code tank_contents} component when it is broken
 * or placed. The loaders' block fluid APIs work on it as a {@link TankContents.Holder}.
 */
public class TankBlockEntity extends BlockEntity implements TankContents.Holder {
    private static final String NBT_CONTENTS = "Contents";

    private TankContents contents = TankContents.EMPTY;
    private @Nullable Object fluidStorage;

    public TankBlockEntity(BlockEntityType<? extends TankBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public TankContents getContents() {
        return contents;
    }

    @Override
    public void setContents(TankContents contents) {
        if (contents.equals(this.contents)) return;
        setContentsQuietly(contents);
        contentsChanged();
    }

    /**
     * Change the contents without telling anyone, inside a transaction that calls {@link #contentsChanged()} once it
     * commits.
     *
     * @param contents The new contents.
     */
    public void setContentsQuietly(TankContents contents) {
        this.contents = contents;
    }

    /**
     * Save the contents and tell comparators and the clients, which draw the fill level.
     */
    public void contentsChanged() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * The loader's fluid storage of this tank, made once: Fabric's transactions keep a snapshot per storage object.
     *
     * @param factory Creates the storage.
     * @param <T>     The storage's type.
     * @return The storage.
     */
    @SuppressWarnings("unchecked")
    public <T> T fluidStorage(Function<TankBlockEntity, T> factory) {
        if (fluidStorage == null) fluidStorage = factory.apply(this);
        return (T) fluidStorage;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        contents = tag.contains(NBT_CONTENTS)
            ? TankContents.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get(NBT_CONTENTS)).result().orElse(TankContents.EMPTY)
            : TankContents.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!contents.isEmpty()) {
            TankContents.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), contents)
                .result().ifPresent(x -> tag.put(NBT_CONTENTS, x));
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        contents = input.getOrDefault(ModRegistry.DataComponents.TANK_CONTENTS.get(), TankContents.EMPTY);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!contents.isEmpty()) builder.set(ModRegistry.DataComponents.TANK_CONTENTS.get(), contents);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(NBT_CONTENTS);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
