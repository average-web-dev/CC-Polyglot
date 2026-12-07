// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

public class ComputerTest {
    @Test
    public void testTimeout() {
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
}
