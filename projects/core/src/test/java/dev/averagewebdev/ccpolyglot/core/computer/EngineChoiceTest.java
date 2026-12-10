// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A computer chooses its JavaScript engine (the {@code engine} program, {@code system.setEngine}); the choice is read
 * at every boot. GraalJS is the only engine left (Phase 18.7b): {@code rhino} is refused, and a computer that chose it
 * boots GraalJS.
 */
class EngineChoiceTest {
    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '/ $' prompt", x -> x.line(x.cursorY()).equals("/ $"), 400);
    }

    @Test
    void a_computer_chooses_graaljs_or_the_default() {
        var engine = new AtomicReference<@Nullable String>();
        try (var h = TerminalHarness.bootChoosingEngine(new MemoryMount(), engine)) {
            waitForPrompt(h);
            h.enter("engine");
            h.waitForText("running: graaljs");
            h.waitForText("next boot: graaljs (the server's default)");
            waitForPrompt(h);

            h.enter("clear; engine graaljs");
            h.waitForText("This computer boots with graaljs.");
            assertEquals("graaljs", engine.get());
            waitForPrompt(h);

            h.enter("clear; engine rhino");
            h.waitForText("engine:");
            waitForPrompt(h);
            assertEquals("graaljs", engine.get(), "rhino is not a choice");

            h.enter("clear; engine default");
            h.waitForText("This computer boots with graaljs.");
            waitForPrompt(h);
            assertNull(engine.get());
        }
    }

    @Test
    void a_computer_that_chose_rhino_boots_graaljs() {
        var engine = new AtomicReference<@Nullable String>(MachineEngines.RHINO);
        try (var h = TerminalHarness.bootChoosingEngine(new MemoryMount(), engine)) {
            waitForPrompt(h);
            h.enter("engine");
            h.waitForText("running: graaljs");
            h.waitForText("next boot: graaljs (the server's default)");
            waitForPrompt(h);
        }
    }
}
