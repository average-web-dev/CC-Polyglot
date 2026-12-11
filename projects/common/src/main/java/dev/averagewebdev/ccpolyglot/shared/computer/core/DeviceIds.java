// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.util.IDAssigner;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The ids of devices (peripherals), like the ids of computers and disks: {@code monitor_3}, {@code speaker_0}.
 * <p>
 * An id is {@code type + "_" + n}, with {@code n} from the {@code peripheral.<type>} counter of {@link IDAssigner}.
 * Every device also has a random UUID, kept next to its id ({@link Stored}), like a Linux file system's UUID. Both are
 * made the first time a computer attaches the device (directly or through a wired network) and are stored with the
 * device:
 * <ul>
 *     <li>a block's id in its block entity, as a data attachment ({@link PlatformHelper#getDeviceIds(BlockEntity)}),
 *     ours and other mods' alike: saved with the block, gone when the block is broken (a placed block gets a new id).
 *     A multi-block monitor's id is on its origin and follows the monitor when it merges or splits
 *     ({@link #move(BlockEntity, BlockEntity)});</li>
 *     <li>a turtle or pocket upgrade's id in the upgrade data of its side ({@link ModRegistry.DataComponents#DEVICE_ID}),
 *     so it stays with the turtle or pocket computer (also as an item), and is dropped when the upgrade is unequipped.</li>
 * </ul>
 * A device with nowhere to keep an id (no block entity, not an upgrade) gets one for as long as the server runs.
 * <p>
 * Copying a block with its data (a structure, Ctrl + pick block) copies its id too: the block that asks for it while
 * another loaded block holds it gets a new one.
 */
public final class DeviceIds {
    /**
     * A device's id and UUID, as stored with the device.
     *
     * @param id   The id ({@code monitor_3}).
     * @param uuid The UUID.
     */
    public record Stored(String id, UUID uuid) {
        public static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Stored::id),
            UUIDUtil.STRING_CODEC.fieldOf("uuid").forGetter(Stored::uuid)
        ).apply(i, Stored::new));

        public static final StreamCodec<ByteBuf, Stored> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Stored::id,
            UUIDUtil.STREAM_CODEC, Stored::uuid,
            Stored::new
        );

        static Stored create(String id) {
            return new Stored(id, UUID.randomUUID());
        }
    }

    /** What a block entity stores: device type → id and UUID. */
    public static final Codec<Map<String, Stored>> CODEC = Codec.unboundedMap(Codec.STRING, Stored.CODEC);

    private final IDAssigner assigner;
    private final Map<String, WeakReference<BlockEntity>> holders = new HashMap<>();
    private final Map<String, Stored> transientIds = new HashMap<>();
    /** The UUID of every id handed out or read while the server runs, for {@link #uuidOf(String)}. */
    private final Map<String, UUID> uuids = new HashMap<>();

    DeviceIds(IDAssigner assigner) {
        this.assigner = assigner;
    }

    /**
     * The block entity that keeps the id of a device with this target ({@link IPeripheral#getTarget()}): the target
     * itself, or the origin of a multi-block monitor.
     *
     * @param target The device's target.
     * @return The block entity, or {@code null} if the target is not a block entity in a level.
     */
    public static @Nullable BlockEntity holderOf(@Nullable Object target) {
        if (target instanceof MonitorBlockEntity monitor) {
            var level = monitor.getLevel();
            if (level == null) return null;
            return level.getBlockEntity(monitor.getOriginPos()) instanceof MonitorBlockEntity origin ? origin : monitor;
        }
        return target instanceof BlockEntity entity && entity.getLevel() != null ? entity : null;
    }

    /**
     * The id of a device kept in a block entity, made and stored on first use.
     *
     * @param holder The block entity ({@link #holderOf(Object)}).
     * @param type   The device's type.
     * @return The device's id.
     */
    public synchronized String blockId(BlockEntity holder, String type) {
        var stored = PlatformHelper.get().getDeviceIds(holder);
        var existing = stored == null ? null : stored.get(type);
        if (existing != null && claim(existing.id(), holder)) return remember(existing);

        var device = Stored.create(newId(type));
        var ids = stored == null ? new HashMap<String, Stored>() : new HashMap<>(stored);
        ids.put(type, device);
        PlatformHelper.get().setDeviceIds(holder, Map.copyOf(ids));
        claim(device.id(), holder);
        return remember(device);
    }

    /**
     * Move the ids of one block entity to another: a monitor's origin to the new origin after a merge, a moved turtle.
     *
     * @param from The block entity holding the ids, which loses them.
     * @param to   The block entity taking them over.
     */
    public synchronized void move(BlockEntity from, BlockEntity to) {
        if (from == to) return;
        var ids = PlatformHelper.get().getDeviceIds(from);
        PlatformHelper.get().setDeviceIds(from, null);
        PlatformHelper.get().setDeviceIds(to, ids);
        if (ids != null) for (var device : ids.values()) holders.put(device.id(), new WeakReference<>(to));
    }

    /**
     * Drop the ids of a block entity, so it gets new ones when it is attached again (a monitor that stopped being an
     * origin).
     *
     * @param holder The block entity.
     */
    public synchronized void forget(BlockEntity holder) {
        var ids = PlatformHelper.get().getDeviceIds(holder);
        if (ids == null) return;
        PlatformHelper.get().setDeviceIds(holder, null);
        for (var device : ids.values()) {
            var ref = holders.get(device.id());
            if (ref != null && ref.get() == holder) holders.remove(device.id());
        }
    }

    /**
     * The id of a turtle or pocket upgrade, kept in its upgrade data. A stored id is kept while it names one of the
     * device's types, so an equipped item keeps the {@code turtle_equipment_<n>} it had before its type became the
     * item's id.
     *
     * @param data   The upgrade data.
     * @param device The device.
     * @param update Stores new upgrade data (with the id) on the turtle or pocket computer.
     * @return The device's id.
     */
    public synchronized String upgradeId(DataComponentPatch data, IPeripheral device, Consumer<DataComponentPatch> update) {
        var stored = data.get(ModRegistry.DataComponents.DEVICE_ID.get());
        var existing = stored == null ? null : stored.orElse(null);
        if (existing != null && namesType(existing.id(), device)) return remember(existing);

        var created = Stored.create(newId(device.getType()));
        var map = PatchedDataComponentMap.fromPatch(DataComponentMap.EMPTY, data);
        map.set(ModRegistry.DataComponents.DEVICE_ID.get(), created);
        update.accept(map.asPatch());
        return remember(created);
    }

    static boolean namesType(String id, IPeripheral device) {
        if (id.startsWith(device.getType() + "_")) return true;
        for (var type : device.getAdditionalTypes()) {
            if (id.startsWith(type + "_")) return true;
        }
        return false;
    }

    /**
     * The id of a device with nowhere to store it, the same until the server stops.
     *
     * @param key  Where the device is ({@link #blockKey(Level, BlockPos)}, {@link #computerKey(int, String)}).
     * @param type The device's type.
     * @return The device's id.
     */
    public synchronized String transientId(String key, String type) {
        return remember(transientIds.computeIfAbsent(key + "|" + type, k -> Stored.create(newId(type))));
    }

    /**
     * The UUID of a device whose id was handed out or read while the server runs.
     *
     * @param id The device's id.
     * @return Its UUID, or {@code null} if the id is unknown.
     */
    public synchronized @Nullable UUID uuidOf(String id) {
        return uuids.get(id);
    }

    private String remember(Stored device) {
        uuids.put(device.id(), device.uuid());
        return device.id();
    }

    public static String blockKey(Level level, BlockPos pos) {
        return level.dimension().location() + "|" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public static String computerKey(int computerId, String side) {
        return "computer/" + computerId + "|" + side;
    }

    private String newId(String type) {
        return type + "_" + assigner.getNextId("peripheral." + type);
    }

    /** Whether {@code holder} may use {@code id}: no other loaded block entity holds it. */
    private boolean claim(String id, BlockEntity holder) {
        var ref = holders.get(id);
        var other = ref == null ? null : ref.get();
        if (other != null && other != holder && !other.isRemoved()) return false;
        holders.put(id, new WeakReference<>(holder));
        return true;
    }
}
