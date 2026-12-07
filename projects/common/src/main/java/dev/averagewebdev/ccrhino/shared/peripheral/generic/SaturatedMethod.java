// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.peripheral.generic;

import dev.averagewebdev.ccrhino.api.scripting.IArguments;
import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccrhino.core.methods.PeripheralMethod;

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
