// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.util;

import dev.averagewebdev.ccrhino.test.shared.WithMinecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

@WithMinecraft
public class IDAssignerTest {
    @TempDir
    Path dir;

    private DimensionDataStorage storage() throws IOException {
        var data = Files.createDirectories(dir.resolve("data"));
        return new DimensionDataStorage(data.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
    }

    @Test
    public void countsEachKind() throws IOException {
        var storage = storage();
        var ids = new IDAssigner(dir.resolve("cc_rhino"), () -> storage);

        assertEquals(0, ids.getNextId(IDAssigner.COMPUTER));
        assertEquals(1, ids.getNextId(IDAssigner.COMPUTER));
        assertEquals(0, ids.getNextId("peripheral.monitor"));
        assertEquals(2, ids.getNextId(IDAssigner.COMPUTER));
        assertEquals(1, ids.getNextId("peripheral.monitor"));
    }

    @Test
    public void survivesReload() throws IOException {
        var storage = storage();
        var ids = new IDAssigner(dir.resolve("cc_rhino"), () -> storage);
        ids.getNextId(IDAssigner.COMPUTER);
        ids.getNextId("peripheral.speaker");
        storage.save();

        var reloaded = storage();
        var again = new IDAssigner(dir.resolve("cc_rhino"), () -> reloaded);
        assertEquals(1, again.getNextId(IDAssigner.COMPUTER));
        assertEquals(1, again.getNextId("peripheral.speaker"));
    }

    @Test
    public void skipsExistingFolders() throws IOException {
        var root = dir.resolve("cc_rhino");
        Files.createDirectories(root.resolve("computer/0"));
        Files.createDirectories(root.resolve("computer/1"));
        Files.createDirectories(root.resolve("computer/3"));
        Files.createDirectories(root.resolve("computer/disk/0"));

        var storage = storage();
        var ids = new IDAssigner(root, () -> storage);
        assertEquals(2, ids.getNextId(IDAssigner.COMPUTER));
        assertEquals(4, ids.getNextId(IDAssigner.COMPUTER));
        assertEquals(1, ids.getNextId("computer/disk"));
    }
}
