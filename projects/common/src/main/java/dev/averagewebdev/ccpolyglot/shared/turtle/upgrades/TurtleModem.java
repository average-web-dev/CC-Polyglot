// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.*;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.ModemState;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wireless.WirelessModemPeripheral;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModule;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class TurtleModem extends AbstractTurtleUpgrade implements TurtleModuleUpgrade {
    public static final MapCodec<TurtleModem> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(x -> x.getCraftingItem().getItem()),
        Codec.BOOL.fieldOf("advanced").forGetter(TurtleModem::advanced)
    ).apply(instance, (item, advanced) -> new TurtleModem(new ItemStack(item), advanced)));

    private static class Peripheral extends WirelessModemPeripheral {
        private final ITurtleAccess turtle;
        private final int slot;

        Peripheral(ITurtleAccess turtle, int slot, boolean advanced) {
            super(new ModemState(), advanced);
            this.turtle = turtle;
            this.slot = slot;
        }

        @Override
        public Level getLevel() {
            return turtle.getLevel();
        }

        @Override
        public Vec3 getPosition() {
            var turtlePos = turtle.getPosition();
            return new Vec3(
                turtlePos.getX(),
                turtlePos.getY(),
                turtlePos.getZ()
            );
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other || (other instanceof Peripheral modem && modem.turtle == turtle && modem.slot == slot);
        }
    }

    private final boolean advanced;

    public TurtleModem(ItemStack stack, boolean advanced) {
        super(TurtleUpgradeType.PERIPHERAL, advanced ? WirelessModemPeripheral.ADVANCED_ADJECTIVE : WirelessModemPeripheral.NORMAL_ADJECTIVE, stack);
        this.advanced = advanced;
    }

    public boolean advanced() {
        return advanced;
    }

    @Override
    public IPeripheral createDevice(TurtleModule module) {
        return new Peripheral(module.turtle(), module.slot(), advanced);
    }

    @Override
    public void update(TurtleModule module) {
        if (module.device() instanceof Peripheral modem && modem.getModemState().pollChanged()) {
            module.updateData(DataComponentPatch.builder().set(ModRegistry.DataComponents.ON.get(), modem.getModemState().isOpen()).build());
        }
    }

    @Override
    public DataComponentPatch getPersistedData(DataComponentPatch upgradeData) {
        return DataComponentPatch.EMPTY;
    }

    @Override
    public UpgradeType<TurtleModem> getType() {
        return ModRegistry.TurtleUpgradeTypes.WIRELESS_MODEM.get();
    }
}
