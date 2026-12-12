// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.core.util.PeripheralHelpers;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.platform.ComponentAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.Map;

import static dev.averagewebdev.ccpolyglot.core.util.Nullability.assertNonNull;

/**
 * Represents a local peripheral exposed on the wired network.
 * <p>
 * This is responsible for getting the peripheral in world, naming it with its device id ({@link DeviceIds}, the same as
 * when it is attached to a computer directly) and determining whether it has changed.
 */
public final class WiredModemLocalPeripheral {
    private @Nullable String name;

    private @Nullable IPeripheral peripheral;
    private final ComponentAccess<IPeripheral> peripherals;

    public WiredModemLocalPeripheral(ComponentAccess<IPeripheral> peripherals) {
        this.peripherals = peripherals;
    }

    /**
     * Attach a new peripheral from the world.
     *
     * @param world     The world to search in
     * @param origin    The position to search from
     * @param direction The direction so search in
     * @return Whether the peripheral changed.
     */
    public boolean attach(Level world, BlockPos origin, Direction direction) {
        var oldPeripheral = peripheral;
        var peripheral = this.peripheral = getPeripheralFrom(world, origin, direction);

        if (peripheral == null) {
            name = null;
            return oldPeripheral != null;
        } else {
            var ids = ServerContext.get(assertNonNull(world.getServer())).deviceIds();
            var holder = DeviceIds.holderOf(peripheral.getTarget());
            name = holder != null
                ? ids.blockId(holder, peripheral.getType())
                : ids.transientId(DeviceIds.blockKey(world, origin.relative(direction)), peripheral.getType());
            return !PeripheralHelpers.equals(oldPeripheral, peripheral);
        }
    }

    /**
     * Detach the current peripheral.
     *
     * @return Whether the peripheral changed
     */
    public boolean detach() {
        if (peripheral == null) return false;
        peripheral = null;
        name = null;
        return true;
    }

    @Nullable
    public String getConnectedName() {
        return peripheral != null ? name : null;
    }

    public boolean hasPeripheral() {
        return peripheral != null;
    }

    public void extendMap(Map<String, IPeripheral> peripherals) {
        if (peripheral != null && name != null) peripherals.put(name, peripheral);
    }

    public Map<String, IPeripheral> toMap() {
<<<<<<< HEAD
        return peripheral == null || name == null ? Map.of() : Map.of(name, peripheral);
=======
        return peripheral == null ? Map.of() : Map.of(type + "_" + id, peripheral);
    }

    public void write(ValueOutput tag, String suffix) {
        if (id >= 0) tag.putInt(NBT_PERIPHERAL_ID + suffix, id);
        if (type != null) tag.putString(NBT_PERIPHERAL_TYPE + suffix, type);
    }

    public void read(ValueInput tag, String suffix) {
        id = tag.getIntOr(NBT_PERIPHERAL_ID + suffix, -1);
        type = tag.getString(NBT_PERIPHERAL_TYPE + suffix).orElse(null);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Nullable
    private IPeripheral getPeripheralFrom(Level world, BlockPos pos, Direction direction) {
        var offset = pos.relative(direction);

        if (world.getBlockState(offset).is(CCPolyglotTags.Blocks.PERIPHERAL_HUB_IGNORE)) return null;

        var peripheral = peripherals.get(direction);
        return peripheral instanceof WiredModemPeripheral ? null : peripheral;
    }
}
