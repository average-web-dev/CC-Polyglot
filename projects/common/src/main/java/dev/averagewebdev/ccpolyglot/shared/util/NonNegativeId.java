// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A non-negative integer id, used for computer and disk ids.
 *
 * @param id The id of this entity.
 * @see dev.averagewebdev.ccpolyglot.shared.ModRegistry.DataComponents#COMPUTER_ID
 * @see dev.averagewebdev.ccpolyglot.shared.ModRegistry.DataComponents#DISK_ID
 */
public record NonNegativeId(int id) {
    public static final Codec<NonNegativeId> CODEC = ExtraCodecs.NON_NEGATIVE_INT.xmap(NonNegativeId::new, NonNegativeId::id);

    public static final StreamCodec<ByteBuf, NonNegativeId> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(NonNegativeId::new, NonNegativeId::id);

    public NonNegativeId {
        if (id < 0) throw new IllegalArgumentException("ID must be >= 0");
    }

    public static int getId(@Nullable NonNegativeId id) {
        return id == null ? -1 : id.id();
    }

    public static @Nullable NonNegativeId of(int id) {
        return id >= 0 ? new NonNegativeId(id) : null;
    }

    public static int getOrCreate(MinecraftServer server, ItemStack stack, DataComponentType<NonNegativeId> component, String type) {
        var id = stack.get(component);
        if (id != null) return id.id();

        var diskID = CCPolyglotAPI.createUniqueNumberedSaveDir(server, type);
        stack.set(component, new NonNegativeId(diskID));
        return diskID;
    }

    public void addToTooltip(String translation, Consumer<Component> out) {
        out.accept(Component.translatable(translation, id()).withStyle(ChatFormatting.GRAY));
    }
}
