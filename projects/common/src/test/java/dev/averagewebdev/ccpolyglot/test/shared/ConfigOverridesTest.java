// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.shared;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigOverridesTest {
    private final ConfigOverrides overrides = new ConfigOverrides();
    private int option = 50;

    private Runnable set(int value) {
        return overrides.override("option", () -> option, v -> option = v, value);
    }

    @Test
    void theOriginalComesBackAfterTheLastOverride() {
        // Two tests of one batch: the one that started second ends last (the leak of 2026-12-15).
        var first = set(8000);
        var second = set(8000);
        assertEquals(8000, option);

        first.run();
        assertEquals(8000, option, "The second test still runs");
        second.run();
        assertEquals(50, option);
    }

    @Test
    void restoringTwiceCountsOnce() {
        var first = set(100);
        var second = set(100);
        first.run();
        first.run();
        assertEquals(100, option);
        second.run();
        assertEquals(50, option);
    }

    @Test
    void anotherValueAtTheSameTimeFails() {
        var first = set(100);
        assertThrows(IllegalStateException.class, () -> set(200));
        first.run();
        assertEquals(50, option);

        set(200).run();
        assertEquals(50, option, "Afterwards the option is free again");
    }
}
