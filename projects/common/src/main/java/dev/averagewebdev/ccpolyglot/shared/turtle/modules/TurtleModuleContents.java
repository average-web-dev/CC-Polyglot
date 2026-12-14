// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.modules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/**
 * The modules in a turtle's module slots (#97): saved with the turtle and kept in the turtle item
 * ({@code cc_polyglot:turtle_modules}).
 *
 * @param modules The filled slots, in slot order.
 */
public record TurtleModuleContents(List<Entry> modules) {
    public static final TurtleModuleContents EMPTY = new TurtleModuleContents(List.of());

    /**
     * One filled module slot.
     *
     * @param slot   The slot, from 0.
     * @param module The module.
     */
    public record Entry(int slot, UpgradeData<ITurtleUpgrade> module) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, TurtleModules.MAX_SLOTS - 1).fieldOf("slot").forGetter(Entry::slot),
            TurtleUpgrades.instance().upgradeDataCodec().fieldOf("module").forGetter(Entry::module)
        ).apply(i, Entry::new));

        static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Entry::slot,
            TurtleUpgrades.instance().upgradeDataStreamCodec(), Entry::module,
            Entry::new
        );
    }

    public static final Codec<TurtleModuleContents> CODEC = Entry.CODEC.listOf()
        .xmap(TurtleModuleContents::new, TurtleModuleContents::modules);

    public static final StreamCodec<RegistryFriendlyByteBuf, TurtleModuleContents> STREAM_CODEC = Entry.STREAM_CODEC
        .apply(ByteBufCodecs.list())
        .map(TurtleModuleContents::new, TurtleModuleContents::modules);

    public TurtleModuleContents {
        modules = List.copyOf(modules);
    }

    public boolean isEmpty() {
        return modules.isEmpty();
    }
}
