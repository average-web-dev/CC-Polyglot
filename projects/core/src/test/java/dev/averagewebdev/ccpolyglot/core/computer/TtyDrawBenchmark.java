// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.Set;

/**
 * Native pipe writes and time per frame of the ROM's drawing code through a TTY write stream (#57): a vi redraw,
 * {@code image.drawImage}, {@code Term.tabulate} ({@code stdio/draw-bench.ts}). Not part of the normal run:
 * {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*TtyDrawBenchmark*' -PnoCoverage --rerun}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class TtyDrawBenchmark {
    private static final int MAX_TICKS = 2000;

    @Test
    void frames() throws IOException {
        var mount = new MemoryMount()
            .addFile("prelude.js", resource("prelude.js"))
            .addFile("test.js", resource("draw-bench.js"));
        try {
            ComputerBootstrap.run(mount, x -> {
            }, MAX_TICKS);
        } finally {
            System.out.print(read(mount, "progress.txt"));
        }
        System.out.print(read(mount, "bench.txt"));
    }

    private static String read(MemoryMount mount, String path) throws IOException {
        if (!mount.exists(path)) return "";
        try (var file = mount.openFile(path, Set.of(StandardOpenOption.READ))) {
            var buffer = ByteBuffer.allocate((int) file.size());
            while (buffer.hasRemaining() && file.read(buffer) >= 0) {
                // read it all
            }
            return new String(buffer.array(), StandardCharsets.UTF_8);
        }
    }

    private static String resource(String name) {
        try (var stream = TtyDrawBenchmark.class.getClassLoader().getResourceAsStream(ComputerBootstrap.fixtures() + "/stdio/" + name)) {
            return new String(Objects.requireNonNull(stream, name).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
