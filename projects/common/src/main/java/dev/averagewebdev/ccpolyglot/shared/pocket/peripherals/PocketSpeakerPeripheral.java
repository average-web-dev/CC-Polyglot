// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPosition;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.UpgradeSpeakerPeripheral;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

final class PocketSpeakerPeripheral extends UpgradeSpeakerPeripheral {
    private final IPocketAccess access;

    PocketSpeakerPeripheral(IPocketAccess access) {
        this.access = access;
    }

    @Override
    protected ServerLevel getLevel() {
        return access.getLevel();
    }

    @Override
    protected SpeakerPosition getPosition() {
        var entity = access.getEntity();
        return entity == null ? SpeakerPosition.of(access.getLevel(), access.getPosition()) : SpeakerPosition.of(entity);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof PocketSpeakerPeripheral;
    }

    @Override
    public void update() {
        super.update();

        access.setLight(madeSound() ? 0x3320fc : -1);
    }
}
