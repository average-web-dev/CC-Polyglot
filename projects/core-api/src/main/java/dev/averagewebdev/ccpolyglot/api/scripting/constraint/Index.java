// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.constraint;

import java.lang.annotation.*;

/**
 * An index or position: counted from 0 in Java and JavaScript, from 1 in Lua. The binding of a language that counts
 * from another base shifts it: an argument by its base down, a result up. Only on integer types.
 * <ul>
 *   <li>A parameter: {@code select(@Index int slot)}; on an {@code Optional}, its value
 *   ({@code @Index Optional<Integer> slot}).</li>
 *   <li>A result: {@code public @Index int getSelectedSlot()}.</li>
 *   <li>A record component, in an argument or a result: {@code record CursorPosition(@Index int x, @Index int y)}; in an
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.Event @Event} record, the event's argument.</li>
 *   <li>Inside a type: {@code List<@Index Integer>}, a map key {@code Map<@Index Integer, ItemDetail>}.</li>
 * </ul>
 * A number without it is never shifted (a count, an id, a colour). Code that reads {@code IArguments} by hand uses
 * {@code IArguments.getIndex} / {@code optIndex} and {@code IArguments.indexBase()} for its results.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE_USE, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD })
public @interface Index {
}
