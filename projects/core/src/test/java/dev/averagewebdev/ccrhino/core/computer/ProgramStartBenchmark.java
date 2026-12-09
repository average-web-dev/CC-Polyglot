// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.function.Function;

/**
 * Phase 18.6: how long bash takes to run a small program, on the real bios and ROM of each engine (a process per program
 * on GraalJS, a job thread on Rhino). Not part of the normal run:
 * {@code CC_RHINO_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*ProgramStartBenchmark*'}; the numbers are in
 * the test's standard output. The harness ticks every 50 ms, as the game does.
 */
@EnabledIfEnvironmentVariable(named = "CC_RHINO_BENCHMARK", matches = "1")
class ProgramStartBenchmark {
    private static final int RUNS = 40;
    private static final int WARMUP_BATCHES = 8;
    private static final int BATCHES = 7;

    private static String measure(String label, Function<MemoryMount, TerminalHarness> boot, String program) {
        var mount = new MemoryMount().addFile("t.js", """
            const { defineCommand } = require('util');
            const command = defineCommand({ name: 't', description: 'A small program' });
            exports.main = function (argv) {
                command.parse(argv);
                console.log('ran');
                require('probe').record(Date.now());
            };
            """).addFile("e.mjs", """
            require('probe').record(Date.now());
            """).addFile("t.mjs", """
            import { defineCommand } from 'util';
            const command = defineCommand({ name: 't', description: 'A small program' });
            export function main(argv) {
                command.parse(argv);
                console.log('ran');
                require('probe').record(Date.now());
            }
            """);
        try (var h = boot.apply(mount)) {
            h.waitFor("the prompt", x -> x.line(x.cursorY()).equals("/ $"), 400);
            h.enter(("/" + program + "; ").repeat(10).trim());
            h.waitForProbe(10);
            // Warm up, then the median of several batches: a single batch varied by a third between runs.
            var perProgram = new ArrayList<Double>();
            for (var batch = 0; batch < WARMUP_BATCHES + BATCHES; batch++) {
                var before = h.probe().size();
                h.paste(("/" + program + "; ").repeat(RUNS).trim() + "\n");
                h.waitFor(RUNS + " runs", x -> x.probe().size() >= before + RUNS, 4000);
                var times = h.probe().subList(before, before + RUNS);
                var first = ((Number) times.getFirst()).longValue();
                var last = ((Number) times.getLast()).longValue();
                if (batch >= WARMUP_BATCHES) perProgram.add((last - first) / (double) (RUNS - 1));
            }
            Collections.sort(perProgram);
            return "%-22s %5.1f ms per program (median of %d batches of %d, after %d)".formatted(
                label, perProgram.get(BATCHES / 2), BATCHES, RUNS, WARMUP_BATCHES);
        }
    }

    @Test
    void program_start_in_bash() {
        var rhino = measure("Rhino, CommonJS", TerminalHarness::boot, "t.js");
        var graal = measure("GraalJS, CommonJS", TerminalHarness::bootGraal, "t.js");
        var graalEsm = measure("GraalJS, ES module", TerminalHarness::bootGraal, "t.mjs");
        var graalEmpty = measure("GraalJS, nearly empty", TerminalHarness::bootGraal, "e.mjs");
        System.out.println("Program start in bash (Phase 18.6):\n  " + rhino + "\n  " + graal + "\n  " + graalEsm + "\n  " + graalEmpty);
    }
}
