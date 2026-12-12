// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.AbstractPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wireless.WirelessModemPeripheral;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

public class PocketModem extends AbstractPocketUpgrade {
    public static final MapCodec<PocketModem> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Item.CODEC.fieldOf("item").forGetter(x -> x.getCraftingItem().item()),
        Codec.BOOL.fieldOf("advanced").forGetter(x -> x.advanced)
    ).apply(instance, (item, advanced) -> new PocketModem(new ItemStackTemplate(item, 1, DataComponentPatch.EMPTY), advanced)));

    private final boolean advanced;

    public PocketModem(ItemStackTemplate stack, boolean advanced) {
        super(advanced ? WirelessModemPeripheral.ADVANCED_ADJECTIVE : WirelessModemPeripheral.NORMAL_ADJECTIVE, stack);
        this.advanced = advanced;
    }

    @Nullable
    @Override
    public IPeripheral createPeripheral(IPocketAccess access) {
        return new PocketModemPeripheral(advanced, access);
    }

    @Override
    public void update(IPocketAccess access, @Nullable IPeripheral peripheral) {
        if (!(peripheral instanceof PocketModemPeripheral modem)) return;

        var state = modem.getModemState();
        if (state.pollChanged()) access.setLight(state.isOpen() ? 0xBA0000 : -1);
    }

    @Override
    public UpgradeType<PocketModem> getType() {
        return ModRegistry.PocketUpgradeTypes.WIRELESS_MODEM.get();
    }
}
