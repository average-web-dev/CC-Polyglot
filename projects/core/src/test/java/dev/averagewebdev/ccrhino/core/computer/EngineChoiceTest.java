// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A computer chooses its JavaScript engine (the {@code engine} program, {@code system.setEngine}); the choice is read
 * at every boot, so the computer boots the other engine's build of the bios and ROM after a reboot.
 */
class EngineChoiceTest {
    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '/ $' prompt", x -> x.line(x.cursorY()).equals("/ $"), 400);
    }

    /** Run {@code line}, which reboots the computer, and wait for the new boot's prompt (its consoles are new TTYs). */
    private static void rebootWith(TerminalHarness h, String line) {
        var before = h.computer().getScreen().visible().tty().id();
        h.enter(line);
        h.waitFor("the reboot", x -> x.computer().getScreen().visible().tty().id() != before, 400);
        waitForPrompt(h);
    }

    @Test
    void a_computer_switches_engines_on_reboot() {
        var engine = new AtomicReference<@Nullable String>();
        try (var h = TerminalHarness.bootChoosingEngine(new MemoryMount(), engine)) {
            waitForPrompt(h);
            h.enter("engine");
            h.waitForText("running: rhino");
            h.waitForText("next boot: rhino (the server's default)");
            waitForPrompt(h);

            h.enter("engine graaljs");
            h.waitForText("boots with graaljs");
            assertEquals("graaljs", engine.get());
            waitForPrompt(h);

            h.enter("clear; engine -r");
            h.waitForText("running: rhino");
            waitForPrompt(h);
            rebootWith(h, "reboot");
            h.enter("clear; engine");
            h.waitForText("running: graaljs");
            h.waitForText("next boot: graaljs");
            waitForPrompt(h);

            h.enter("clear; engine nashorn");
            h.waitForText("engine:");
            waitForPrompt(h);

            rebootWith(h, "engine default -r");
            assertNull(engine.get());
            h.enter("clear; engine");
            h.waitForText("running: rhino");
        }
    }
}
