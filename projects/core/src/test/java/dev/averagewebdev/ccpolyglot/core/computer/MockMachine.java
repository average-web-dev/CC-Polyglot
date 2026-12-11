// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult;
import org.jspecify.annotations.Nullable;

/**
 * An {@link IMachine} which does no work.
 */
public class MockMachine implements IMachine {
    public static IMachine.Factory factory() {
        return (environment, init) -> new MockMachine();
    }

    @Override
    public MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments) {
        return MachineResult.OK;
    }

    @Override
    public void printExecutionState(StringBuilder out) {
    }

    @Override
    public void close() {
    }
}
