// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;

/**
 * A script function associated with some peripheral.
 * <p>
 * This interface is not typically implemented yourself, but instead generated from a {@link ScriptFunction}-annotated
 * method.
 *
 * @see NamedMethod
 * @see IPeripheral
 */
@FunctionalInterface
public interface PeripheralMethod {
    /**
     * Apply this method.
     *
     * @param target   The object instance that this method targets.
     * @param context  The script context for this function call.
     * @param computer The interface to the computer that is making the call.
     * @param args     The call's arguments, as they came: the generated method checks and converts them by its
     *                 declared signature (the transport of a call, not something a method reads itself).
     * @return The return call of this function.
     * @throws ScriptException Thrown by the underlying method call.
     * @see IDynamicPeripheral#callMethod(IComputerAccess, IContext, int, IArguments)
     */
    MethodResult apply(Object target, IContext context, IComputerAccess computer, IArguments args) throws ScriptException;
}
