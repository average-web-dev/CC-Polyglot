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
 * Methods annotated with {@link ScriptFunction} must be public final instance methods (or, on a
 * {@link GenericSource}, public static methods whose first parameter is the target). Their Java parameters are
 * the function's <strong>declared signature</strong>: the arguments are checked and converted before the method
 * runs, each language binding words a bad argument its own way (JavaScript: Node's {@code ERR_INVALID_ARG_TYPE},
 * {@code ERR_INVALID_ARG_VALUE}, {@code ERR_OUT_OF_RANGE}, naming the parameter), and the type declarations of the
 * scripting languages are generated from the same signature. Build with {@code javac -parameters} so the names are
 * known; without it errors say {@code #1}, {@code #2}, …
 *
 * <ul>
 *   <li>Context, not arguments: {@link IContext}, and {@link IComputerAccess} on an {@link IPeripheral}.</li>
 *   <li>Values: {@code int}, {@code long}, {@code double}, {@code boolean} (and their boxes), {@link String},
 *   {@link java.nio.ByteBuffer} (binary data, or a string as Latin-1), {@link java.util.List} (an array),
 *   {@link Map} (an object), an enum (its constant's name, case-insensitive), a record (an object, read component by
 *   component; {@link org.jspecify.annotations.Nullable @Nullable} components may be missing; mark an options bag
 *   with {@link ScriptOptions}), {@link dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue} or
 *   {@link Object} (any value, e.g. a payload that is passed on).</li>
 *   <li>{@link Optional Optional&lt;T&gt;}: may be left out (absent, {@code undefined} and {@code null} are empty).
 *   {@link Skippable @Skippable} makes an optional parameter in the middle skippable: the next argument then fills
 *   the next parameter.</li>
 *   <li>A union: a sealed interface whose permitted records are the variants. A {@link Wraps @Wraps} record takes a
 *   bare value of its one component's type, any other record an object; the argument's type picks the variant
 *   ({@code string | options}, {@code string | binary data}). Record components may be unions too.</li>
 *   <li>Varargs ({@code String... path}): the rest of the arguments, each checked as one value.</li>
 *   <li>{@link ScriptCallback ScriptCallback&lt;T&gt;}: a script function native code calls once, later, from any
 *   thread.</li>
 *   <li>Constraints on parameters and record components:
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range @Range} (a finite number, within bounds if
 *   given),
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued @IntegerValued},
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf @OneOf},
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.NonEmpty @NonEmpty},
 *   {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.MaxLength @MaxLength}. A check the annotations
 *   cannot express (a bound that depends on state, such as an inventory's size) throws an {@link ArgumentError}
 *   itself.</li>
 * </ul>
 * <p>
 * <strong>Overloads.</strong> Several methods with one script name (give the others {@code @ScriptFunction("name")})
 * are one function: the arguments pick the most specific method that takes them. Two that take the same arguments,
 * or overlap without one being narrower, are refused (logged, the name is left out).
 * <p>
 * <strong>{@link IArguments}</strong> is only for a function that passes its arguments on unchanged without reading
 * them itself (the computer's {@code peripheral.call} forwards a device method's arguments). Its arguments are then
 * unchecked and untyped; {@link IDynamicObject} and
 * {@link dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral} receive them the same way.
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
