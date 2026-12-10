// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.standalone;

import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerEnvironment;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.WritableFileMount;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * The {@link ComputerEnvironment} for our standalone emulator.
 */
public class StandaloneComputerEnvironment implements ComputerEnvironment {
    private static final Logger LOG = LoggerFactory.getLogger(StandaloneComputerEnvironment.class);

    @Nullable
    private final Path root;

    public StandaloneComputerEnvironment(@Nullable Path root) {
        this.root = root;
    }

    @Override
    public int getDay() {
        return 0;
    }

    @Override
    public double getTimeOfDay() {
        return 0;
    }

    @Override
    public WritableMount createRootMount() {
        if (root == null) {
            LOG.info("Creating in-memory mount.");
            return new MemoryMount();
        } else {
            LOG.info("Creating mount at {}.", root);
            return new WritableFileMount(root.toFile(), 1_000_000L);
        }
    }

    @Override
    public MetricsObserver getMetrics() {
        return MetricsObserver.discard();
    }
}
