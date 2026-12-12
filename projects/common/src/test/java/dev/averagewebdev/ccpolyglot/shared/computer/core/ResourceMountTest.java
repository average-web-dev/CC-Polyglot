// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.google.common.io.MoreFiles;
import com.google.common.io.RecursiveDeleteOption;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.test.core.CloseScope;
import dev.averagewebdev.ccpolyglot.test.core.filesystem.MountContract;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import net.minecraft.util.Util;
import org.junit.jupiter.api.AfterEach;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

public class ResourceMountTest implements MountContract {
    private final CloseScope toClose = new CloseScope();

    @Override
    public Mount createSkeleton() throws IOException {
        var path = Files.createTempDirectory("cctweaked-test");
        toClose.add(() -> MoreFiles.deleteRecursively(path, RecursiveDeleteOption.ALLOW_INSECURE));

        Files.createDirectories(path.resolve("data/cc_polyglot/rom/dir"));
        try (var writer = Files.newBufferedWriter(path.resolve("data/cc_polyglot/rom/dir/file.lua"))) {
            writer.write("print('testing')");
        }
        Files.newBufferedWriter(path.resolve("data/cc_polyglot/rom/f.lua")).close();

        var manager = new ReloadableResourceManager(PackType.SERVER_DATA);
        var reload = manager.createReload(Util.backgroundExecutor(), Util.backgroundExecutor(), CompletableFuture.completedFuture(Unit.INSTANCE), List.of(
            new PathPackResources(new PackLocationInfo("resources", Component.literal("resources"), PackSource.WORLD, Optional.empty()), path)
        ));

        try {
            reload.done().get();
        } catch (InterruptedException | ExecutionException e) {
            throw new RuntimeException("Failed to load resources", e);
        }

        return new ResourceMount("cc_polyglot", "rom", manager);
    }

    @Override
    public boolean hasFileTimes() {
        return false;
    }

    @AfterEach
    public void after() throws Exception {
        toClose.close();
    }
}
