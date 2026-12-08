// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.methods;

import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccrhino.api.peripheral.PeripheralType;
import org.jspecify.annotations.Nullable;

/**
 * A method generated from a {@link ScriptFunction}.
 *
 * @param name        The name of this method.
 * @param method      The underlying method implementation.
 * @param nonYielding If this method is guaranteed to never yield, and will always return a
 *                    {@linkplain MethodResult#of(Object...) basic result}.
 * @param genericType The peripheral type of this method. This is only set if this is a method on a
 *                    {@link GenericPeripheral}.
 * @param <T>         The type of method, either a {@link ApiMethod} or {@link PeripheralMethod}.
 */
public record NamedMethod<T>(String name, T method, boolean nonYielding, @Nullable PeripheralType genericType) {
}
