// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.core.methods.PeripheralMethod;

/**
 * A {@link PeripheralMethod} along with the method's target.
 */
final class SaturatedMethod {
    private final Object target;
    private final String name;
    private final PeripheralMethod method;

    SaturatedMethod(Object target, String name, PeripheralMethod method) {
        this.target = target;
        this.name = name;
        this.method = method;
    }

    MethodResult apply(IContext context, IComputerAccess computer, IArguments args) throws ScriptException {
        return method.apply(target, context, computer, args);
    }

    String getName() {
        return name;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (!(obj instanceof SaturatedMethod other)) return false;

        return method == other.method && target.equals(other.target);
    }

    @Override
    public int hashCode() {
        return 31 * target.hashCode() + method.hashCode();
    }
}
