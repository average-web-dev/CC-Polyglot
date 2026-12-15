// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The modules in a pocket computer's module slots (#97), as its item keeps them: the filled slots, by slot.
 *
 * @param modules The filled slots.
 */
public record PocketModuleContents(List<Entry> modules) {
    public static final PocketModuleContents EMPTY = new PocketModuleContents(List.of());

    /**
     * One filled module slot.
     *
     * @param slot   The slot, from 0.
     * @param module The module.
     */
    public record Entry(int slot, UpgradeData<IPocketUpgrade> module) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, PocketBrain.MAX_MODULES - 1).fieldOf("slot").forGetter(Entry::slot),
            PocketUpgrades.instance().upgradeDataCodec().fieldOf("module").forGetter(Entry::module)
        ).apply(i, Entry::new));

        static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Entry::slot,
            PocketUpgrades.instance().upgradeDataStreamCodec(), Entry::module,
            Entry::new
        );
    }

    public static final Codec<PocketModuleContents> CODEC = Entry.CODEC.listOf()
        .xmap(PocketModuleContents::new, PocketModuleContents::modules);

    public static final StreamCodec<RegistryFriendlyByteBuf, PocketModuleContents> STREAM_CODEC = Entry.STREAM_CODEC
        .apply(ByteBufCodecs.list())
        .map(PocketModuleContents::new, PocketModuleContents::modules);

    public PocketModuleContents {
        modules = List.copyOf(modules);
    }

    public boolean isEmpty() {
        return modules.isEmpty();
    }

    /**
     * The module in a slot.
     *
     * @param slot The slot.
     * @return The module, or {@code null} for an empty slot.
     */
    public @Nullable UpgradeData<IPocketUpgrade> get(int slot) {
        for (var entry : modules) {
            if (entry.slot() == slot) return entry.module();
        }
        return null;
    }

    /**
     * These contents with one slot changed.
     *
     * @param slot   The slot.
     * @param module The module, or {@code null} to empty the slot.
     * @return The new contents.
     */
    public PocketModuleContents with(int slot, @Nullable UpgradeData<IPocketUpgrade> module) {
        var entries = new ArrayList<Entry>(modules.size() + 1);
        for (var entry : modules) {
            if (entry.slot() != slot) entries.add(entry);
        }
        if (module != null) entries.add(new Entry(slot, module));
        entries.sort(Comparator.comparingInt(Entry::slot));
        return new PocketModuleContents(entries);
    }

    /**
     * The first empty slot below a count.
     *
     * @param count The number of slots.
     * @return The slot, or {@code -1} if all are filled.
     */
    public int firstFree(int count) {
        for (var slot = 0; slot < count; slot++) {
            if (get(slot) == null) return slot;
        }
        return -1;
    }

    /**
     * The modules of a pocket computer's item.
     *
     * @param stack The pocket computer.
     * @return Its modules.
     */
    public static PocketModuleContents of(ItemStack stack) {
        return stack.getOrDefault(ModRegistry.DataComponents.POCKET_MODULES.get(), EMPTY);
    }

    /**
     * Change one module slot of a pocket computer's item.
     *
     * @param stack  The pocket computer, changed in place.
     * @param slot   The slot.
     * @param module The module, or {@code null} to empty the slot.
     */
    public static void set(ItemStack stack, int slot, @Nullable UpgradeData<IPocketUpgrade> module) {
        var contents = of(stack).with(slot, module);
        stack.set(ModRegistry.DataComponents.POCKET_MODULES.get(), contents.isEmpty() ? null : contents);
    }
}
