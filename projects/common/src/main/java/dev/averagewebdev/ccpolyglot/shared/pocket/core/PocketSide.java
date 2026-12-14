// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The upgrade slots of a pocket computer: {@code top} (the one it always had) and {@code bottom}, each with its device
 * on that side of the computer.
 * <p>
 * TODO(#97): temporary second pocket slot. #97 reorders slots, upgrades and peripherals; until then the pocket computer
 * has exactly these two.
 */
public enum PocketSide {
    TOP("top", ComputerSide.TOP),
    BOTTOM("bottom", ComputerSide.BOTTOM);

    private final String name;
    private final ComputerSide side;

    PocketSide(String name, ComputerSide side) {
        this.name = name;
        this.side = side;
    }

    public String getName() {
        return name;
    }

    /**
     * The side of the computer the slot's device is on.
     *
     * @return The computer side.
     */
    public ComputerSide computerSide() {
        return side;
    }

    public DataComponentType<UpgradeData<IPocketUpgrade>> component() {
        return switch (this) {
            case TOP -> ModRegistry.DataComponents.POCKET_UPGRADE.get();
            case BOTTOM -> ModRegistry.DataComponents.POCKET_BOTTOM_UPGRADE.get();
        };
    }

    public @Nullable UpgradeData<IPocketUpgrade> get(ItemStack stack) {
        return stack.get(component());
    }

    public void set(ItemStack stack, @Nullable UpgradeData<IPocketUpgrade> upgrade) {
        stack.set(component(), upgrade);
    }

    public static @Nullable PocketSide of(String name) {
        for (var side : values()) {
            if (side.name.equals(name)) return side;
        }
        return null;
    }

    public static @Nullable PocketSide of(ComputerSide side) {
        for (var slot : values()) {
            if (slot.side == side) return slot;
        }
        return null;
    }
}
