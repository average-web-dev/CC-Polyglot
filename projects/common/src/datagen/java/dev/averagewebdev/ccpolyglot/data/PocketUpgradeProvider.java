// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketSpeaker;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStackTemplate;

import static dev.averagewebdev.ccpolyglot.shared.ModRegistry.Items;

class PocketUpgradeProvider {
    public static void addUpgrades(BootstrapContext<IPocketUpgrade> upgrades) {
        upgrades.register(id("speaker"), new PocketSpeaker(new ItemStackTemplate(Items.SPEAKER.get())));
        upgrades.register(id("wireless_modem_normal"), new PocketModem(new ItemStackTemplate(Items.WIRELESS_MODEM_NORMAL.get()), false));
        upgrades.register(id("wireless_modem_advanced"), new PocketModem(new ItemStackTemplate(Items.WIRELESS_MODEM_ADVANCED.get()), true));
        upgrades.register(id("compass"), new PocketCompass(new ItemStackTemplate(net.minecraft.world.item.Items.COMPASS)));
        upgrades.register(id("recovery_compass"), new PocketCompass(new ItemStackTemplate(net.minecraft.world.item.Items.RECOVERY_COMPASS)));
    }

    private static ResourceKey<IPocketUpgrade> id(String id) {
        return ResourceKey.create(IPocketUpgrade.REGISTRY, Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id));
    }
}
