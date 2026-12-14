// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * What carries upgrades (#97): a turtle or a pocket computer.
 */
public enum CarrierKind implements StringRepresentable {
    TURTLE,
    POCKET;

    public static final StringRepresentable.EnumCodec<CarrierKind> CODEC = StringRepresentable.fromEnum(CarrierKind::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
