// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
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
 * kind, kept in the world's saved data ({@code data/cc_polyglot/ids.dat}).
 * <p>
 * An id whose numbered folder already exists ({@code <storage>/<kind>/<id>}) is skipped, so a computer or disk id is
 * never reused, even when the counters were lost or are older than the folders (a crash before the world was saved).
 */
public final class IDAssigner {
    public static final String COMPUTER = "computer";

    private final Path storageDir;
    private final Supplier<SavedDataStorage> storage;
    private @Nullable Counters counters;

    /**
     * @param storageDir The folder of the numbered save folders ({@code <world>/cc_polyglot}).
     * @param storage    The saved data to keep the counters in, looked up on the first id.
     */
    public IDAssigner(Path storageDir, Supplier<SavedDataStorage> storage) {
        this.storageDir = storageDir;
        this.storage = storage;
    }

    public synchronized int getNextId(String kind) {
        var counters = this.counters;
        if (counters == null) counters = this.counters = storage.get().computeIfAbsent(Counters.TYPE);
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
        private static final Codec<Counters> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("Next", Map.of()).forGetter(Counters::snapshot)
        ).apply(i, Counters::new));

        // TODO(26.1): saved data are now addressed by id (data/<namespace>/<path>.dat); the 1.21.1 file
        //  data/cc_polyglot_ids.dat is not read any more. Computer and disk ids are still never reused (their folders
        //  are skipped), the numbers of device ids may start again.
        // Vanilla's saved data storage requires a fix type. Random sequences have no fixes that could touch our data.
        static final SavedDataType<Counters> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "ids"), Counters::new, CODEC, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES
        );

        private final Map<String, Integer> next = new HashMap<>();

        synchronized int next(String kind, IntPredicate taken) {
            int id = next.getOrDefault(kind, 0);
            while (taken.test(id)) id++;
            next.put(kind, id + 1);
            setDirty();
            return id;
        }

        Counters() {
        }

        private Counters(Map<String, Integer> next) {
            this.next.putAll(next);
        }

        private synchronized Map<String, Integer> snapshot() {
            return new HashMap<>(next);
        }
    }
}
