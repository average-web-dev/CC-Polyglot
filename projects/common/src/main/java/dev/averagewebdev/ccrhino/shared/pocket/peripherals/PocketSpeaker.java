// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.pocket.peripherals;

import dev.averagewebdev.ccrhino.api.peripheral.IPeripheral;
import dev.averagewebdev.ccrhino.api.pocket.AbstractPocketUpgrade;
import dev.averagewebdev.ccrhino.api.pocket.IPocketAccess;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.shared.ModRegistry;
import dev.averagewebdev.ccrhino.shared.peripheral.speaker.UpgradeSpeakerPeripheral;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public class PocketSpeaker extends AbstractPocketUpgrade {
    public PocketSpeaker(ItemStack item) {
        super(UpgradeSpeakerPeripheral.ADJECTIVE, item);
    }

    @Nullable
    @Override
    public IPeripheral createPeripheral(IPocketAccess access) {
        return new PocketSpeakerPeripheral(access);
    }

    @Override
    public void update(IPocketAccess access, @Nullable IPeripheral peripheral) {
        if (peripheral instanceof PocketSpeakerPeripheral speaker) speaker.update();
    }

    @Override
    public UpgradeType<PocketSpeaker> getType() {
        return ModRegistry.PocketUpgradeTypes.SPEAKER.get();
    }
}
