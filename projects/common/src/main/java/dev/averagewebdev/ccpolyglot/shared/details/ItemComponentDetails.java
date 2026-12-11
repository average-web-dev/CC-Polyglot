// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import com.mojang.datafixers.util.Unit;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JavaOps;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The components of an item in its detailed information: {@code components} maps the id of every component that makes
 * the stack differ from a plain item of its kind (the stack's patch) to its value, as the component's codec saves it
 * (maps, lists, numbers, strings, booleans). A default component the stack removed ({@code !minecraft:food}) is named in
 * {@code componentsRemoved}. Left out are transient components and those in {@link CCPolyglotTags.ItemComponents#HIDDEN};
 * a component that cannot be saved or is too large (deeper than {@value MAX_DEPTH}, more than
 * {@value MAX_VALUES_PER_COMPONENT} values, or past {@value MAX_VALUES_PER_ITEM} values for the whole item) is named in
 * {@code componentsOmitted} instead. Off with {@link Config#itemComponents}.
 */
public final class ItemComponentDetails {
    static final int MAX_DEPTH = 16;
    static final int MAX_VALUES_PER_COMPONENT = 1024;
    static final int MAX_VALUES_PER_ITEM = 4096;

    private ItemComponentDetails() {
    }

    /**
     * The components of an item, as its detailed information shows them.
     *
     * @param components The components by id, or {@code null} if there are none to show.
     * @param omitted    The components that could not be shown, or {@code null} if none.
     * @param removed    The default components the stack removed, or {@code null} if none.
     */
    public record Components(
        @Nullable ScriptObject<String, Object> components, @Nullable List<String> omitted, @Nullable List<String> removed
    ) {
        public static final Components NONE = new Components(null, null, null);
    }

    public static Components read(ItemStack stack) {
        if (!Config.itemComponents) return Components.NONE;
        var patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return Components.NONE;

        @SuppressWarnings("deprecation")
        var server = CommonHooks.getServer();
        var ops = RegistryOps.create(JavaOps.INSTANCE, server == null ? RegistryAccess.EMPTY : server.registryAccess());

        Map<String, Object> components = new TreeMap<>();
        List<String> omitted = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        var left = MAX_VALUES_PER_ITEM;
        for (var entry : patch.entrySet()) {
            var type = entry.getKey();
            var value = entry.getValue();
            if (type.isTransient()) continue;
            if (BuiltInRegistries.DATA_COMPONENT_TYPE.wrapAsHolder(type).is(CCPolyglotTags.ItemComponents.HIDDEN)) continue;

            var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id == null) continue;
            if (value.isEmpty()) {
                removed.add(id.toString());
                continue;
            }

            var budget = new Budget(Math.min(MAX_VALUES_PER_COMPONENT, left));
            var encoded = encode(type, value.get(), ops);
            var converted = encoded == null ? null : toScript(encoded, budget);
            if (converted == null) {
                omitted.add(id.toString());
            } else {
                components.put(id.toString(), converted);
                left -= budget.used;
            }
        }

        return new Components(
            components.isEmpty() ? null : ScriptObject.of(components),
            omitted.isEmpty() ? null : omitted.stream().sorted().toList(),
            removed.isEmpty() ? null : removed.stream().sorted().toList()
        );
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Object encode(DataComponentType<?> type, Object value, DynamicOps<Object> ops) {
        try {
            return ((Codec<Object>) type.codecOrThrow()).encodeStart(ops, value).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Turn what {@link JavaOps} made into script values within the limits.
     *
     * @param value  The encoded value.
     * @param budget How many values may be used.
     * @return The script value, or {@code null} if it is too large or holds something that is no plain value.
     */
    static @Nullable Object toScript(Object value, Budget budget) {
        try {
            return convert(value, 0, budget);
        } catch (TooLarge e) {
            return null;
        }
    }

    private static Object convert(@Nullable Object value, int depth, Budget budget) throws TooLarge {
        if (depth > MAX_DEPTH || ++budget.used > budget.limit) throw TooLarge.INSTANCE;
        return switch (value) {
            case null -> throw TooLarge.INSTANCE;
            case Boolean b -> b;
            case String s -> s;
            case Byte b -> b.intValue();
            case Short s -> s.intValue();
            case Integer i -> i;
            case Long l -> l;
            case Float f -> f.doubleValue();
            case Double d -> d;
            case Unit u -> Map.of();
            case Map<?, ?> map -> {
                Map<String, Object> out = new TreeMap<>();
                for (var entry : map.entrySet()) {
                    out.put(String.valueOf(entry.getKey()), convert(entry.getValue(), depth + 1, budget));
                }
                yield out;
            }
            case Collection<?> list -> {
                List<Object> out = new ArrayList<>(list.size());
                for (var item : list) out.add(convert(item, depth + 1, budget));
                yield out;
            }
            case ByteBuffer bytes -> {
                List<Object> out = new ArrayList<>(bytes.remaining());
                for (var i = bytes.position(); i < bytes.limit(); i++) out.add(convert(bytes.get(i), depth + 1, budget));
                yield out;
            }
            case int[] ints -> {
                List<Object> out = new ArrayList<>(ints.length);
                for (var i : ints) out.add(convert(i, depth + 1, budget));
                yield out;
            }
            case long[] longs -> {
                List<Object> out = new ArrayList<>(longs.length);
                for (var l : longs) out.add(convert(l, depth + 1, budget));
                yield out;
            }
            default -> throw TooLarge.INSTANCE;
        };
    }

    /** How many values a component may still use. */
    static final class Budget {
        private final int limit;
        private int used;

        Budget(int limit) {
            this.limit = limit;
        }
    }

    /** The value cannot be shown: too deep, too many values, or not a plain value. */
    private static final class TooLarge extends Exception {
        private static final TooLarge INSTANCE = new TooLarge();

        private TooLarge() {
            super(null, null, false, false);
        }
    }
}
