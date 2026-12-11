// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectSource;
import org.jetbrains.annotations.VisibleForTesting;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;

import static dev.averagewebdev.ccpolyglot.core.asm.Generator.catching;

final class MethodSupplierImpl<T> implements MethodSupplier<T> {
    private static final Logger LOG = LoggerFactory.getLogger(MethodSupplierImpl.class);

    private final List<GenericMethod> genericMethods;
    private final Generator<T> generator;
    private final IntCache<T> dynamic;
    private final Function<Object, String[]> dynamicMethods;

    private final ClassValue<List<NamedMethod<T>>> classCache = new ClassValue<>() {
        private final Function<Class<?>, List<NamedMethod<T>>> getter = catching(MethodSupplierImpl.this::getMethodsImpl, List.of());

        @Override
        protected List<NamedMethod<T>> computeValue(Class<?> type) {
            return getter.apply(type);
        }
    };

    MethodSupplierImpl(
        List<GenericMethod> genericMethods,
        Generator<T> generator,
        IntCache<T> dynamic,
        Function<Object, String[]> dynamicMethods
    ) {
        this.genericMethods = genericMethods;
        this.generator = generator;
        this.dynamic = dynamic;
        this.dynamicMethods = dynamicMethods;
    }

    @Override
    public boolean forEachSelfMethod(Object object, UntargetedConsumer<T> consumer) {
        var methods = getMethods(object.getClass());
        for (var method : methods) consumer.accept(method.name(), method.method(), method);

        var dynamicMethods = this.dynamicMethods.apply(object);
        if (dynamicMethods != null) {
            for (var i = 0; i < dynamicMethods.length; i++) consumer.accept(dynamicMethods[i], dynamic.get(i), null);
        }

        return !methods.isEmpty() || dynamicMethods != null;
    }

    @Override
    public boolean forEachMethod(Object object, TargetedConsumer<T> consumer) {
        var methods = getMethods(object.getClass());
        for (var method : methods) consumer.accept(object, method.name(), method.method(), method);

        var hasMethods = !methods.isEmpty();

        if (object instanceof ObjectSource source) {
            for (var extra : source.getExtra()) {
                var extraMethods = getMethods(extra.getClass());
                if (!extraMethods.isEmpty()) hasMethods = true;
                for (var method : extraMethods) consumer.accept(extra, method.name(), method.method(), method);
            }
        }

        var dynamicMethods = this.dynamicMethods.apply(object);
        if (dynamicMethods != null) {
            hasMethods = true;
            for (var i = 0; i < dynamicMethods.length; i++) {
                consumer.accept(object, dynamicMethods[i], dynamic.get(i), null);
            }
        }

        return hasMethods;
    }

    @VisibleForTesting
    List<NamedMethod<T>> getMethods(Class<?> klass) {
        return classCache.get(klass);
    }

    /**
     * The {@link ScriptFunction}s of {@code klass} (its instance methods) that were not generated, by script name, with
     * why.
     */
    @VisibleForTesting
    Map<String, String> missing(Class<?> klass) {
        var made = new HashSet<String>();
        for (var method : getMethods(klass)) made.add(method.name());
        var missing = new TreeMap<String, String>();
        for (var method : klass.getMethods()) {
            var annotation = method.getAnnotation(ScriptFunction.class);
            if (annotation == null || Modifier.isStatic(method.getModifiers()) || method.isBridge()) continue;
            var name = canonicalName(method, annotation);
            if (made.contains(name)) continue;
            var reason = GenerationProblems.of(method);
            missing.merge(name, reason != null ? reason : "not generated (see the log)", (a, b) -> a);
        }
        return missing;
    }

    /**
     * The {@link ScriptFunction}s of a generic source that were not generated, by Java name, with why.
     */
    @VisibleForTesting
    Map<String, String> missingGeneric(GenericSource source) {
        var made = new HashSet<Method>();
        GenericMethod.getMethods(source).forEach(method -> {
            if (generator.getGenericCandidate(method).isPresent()) made.add(method.method);
        });
        var missing = new TreeMap<String, String>();
        for (var method : source.getClass().getMethods()) {
            if (!method.isAnnotationPresent(ScriptFunction.class) || method.isBridge() || made.contains(method)) continue;
            var reason = GenerationProblems.of(method);
            missing.merge(method.getName(), reason != null ? reason : "not generated (see the log)", (a, b) -> a);
        }
        return missing;
    }

    /** A {@link ScriptFunction} method found on a class: an instance method, or a generic one. */
    private record Found<T>(Method method, ScriptFunction annotation, @Nullable PeripheralType genericType, boolean generic,
                            Generator.Candidate candidate, Supplier<Optional<T>> single) {
    }

