// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.util.IDAssigner;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@WithMinecraft
public class DeviceIdsTest {
    @TempDir
    Path dir;

    private DeviceIds ids;

    @BeforeEach
    public void setup() throws IOException {
        var data = Files.createDirectories(dir.resolve("data"));
        var storage = new DimensionDataStorage(data.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
        ids = new DeviceIds(new IDAssigner(dir.resolve("cc_polyglot"), () -> storage));
    }

    private static BlockEntity block() {
        return new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
    }

    @Test
    public void storesTheIdWithTheBlock() {
        var chest = block();
        var id = ids.blockId(chest, "inventory");
        assertEquals("inventory_0", id);
        var stored = PlatformHelper.get().getDeviceIds(chest).get("inventory");
        assertEquals(id, stored.id());
        assertEquals(stored.uuid(), ids.uuidOf(id), "The UUID is stored next to the id");
        assertEquals(id, ids.blockId(chest, "inventory"), "The same id every time");
        assertEquals(stored, PlatformHelper.get().getDeviceIds(chest).get("inventory"), "and the same UUID");
    }

    @Test
    public void oneIdPerType() {
        var chest = block();
        assertEquals("inventory_0", ids.blockId(chest, "inventory"));
        assertEquals("speaker_0", ids.blockId(chest, "speaker"));
        assertEquals("inventory_0", ids.blockId(chest, "inventory"));
    }

    @Test
    public void blocksNeverShareAnId() {
        assertNotEquals(ids.blockId(block(), "inventory"), ids.blockId(block(), "inventory"));
    }

    @Test
    public void aCopiedIdIsReplaced() {
        var original = block();
        var id = ids.blockId(original, "inventory");

        // A copy of the block's data (a structure, Ctrl + pick block) while the original is loaded.
        var originalIds = PlatformHelper.get().getDeviceIds(original);
        var copy = block();
        PlatformHelper.get().setDeviceIds(copy, originalIds);
        var copyId = ids.blockId(copy, "inventory");
        assertNotEquals(id, copyId);
        assertNotEquals(ids.uuidOf(id), ids.uuidOf(copyId), "The copy gets a new UUID too");
        assertEquals(id, ids.blockId(original, "inventory"));

        // Once the original is gone, the id may be used again: the same block, loaded again.
        original.setRemoved();
        var reloaded = block();
        PlatformHelper.get().setDeviceIds(reloaded, originalIds);
        assertEquals(id, ids.blockId(reloaded, "inventory"));
        assertEquals(originalIds.get("inventory").uuid(), ids.uuidOf(id));
    }

    @Test
    public void moveHandsTheIdOver() {
        var from = block();
        var to = block();
        var id = ids.blockId(from, "monitor");

        ids.move(from, to);
        assertNull(PlatformHelper.get().getDeviceIds(from));
        assertEquals(id, ids.blockId(to, "monitor"), "The new holder keeps the id although the old one is loaded");
        assertNotEquals(id, ids.blockId(from, "monitor"), "The old holder gets a new one");
    }

    @Test
    public void forgetDropsTheIds() {
        var chest = block();
        var id = ids.blockId(chest, "monitor");
        ids.forget(chest);
        assertNull(PlatformHelper.get().getDeviceIds(chest));
        assertNotEquals(id, ids.blockId(chest, "monitor"));
    }

    @Test
    public void transientIdsLastWhileTheServerRuns() {
        var id = ids.transientId(DeviceIds.computerKey(1, "left"), "modem");
        assertEquals(id, ids.transientId(DeviceIds.computerKey(1, "left"), "modem"));
        assertNotEquals(id, ids.transientId(DeviceIds.computerKey(1, "right"), "modem"));
    }
}
