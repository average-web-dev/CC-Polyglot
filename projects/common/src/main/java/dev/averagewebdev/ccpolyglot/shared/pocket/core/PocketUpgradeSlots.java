// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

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
        return CarrierTier.of(brain.computer().getFamily());
    }

    @Override
    protected int usedModuleSlots() {
        return brain.usedModuleSlots();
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
