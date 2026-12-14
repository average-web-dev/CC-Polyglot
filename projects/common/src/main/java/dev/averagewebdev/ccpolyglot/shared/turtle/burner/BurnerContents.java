// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.burner;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * What a turtle's burner holds: the item in its slot, the flame (if one burns) and the mode for energy items. Saved
 * with the turtle and kept in the turtle item ({@code cc_polyglot:turtle_burner}) when it is broken; a burn goes on
 * once the turtle is placed again.
 *
 * @param item  The item in the burner's slot.
 * @param flame The flame, if one is lit.
 * @param mode  What the burner does with an energy item.
 */
public record BurnerContents(ItemStack item, Optional<Flame> flame, BurnerMode mode) {
    public static final BurnerContents EMPTY = new BurnerContents(ItemStack.EMPTY, Optional.empty(), BurnerMode.OFF);

    public static final Codec<BurnerContents> CODEC = RecordCodecBuilder.create(i -> i.group(
        ItemStack.OPTIONAL_CODEC.optionalFieldOf("item", ItemStack.EMPTY).forGetter(BurnerContents::item),
        Flame.CODEC.optionalFieldOf("flame").forGetter(BurnerContents::flame),
        BurnerMode.CODEC.optionalFieldOf("mode", BurnerMode.OFF).forGetter(BurnerContents::mode)
    ).apply(i, BurnerContents::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BurnerContents> STREAM_CODEC = StreamCodec.composite(
        ItemStack.OPTIONAL_STREAM_CODEC, BurnerContents::item,
        ByteBufCodecs.optional(Flame.STREAM_CODEC), BurnerContents::flame,
        BurnerMode.STREAM_CODEC, BurnerContents::mode,
        BurnerContents::new
    );

    public boolean isEmpty() {
        return item.isEmpty() && flame.isEmpty() && mode == BurnerMode.OFF;
    }

    // ItemStack has no equals of its own; components are compared when an item's patch is.
    @Override
    public boolean equals(@Nullable Object o) {
        return this == o || o instanceof BurnerContents other
            && ItemStack.matches(item, other.item) && flame.equals(other.flame) && mode == other.mode;
    }

    @Override
    public int hashCode() {
        return Objects.hash(ItemStack.hashItemAndComponents(item), item.getCount(), flame, mode);
    }

    /**
     * Where a flame's fuel comes from.
     */
    public enum Source implements StringRepresentable {
        /** An item from the burner's slot. */
        BURNER("burner", null),
        /** The tank equipped on the left. */
        LEFT("left", TurtleSide.LEFT),
        /** The tank equipped on the right. */
        RIGHT("right", TurtleSide.RIGHT);

        public static final Codec<Source> CODEC = StringRepresentable.fromEnum(Source::values);
        public static final StreamCodec<ByteBuf, Source> STREAM_CODEC = ByteBufCodecs.idMapper(i -> values()[i], Enum::ordinal);

        private final String name;
        private final @Nullable TurtleSide side;

        Source(String name, @Nullable TurtleSide side) {
            this.name = name;
            this.side = side;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        public @Nullable TurtleSide side() {
            return side;
        }

        public static Source of(TurtleSide side) {
            return side == TurtleSide.LEFT ? LEFT : RIGHT;
        }
    }

    /**
     * A lit flame.
     *
     * @param fuel       What burns: an item's or a fluid's id.
     * @param source     Where it came from.
     * @param energyLeft The energy (FE) still to come.
     * @param total      The energy (FE) the flame gives in all; for a feeding tank, what it gave so far plus what is
     *                   left.
     */
    public record Flame(ResourceLocation fuel, Source source, long energyLeft, long total) {
        public static final Codec<Flame> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("fuel").forGetter(Flame::fuel),
            Source.CODEC.optionalFieldOf("source", Source.BURNER).forGetter(Flame::source),
            Codec.LONG.fieldOf("energy_left").forGetter(Flame::energyLeft),
            Codec.LONG.fieldOf("total").forGetter(Flame::total)
        ).apply(i, Flame::new));

        public static final StreamCodec<ByteBuf, Flame> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Flame::fuel,
            Source.STREAM_CODEC, Flame::source,
            ByteBufCodecs.VAR_LONG, Flame::energyLeft,
            ByteBufCodecs.VAR_LONG, Flame::total,
            Flame::new
        );
    }
}
