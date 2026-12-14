// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions.PocketActionRegistration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PocketActionsTest {
    private final PocketActions actions = new PocketActions();

    @Test
    void holderEndingFreesTheAction() throws ScriptException {
        actions.register(10, 1, "Map", false);
        assertEquals(new PocketActionRegistration(1, "Map", false, 10, true), actions.active(1));

        actions.ended(10);
        assertNull(actions.active(1));
        actions.register(11, 1, "Other", false);
        assertEquals(11, actions.active(1).pid());
    }

    @Test
    void heldActionIsBusy() throws ScriptException {
        actions.register(10, 2, "Map", false);
        assertCode("EBUSY", () -> actions.register(11, 2, "Other", false));

        actions.register(10, 2, "Map again", false);
        assertEquals("Map again", actions.active(2).label());
    }

    @Test
    void fallbackComesBack() throws ScriptException {
        actions.register(5, 1, "Open inventory", true);
        actions.register(10, 1, "Map", false);
        assertEquals(10, actions.active(1).pid());
        assertEquals(List.of(
            new PocketActionRegistration(1, "Map", false, 10, true),
            new PocketActionRegistration(1, "Open inventory", true, 5, false)
        ), actions.list());

        actions.ended(10);
        assertEquals(new PocketActionRegistration(1, "Open inventory", true, 5, true), actions.active(1));
    }

    @Test
    void fallbackWaitsUnderANormalHolder() throws ScriptException {
        actions.register(10, 1, "Map", false);
        actions.register(5, 1, "Open inventory", true);
        assertEquals(10, actions.active(1).pid());
        assertCode("EBUSY", () -> actions.register(6, 1, "Another fallback", true));

        assertTrue(actions.unregister(10, 1));
        assertEquals(5, actions.active(1).pid());
    }

    @Test
    void switchingKindKeepsOneRegistration() throws ScriptException {
        actions.register(10, 3, "Map", false);
        actions.register(10, 3, "Map", true);
        assertEquals(List.of(new PocketActionRegistration(3, "Map", true, 10, true)), actions.list());
    }

    @Test
    void onlyTheHolderUnregisters() throws ScriptException {
        assertFalse(actions.unregister(10, 4), "Nothing to give up");

        actions.register(10, 4, "Map", false);
        assertCode("EPERM", () -> actions.unregister(11, 4));
        assertTrue(actions.unregister(10, 4));
        assertNull(actions.active(4));
    }

    @Test
    void clearDropsEverything() throws ScriptException {
        actions.register(10, 1, "Map", false);
        actions.register(5, 2, "Open inventory", true);
        actions.clear();
        assertEquals(List.of(), actions.list());
    }

    private static void assertCode(String code, Executable action) {
        var error = assertThrows(ScriptException.class, action);
        assertEquals(code, error.getError().code());
    }
}
