// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;

import java.lang.annotation.*;
import java.util.Map;
import java.util.Optional;

/**
 * Used to mark a Java function which is callable from scripts.
 * <p>
 * Methods annotated with {@link ScriptFunction} must be public final instance methods. They can have any number of
 * parameters, but they must be of the following types:
 *
 * <ul>
 *   <li>{@link IContext} (and {@link IComputerAccess} if on a {@link IPeripheral})</li>
 *   <li>{@link IArguments}: The arguments supplied to this function.</li>
 *   <li>
 *     Alternatively, one may specify the desired arguments as normal parameters and the argument parsing code will
 *     be generated automatically.
 * <p>
 *     Each parameter must be one of the given types supported by {@link IArguments} (for instance, {@code int} or
 *     {@link Map}). Optional values are supported by accepting a parameter of type {@link Optional}.
 *   </li>
 * </ul>
 * <p>
 * This function may return {@link MethodResult}. However, if you simply return a value (rather than having to yield),
 * you may return {@code void}, a single value (either an object or a primitive like {@code int}) or array of objects.
 * These will be treated the same as {@link MethodResult#of()}, {@link MethodResult#of(Object)} and
 * {@link MethodResult#of(Object...)}. What a value means is declared by the return type, never by a flag for one
 * language:
 * <ul>
 *   <li>{@code void}: no result ({@code undefined} in JavaScript).</li>
 *   <li>A {@code @Nullable} type: {@code null} is a value that says "none" ({@code null} in JavaScript).</li>
 *   <li>{@link Optional}: an empty one is no result, as {@code void} ({@code undefined} in JavaScript).</li>
 *   <li>{@link Outcome}: the result of an action in the world, "done" or "nothing to do".</li>
 * </ul>
 * <p>
 * <strong>Names.</strong> A function has one canonical name, the method's name or the first of {@link #value()}
 * (camelCase); the other values are aliases. Each language binding maps the names onto its language's convention, and
 * {@link #names()} overrides them for one language.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface ScriptFunction {
    /**
     * Explicitly specify the method names of this function. If not given, it uses the name of the annotated method.
     *
     * @return This function's name(s).
     */
    String[] value() default {};

    /**
     * Run this function on the main server thread. This should be specified for any method which interacts with
     * Minecraft in a thread-unsafe manner.
     *
     * @return Whether this function should be run on the main thread.
     * @see IContext#issueMainThreadTask(ScriptTask)
     */
    boolean mainThread() default false;

    /**
     * Names of this function for particular languages, instead of its canonical name and aliases. Each entry is keyed
     * by a language id; languages without an entry use {@link #value()}.
     *
     * @return The per-language names.
     */
    ScriptName[] names() default {};
}
