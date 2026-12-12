// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPosition;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.UpgradeSpeakerPeripheral;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class TurtleSpeaker extends AbstractTurtleUpgrade {
    private static final class Peripheral extends UpgradeSpeakerPeripheral {
        final ITurtleAccess turtle;

        Peripheral(ITurtleAccess turtle) {
            this.turtle = turtle;
        }

        @Override
        protected ServerLevel getLevel() {
            return (ServerLevel) turtle.getLevel();
        }

        @Override
        protected SpeakerPosition getPosition() {
            return SpeakerPosition.of(turtle.getLevel(), Vec3.atCenterOf(turtle.getPosition()));
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other || (other instanceof Peripheral speaker && turtle == speaker.turtle);
        }
    }

    public TurtleSpeaker(ItemStackTemplate item) {
        super(TurtleUpgradeType.PERIPHERAL, UpgradeSpeakerPeripheral.ADJECTIVE, item);
    }

    @Override
    public IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return new TurtleSpeaker.Peripheral(turtle);
    }

    @Override
    public void update(ITurtleAccess turtle, TurtleSide turtleSide) {
        var peripheral = turtle.getPeripheral(turtleSide);
        if (peripheral instanceof Peripheral speaker) speaker.update();
    }

    @Override
    public UpgradeType<TurtleSpeaker> getType() {
        return ModRegistry.TurtleUpgradeTypes.SPEAKER.get();
    }
}
