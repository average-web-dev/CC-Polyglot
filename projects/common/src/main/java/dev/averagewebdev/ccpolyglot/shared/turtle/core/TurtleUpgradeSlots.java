// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A turtle's upgrade slots (#97). Changed only from outside the turtle: a player in its screen, a neighbour through
 * the {@code turtle} device, or crafting.
 */
public final class TurtleUpgradeSlots extends UpgradeSlots {
    private final TurtleBrain brain;

    TurtleUpgradeSlots(TurtleBrain brain) {
        this.brain = brain;
    }

    @Override
    protected CarrierTier tier() {
        return brain.getTier();
    }

    @Override
    protected int usedModuleSlots() {
        return brain.getModules().usedSlots();
    }

    /** The hands and the crafting grid stay while they hold items. */
    @Override
    protected boolean keepsOthers(List<ItemStack> upgrades) {
        return keeps(brain.getHands().isEmpty(), upgrades, ModRegistry.UpgradeHooks.HANDS.get())
            && keeps(brain.getCrafting().grid().isEmpty(), upgrades, ModRegistry.UpgradeHooks.CRAFTING.get());
    }

    private boolean keeps(boolean empty, List<ItemStack> upgrades, UpgradeHook hook) {
        return empty || upgrades.stream().anyMatch(x -> hookOf(x) == hook);
    }

    @Override
    protected void changed() {
        brain.upgradeSlotsChanged();
    }

    @Override
    public CarrierKind kind() {
        return CarrierKind.TURTLE;
    }

    @Override
    public Level level() {
        return brain.getLevel();
    }

    @Override
    public BlockPos position() {
        return brain.getPosition();
    }

    @Override
    public ITurtleAccess turtle() {
        return brain;
    }
}