    private List<NamedMethod<T>> getMethodsImpl(Class<?> klass) {
        // Methods by canonical name: several Java methods with one name are overloads of one script function.
        var groups = new LinkedHashMap<String, List<Found<T>>>();

        // Find all methods on the current class
        for (var method : klass.getMethods()) {
            var annotation = method.getAnnotation(ScriptFunction.class);
            if (annotation == null) continue;

            if (Modifier.isStatic(method.getModifiers())) {
                LOG.warn("ScriptFunction method {}.{} should be an instance method.", method.getDeclaringClass(), method.getName());
                continue;
            }

            var candidate = generator.getInstanceCandidate(method).orElse(null);
            if (candidate == null) continue;
            groups.computeIfAbsent(canonicalName(method, annotation), k -> new ArrayList<>())
                .add(new Found<>(method, annotation, null, false, candidate, () -> generator.getInstanceMethod(method)));
        }

        // Inject generic methods
        for (var method : genericMethods) {
            if (!method.target.isAssignableFrom(klass)) continue;

            var candidate = generator.getGenericCandidate(method).orElse(null);
            if (candidate == null) continue;
            groups.computeIfAbsent(canonicalName(method.method, method.annotation), k -> new ArrayList<>())
                .add(new Found<>(method.method, method.annotation, method.peripheralType, true, candidate, () -> generator.getGenericMethod(method)));
        }

        if (groups.isEmpty()) return List.of();
        var methods = new ArrayList<NamedMethod<T>>();
        for (var group : groups.entrySet()) {
            var found = group.getValue();
            var first = found.getFirst();
            T instance;
            if (found.size() == 1) {
                instance = first.single().get().orElse(null);
            } else {
                instance = overloads(klass, group.getKey(), found);
            }
            if (instance == null) continue;

            var simple = !first.annotation().mainThread();
            for (var f : found) if (f.method().getReturnType() == MethodResult.class) simple = false;
            var cloned = new TreeSet<Integer>();
            for (var f : found) cloned.addAll(generator.clonedArguments(f.method(), f.generic()));
            // Bytes only where every overload takes bytes: elsewhere a string may pick another overload.
            var bytes = new TreeSet<>(generator.bytesArguments(first.method(), first.generic()));
            for (var f : found) bytes.retainAll(generator.bytesArguments(f.method(), f.generic()));
            addMethod(methods, first.method(), first.annotation(), first.genericType(), instance, simple, cloned, bytes);
        }

        methods.trimToSize();
        return Collections.unmodifiableList(methods);
    }

    private @Nullable T overloads(Class<?> klass, String name, List<Found<T>> found) {
        var first = found.getFirst();
        for (var f : found) {
            var annotation = f.annotation();
            if (!Arrays.equals(scriptNames(f.method(), annotation), scriptNames(first.method(), first.annotation()))
                || !Arrays.equals(annotation.names(), first.annotation().names())) {
                for (var each : found) GenerationProblems.report(each.method(), "its overloads disagree on their names");
                return null;
            }
        }
        try {
            return generator.overloads(klass.getSimpleName() + "." + name, found.stream().map(Found::candidate).toList());
        } catch (IllegalArgumentException e) {
            for (var each : found) GenerationProblems.report(each.method(), "overloads: " + e.getMessage());
            return null;
        }
    }

    /** The names (canonical name, then aliases) of a function: the method's own name when none are given. */
    private static String[] scriptNames(Method method, ScriptFunction annotation) {
        return annotation.value().length == 0 ? new String[]{ method.getName() } : annotation.value();
    }

    private static String canonicalName(Method method, ScriptFunction annotation) {
        return annotation.value().length == 0 ? method.getName() : annotation.value()[0];
    }

    private void addMethod(
        List<NamedMethod<T>> methods, Method method, ScriptFunction annotation, @Nullable PeripheralType genericType, T instance, boolean isSimple,
        Set<Integer> cloned, Set<Integer> bytes
    ) {
        var names = annotation.value();
        var languages = new HashMap<String, List<String>>();
        for (var override : annotation.names()) {
            if (override.value().length == 0) {
                LOG.error("ScriptFunction {}.{} has no names for language {}.", method.getDeclaringClass().getName(), method.getName(), override.language());
                continue;
            }
            if (languages.put(override.language(), List.of(override.value())) != null) {
                LOG.error("ScriptFunction {}.{} names language {} twice.", method.getDeclaringClass().getName(), method.getName(), override.language());
            }
        }
        if (names.length == 0) {
            methods.add(new NamedMethod<>(method.getName(), instance, isSimple, genericType, languages, cloned, bytes));
        } else {
            for (var name : names) {
                methods.add(new NamedMethod<>(name, instance, isSimple, genericType, languages, cloned, bytes));
            }
        }
    }
}
