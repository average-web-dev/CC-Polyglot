// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/**
 * Hands out ids: computer and disk ids, and the numbers of device ids ({@code peripheral.<type>}). One counter per
 * kind, kept in the world's saved data ({@code data/cc_polyglot_ids.dat}).
 * <p>
 * An id whose numbered folder already exists ({@code <storage>/<kind>/<id>}) is skipped, so a computer or disk id is
 * never reused, even when the counters were lost or are older than the folders (a crash before the world was saved).
 */
public final class IDAssigner {
    public static final String COMPUTER = "computer";

    static final String DATA_NAME = "cc_polyglot_ids";

    private final Path storageDir;
    private final Supplier<DimensionDataStorage> storage;
    private @Nullable Counters counters;

    /**
     * @param storageDir The folder of the numbered save folders ({@code <world>/cc_polyglot}).
     * @param storage    The saved data to keep the counters in, looked up on the first id.
     */
    public IDAssigner(Path storageDir, Supplier<DimensionDataStorage> storage) {
        this.storageDir = storageDir;
        this.storage = storage;
    }

    public synchronized int getNextId(String kind) {
        var counters = this.counters;
        if (counters == null) counters = this.counters = storage.get().computeIfAbsent(Counters.FACTORY, DATA_NAME);
        return counters.next(kind, id -> folderExists(kind, id));
    }

    private boolean folderExists(String kind, int id) {
        try {
            return Files.exists(storageDir.resolve(kind).resolve(Integer.toString(id)));
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** The counters: the next id of each kind. */
    static final class Counters extends SavedData {
        // Vanilla's DimensionDataStorage (Fabric) requires a fix type. Random sequences have no fixes that could touch
        // our data.
        static final SavedData.Factory<Counters> FACTORY = new SavedData.Factory<>(Counters::new, Counters::load, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

        private static final String NBT_NEXT = "Next";

        private final Map<String, Integer> next = new HashMap<>();

        synchronized int next(String kind, IntPredicate taken) {
            int id = next.getOrDefault(kind, 0);
            while (taken.test(id)) id++;
            next.put(kind, id + 1);
            setDirty();
            return id;
        }

        static Counters load(CompoundTag tag, HolderLookup.Provider registries) {
            var counters = new Counters();
            var next = tag.getCompound(NBT_NEXT);
            for (var kind : next.getAllKeys()) counters.next.put(kind, next.getInt(kind));
            return counters;
        }

        @Override
        public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var next = new CompoundTag();
            for (var entry : this.next.entrySet()) next.putInt(entry.getKey(), entry.getValue());
            tag.put(NBT_NEXT, next);
            return tag;
        }
    }
}
