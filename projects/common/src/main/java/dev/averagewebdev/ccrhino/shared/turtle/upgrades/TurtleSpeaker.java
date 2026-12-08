// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.turtle.upgrades;

import dev.averagewebdev.ccrhino.api.peripheral.IPeripheral;
import dev.averagewebdev.ccrhino.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccrhino.api.turtle.TurtleSide;
import dev.averagewebdev.ccrhino.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.shared.ModRegistry;
import dev.averagewebdev.ccrhino.shared.peripheral.speaker.SpeakerPosition;
import dev.averagewebdev.ccrhino.shared.peripheral.speaker.UpgradeSpeakerPeripheral;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class TurtleSpeaker extends AbstractTurtleUpgrade {
    private static class Peripheral extends UpgradeSpeakerPeripheral {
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

    public TurtleSpeaker(ItemStack item) {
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
