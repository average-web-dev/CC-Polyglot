// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import net.minecraft.world.inventory.ContainerData;

/**
 * What the turtle's screen shows besides its slots: the selected slot, the energy, the burner's flame and how many
 * upgrade and module slots the turtle has, whether it has hands and whether it has the crafting upgrade.
 * <p>
 * Menus sync their data as shorts, so the energy and the capacity are split into two 16-bit halves and the flame is
 * scaled to {@code 0} – {@link #FLAME_SCALE}.
 *
 * @see TurtleMenu
 */
record TurtleMenuData(TurtleBrain turtle) implements ContainerData {
    static final int SELECTED = 0;
    static final int ENERGY_LOW = 1;
    static final int ENERGY_HIGH = 2;
    static final int CAPACITY_LOW = 3;
    static final int CAPACITY_HIGH = 4;
    /** What is left of the flame, {@code 1} – {@link #FLAME_SCALE}; {@code 0} while no flame burns. */
    static final int FLAME = 5;
    /** The tank that feeds the burner: {@code 0} none, else its module slot plus one. */
    static final int FEEDER = 6;
    static final int UPGRADE_SLOTS = 7;
    /** The module slots, as {@link ModuleSlotsContainer} counts them. */
    static final int MODULE_SLOTS = 8;
    /** Whether the turtle has hands: {@code 1} or {@code 0}. */
    static final int HANDS = 9;
    /** Whether the turtle has the crafting upgrade: {@code 1} or {@code 0}. */
    static final int CRAFTING = 10;
    static final int COUNT = 11;

    static final int FLAME_SCALE = 1000;

    @Override
    public int get(int index) {
        return switch (index) {
            case SELECTED -> turtle.getSelectedSlot();
            case ENERGY_LOW -> turtle.getEnergyLevel() & 0xFFFF;
            case ENERGY_HIGH -> turtle.getEnergyLevel() >>> 16;
            case CAPACITY_LOW -> turtle.getEnergyCapacity() & 0xFFFF;
            case CAPACITY_HIGH -> turtle.getEnergyCapacity() >>> 16;
            case FLAME -> {
                var flame = turtle.getBurner().getFlame();
                if (flame == null || flame.total() <= 0) yield 0;
                yield (int) Math.max(1, Math.min(FLAME_SCALE, flame.energyLeft() * FLAME_SCALE / flame.total()));
            }
            case FEEDER -> {
                var feeder = turtle.getBurner().getFeeder();
                yield feeder == null ? 0 : feeder + 1;
            }
            case UPGRADE_SLOTS -> turtle.getUpgradeSlots().size();
            case MODULE_SLOTS -> new ModuleSlotsContainer(turtle).getContainerSize();
            case HANDS -> turtle.getHands().present() ? 1 : 0;
            case CRAFTING -> turtle.getCrafting().present() ? 1 : 0;
            default -> 0;
        };
    }

    @Override
    public void set(int index, int value) {
    }

    @Override
    public int getCount() {
        return COUNT;
    }

    static int join(int low, int high) {
        return (high & 0xFFFF) << 16 | (low & 0xFFFF);
    }
}
