// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.*;

public class ComputerTest {
    @Test
    public void testTimeout() {
        ComputerBootstrap.warmUp();
        assertTimeoutPreemptively(ofSeconds(20), () -> {
            try {
                ComputerBootstrap.run("while (true) {}", ComputerBootstrap.MAX_TIME);
            } catch (AssertionError e) {
                if (e.getMessage().contains("Too long without yielding")) return;
                throw e;
            }

            Assertions.fail("Expected computer to timeout");
        });
    }

    @Test
    public void testDuplicateObjects() {
        class CustomApi implements IComputerAPI {
            @Override
            public String[] getNames() {
                return new String[]{ "custom" };
            }

            @ScriptFunction
            public final Object[] getObjects() {
                return new Object[]{ List.of(), List.of() };
            }
        }

        ComputerBootstrap.run("""
            var objects = require('custom').getObjects();
            assert(objects[0] !== objects[1]);
            """, i -> i.addApi(new CustomApi()), 50);
    }

    /**
     * A start requested just before a shutdown must not turn the computer back on.
     */
    @Test
    public void testTurnOnShutdown() throws InterruptedException {
        var env = new BasicEnvironment();
        var scheduler = new MockComputerScheduler();
        var context = ComputerContext.builder(env).computerScheduler(scheduler).machineFactory(MockMachine.factory()).build();
        try {
            var computer = new Computer(context, env, new Terminal(51, 19, false), 0);

            computer.turnOn();
            computer.tick();
            scheduler.assertDoWork();
            assertTrue(computer.isOn(), "Computer should be on");

            computer.turnOn();
            computer.shutdown();
            scheduler.assertDoWork();
            assertFalse(computer.isOn(), "Computer should be off");

            for (var i = 0; i < 100; i++) computer.tick();
            assertFalse(scheduler.hasWork(), "Computer should not have scheduled any work");
            assertFalse(computer.isOn(), "Computer should still be off");
        } finally {
            context.ensureClosed(5, TimeUnit.SECONDS);
        }
    }
}
