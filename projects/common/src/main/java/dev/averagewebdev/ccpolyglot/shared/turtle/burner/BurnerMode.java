// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.burner;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

/**
 * What the turtle's burner does with an energy item in its slot.
 */
public enum BurnerMode implements StringRepresentable {
    /** Nothing. */
    OFF("off"),

    /** Charge the item from the turtle, at the turtle's discharge cap. */
    CHARGE("charge"),

    /** Discharge the item into the turtle, at the turtle's charge cap. */
    DISCHARGE("discharge");

    public static final Codec<BurnerMode> CODEC = StringRepresentable.fromEnum(BurnerMode::values);
    public static final StreamCodec<ByteBuf, BurnerMode> STREAM_CODEC = ByteBufCodecs.idMapper(i -> values()[i], Enum::ordinal);

    private final String name;

    BurnerMode(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public static @Nullable BurnerMode byName(String name) {
        for (var mode : values()) {
            if (mode.name.equals(name)) return mode;
        }
        return null;
    }
}
