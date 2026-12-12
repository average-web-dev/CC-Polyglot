// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.shared.util.RegistryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.TypedInstance;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class DetailHelpers {
    private DetailHelpers() {
    }

    public static <T> Set<String> getTags(Holder.Reference<T> object) {
        return getTags(object.tags());
    }

<<<<<<< HEAD
    public static <T> Set<String> getTags(Stream<TagKey<T>> tags) {
        return tags.map(x -> x.location().toString()).collect(Collectors.toCollection(TreeSet::new));
=======
    public static <T> Map<String, Boolean> getTags(TypedInstance<T> object) {
        return getTags(object.tags());
    }

    public static <T> Map<String, Boolean> getTags(Stream<TagKey<T>> tags) {
        return tags.collect(Collectors.toMap(x -> x.location().toString(), x -> true));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    public static <T> String getId(Registry<T> registry, T entry) {
        return RegistryHelper.getKeyOrThrow(registry, entry).toString();
    }

    /** The map colour of a block (opaque ARGB), or {@code null} if it has none. */
    public static @Nullable Integer getMapColour(BlockGetter level, BlockPos pos, BlockState state) {
        var mapColour = state.getMapColor(level, pos);
<<<<<<< HEAD
        return mapColour == MapColor.NONE ? null : ARGB32.transparent(mapColour.col);
=======
        if (mapColour == MapColor.NONE) return;

        var colour = ARGB.transparent(mapColour.col);
        data.put("mapColor", colour);
        data.put("mapColour", colour);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }
}
