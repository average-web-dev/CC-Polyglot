// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A pocket computer's upgrade slots (#97). Changed only from outside: the player in its screen, or crafting.
 */
public final class PocketUpgradeSlots extends UpgradeSlots {
    private final PocketBrain brain;

    PocketUpgradeSlots(PocketBrain brain) {
        this.brain = brain;
    }

    /**
     * The pocket computer.
     *
     * @return Its brain.
     */
    public PocketBrain brain() {
        return brain;
    }

    @Override
    protected CarrierTier tier() {
        return brain.tier();
    }

    @Override
    protected int usedModuleSlots() {
        return brain.usedModuleSlots();
    }

    @Override
    protected boolean keepsOthers(List<ItemStack> upgrades) {
        return brain.crafting().grid().isEmpty() || upgrades.stream().anyMatch(x -> hookOf(x) == ModRegistry.UpgradeHooks.CRAFTING.get());
    }

    @Override
    protected void changed() {
        brain.upgradesChanged();
    }

    @Override
    public CarrierKind kind() {
        return CarrierKind.POCKET;
    }

    @Override
    public Level level() {
        return brain.getLevel();
    }

    @Override
    public BlockPos position() {
        return BlockPos.containing(brain.getPosition());
    }

    @Override
    public @Nullable ITurtleAccess turtle() {
        return null;
    }
}
