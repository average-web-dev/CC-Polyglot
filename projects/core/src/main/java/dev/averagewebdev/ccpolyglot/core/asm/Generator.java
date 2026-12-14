// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.google.common.primitives.Primitives;
import com.google.common.reflect.TypeToken;
import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShape;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShift;
import dev.averagewebdev.ccpolyglot.core.util.Constraints;
import dev.averagewebdev.ccpolyglot.core.util.ScriptUtil;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Function;

/**
 * The underlying generator for {@link ScriptFunction}-annotated methods.
 * <p>
 * The constructor {@link Generator#Generator(List, Function, Function)} takes in the type of interface to generate
 * (i.e. {@link ApiMethod}), the context arguments for this function (in the case of {@link ApiMethod}, this will just
 * be {@link IContext}), a factory function (which invokes a method handle), and a "wrapper" function to lift a
 * function to execute on the main thread.
 * <p>
 * For each input function, the generator then fabricates a {@link MethodHandle} which performs the argument validation,
 * and then calls the factory function to convert it to the desired interface.
 *
 * @param <T> The type of the interface the generated classes implement.
 */
final class Generator<T> {
    private static final Logger LOG = LoggerFactory.getLogger(Generator.class);
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    private static final MethodHandle METHOD_RESULT_OF_VOID, METHOD_RESULT_OF_ONE, METHOD_RESULT_OF_OPTIONAL;

    private static final Map<Class<?>, ArgMethods> argMethods;
    private static final MethodHandle ARG_GET_OBJECT, ARG_GET_VALUE, ARG_GET_ENUM, ARG_OPT_ENUM, ARG_GET_STRING_COERCED, ARG_GET_BYTES_COERCED;
    private static final MethodHandle ARG_GET_RECORD, ARG_OPT_RECORD, ARG_GET_CALLBACK, ARG_OPT_CALLBACK;
    private static final MethodHandle ARG_GET_LIST, ARG_OPT_LIST;
    private static final MethodHandle UNION_GET, UNION_OPT, LOAD_REST, CHECK, CHECK_NUMBER, RETHROW, REMAP, CHOOSE;
    private static final MethodHandle SHIFT_ARGUMENTS, SHIFT_RESULT, INDEX_ERROR;

    private record ArgMethods(MethodHandle get, MethodHandle opt) {
        private static ArgMethods of(Class<?> type, String name) throws ReflectiveOperationException {
            return new ArgMethods(
                LOOKUP.findVirtual(IArguments.class, "get" + name, MethodType.methodType(type, int.class)),
                LOOKUP.findVirtual(IArguments.class, "opt" + name, MethodType.methodType(Optional.class, int.class))
            );
        }
    }

    static void addArgType(Map<Class<?>, ArgMethods> types, Class<?> type, String name) throws ReflectiveOperationException {
        types.put(type, ArgMethods.of(type, name));
    }

    static {
        try {
            METHOD_RESULT_OF_VOID = LOOKUP.findStatic(MethodResult.class, "of", MethodType.methodType(MethodResult.class));
            METHOD_RESULT_OF_ONE = LOOKUP.findStatic(MethodResult.class, "of", MethodType.methodType(MethodResult.class, Object.class));
            METHOD_RESULT_OF_OPTIONAL = LOOKUP.findStatic(ResultHelpers.class, "ofOptional", MethodType.methodType(MethodResult.class, Optional.class));

            Map<Class<?>, ArgMethods> argMethodMap = new HashMap<>();
            addArgType(argMethodMap, int.class, "Int");
            addArgType(argMethodMap, boolean.class, "Boolean");
            addArgType(argMethodMap, double.class, "Double");
            addArgType(argMethodMap, long.class, "Long");
            addArgType(argMethodMap, Map.class, "Table");
            addArgType(argMethodMap, String.class, "String");
            addArgType(argMethodMap, ByteBuffer.class, "Bytes");
            addArgType(argMethodMap, List.class, "List");
            argMethods = Map.copyOf(argMethodMap);

            ARG_GET_OBJECT = LOOKUP.findVirtual(IArguments.class, "get", MethodType.methodType(Object.class, int.class));
            ARG_GET_VALUE = LOOKUP.findVirtual(IArguments.class, "getValue", MethodType.methodType(ScriptValue.class, int.class));
            ARG_GET_ENUM = LOOKUP.findVirtual(IArguments.class, "getEnum", MethodType.methodType(Enum.class, int.class, Class.class));
            ARG_OPT_ENUM = LOOKUP.findVirtual(IArguments.class, "optEnum", MethodType.methodType(Optional.class, int.class, Class.class));
            ARG_GET_RECORD = LOOKUP.findStatic(Generator.class, "getRecord", MethodType.methodType(Object.class, IArguments.class, int.class, Class.class, Signature.Param.class));
            ARG_OPT_RECORD = LOOKUP.findStatic(Generator.class, "optRecord", MethodType.methodType(Optional.class, IArguments.class, int.class, Class.class, Signature.Param.class));
            ARG_GET_LIST = LOOKUP.findStatic(Generator.class, "getList", MethodType.methodType(Object.class, IArguments.class, int.class, Class.class, Signature.Param.class));
            ARG_OPT_LIST = LOOKUP.findStatic(Generator.class, "optList", MethodType.methodType(Optional.class, IArguments.class, int.class, Class.class, Signature.Param.class));
            ARG_GET_CALLBACK = LOOKUP.findVirtual(IArguments.class, "getCallback", MethodType.methodType(ScriptCallback.class, int.class));
            ARG_OPT_CALLBACK = LOOKUP.findStatic(Generator.class, "optCallback", MethodType.methodType(Optional.class, IArguments.class, int.class));
            UNION_GET = LOOKUP.findVirtual(UnionParam.class, "get", MethodType.methodType(Object.class, IArguments.class, int.class, Signature.Param.class));
            UNION_OPT = LOOKUP.findVirtual(UnionParam.class, "opt", MethodType.methodType(Optional.class, IArguments.class, int.class, Signature.Param.class));
            LOAD_REST = LOOKUP.findStatic(Generator.class, "loadRest", MethodType.methodType(Object.class, IArguments.class, int.class, Class.class, MethodHandle.class, Signature.Param.class));
            CHECK = LOOKUP.findStatic(Generator.class, "check", MethodType.methodType(Object.class, Signature.Param.class, Object.class, IArguments.class));
            CHECK_NUMBER = LOOKUP.findStatic(Generator.class, "checkNumber", MethodType.methodType(Object.class, Signature.Param.class, Class.class, Object.class, IArguments.class));
            RETHROW = LOOKUP.findStatic(Generator.class, "rethrow", MethodType.methodType(Object.class, Signature.Param.class, ScriptException.class, IArguments.class));
            REMAP = LOOKUP.findVirtual(Signature.class, "remap", MethodType.methodType(IArguments.class, IArguments.class));
            CHOOSE = LOOKUP.findStatic(Generator.class, "choose", MethodType.methodType(MethodHandle.class, Signature[].class, MethodHandle[].class, IArguments.class));
            SHIFT_ARGUMENTS = LOOKUP.findStatic(IndexShift.class, "arguments", MethodType.methodType(IArguments.class, IndexShape[].class, IArguments.class));
            SHIFT_RESULT = LOOKUP.findStatic(IndexShift.class, "result", MethodType.methodType(MethodResult.class, IndexShape.class, MethodResult.class, IArguments.class));
            INDEX_ERROR = LOOKUP.findStatic(Generator.class, "indexError", MethodType.methodType(Object.class, ScriptException.class));

            // Create a new Coerced<>(args.getStringCoerced(_)) function.
            var mkCoerced = LOOKUP.findConstructor(Coerced.class, MethodType.methodType(void.class, Object.class));
            ARG_GET_STRING_COERCED = MethodHandles.filterReturnValue(
                setReturn(LOOKUP.findVirtual(IArguments.class, "getStringCoerced", MethodType.methodType(String.class, int.class)), Object.class),
                mkCoerced
            );
            ARG_GET_BYTES_COERCED = MethodHandles.filterReturnValue(
                setReturn(LOOKUP.findVirtual(IArguments.class, "getBytesCoerced", MethodType.methodType(ByteBuffer.class, int.class)), Object.class),
                mkCoerced
            );
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private final List<Class<?>> context;
    private final List<Class<?>> contextWithArguments;
    private final MethodHandle argumentGetter;
    private final List<MethodHandle> contextGetters;

    private final Function<MethodHandle, T> factory;
    private final Function<T, T> wrap;

    private final LoadingCache<Method, Optional<Candidate>> instanceCandidates = CacheBuilder
        .newBuilder()
        .build(CacheLoader.from(catching(this::buildInstanceMethod, Optional.empty())));

    private final LoadingCache<GenericMethod, Optional<Candidate>> genericCandidates = CacheBuilder
        .newBuilder()
        .weakKeys()
        .build(CacheLoader.from(catching(this::buildGenericMethod, Optional.empty())));

    private final LoadingCache<Candidate, T> instances = CacheBuilder
        .newBuilder()
        .weakKeys()
        .build(CacheLoader.from(this::instance));

    /**
     * One {@link ScriptFunction} method, generated: its handle of type {@code (Object, context..., IArguments) ->
     * MethodResult} (before {@link #factory}) and its declared signature.
     */
    record Candidate(Method method, MethodHandle handle, Signature signature, boolean mainThread) {
    }

    Generator(List<Class<?>> context, Function<MethodHandle, T> factory, Function<T, T> wrap) {
        this.context = context;
        this.factory = factory;
        this.wrap = wrap;

        var contextWithArguments = this.contextWithArguments = new ArrayList<>(context.size() + 1);
        contextWithArguments.addAll(context);
        contextWithArguments.add(IArguments.class);

        // Prepare a series of getters of the type (context..., IArguments) -> _ (or some prefix of this), for
        // extracting a single context value.
        argumentGetter = MethodHandles.dropArguments(MethodHandles.identity(IArguments.class), 0, context);

        var contextGetters = this.contextGetters = new ArrayList<>(context.size());
        for (var i = 0; i < context.size(); i++) {
            var getter = MethodHandles.identity(context.get(i));
            if (i > 0) getter = MethodHandles.dropArguments(getter, 0, contextWithArguments.subList(0, i));
            contextGetters.add(getter);
        }
    }

    Optional<T> getInstanceMethod(Method method) {
        return getInstanceCandidate(method).map(instances::getUnchecked);
    }

    Optional<T> getGenericMethod(GenericMethod method) {
        return getGenericCandidate(method).map(instances::getUnchecked);
    }

    Optional<Candidate> getInstanceCandidate(Method method) {
        return instanceCandidates.getUnchecked(method);
    }

    /**
     * The script argument positions of {@code method}'s {@link Cloned} parameters.
     *
     * @param generic Whether its first parameter is the target of a generic method.
     */
    Set<Integer> clonedArguments(Method method, boolean generic) {
        var parameters = method.getParameters();
        var cloned = new HashSet<Integer>();
        var argument = 0;
        for (var i = generic ? 1 : 0; i < parameters.length; i++) {
            var parameter = parameters[i];
            var type = parameter.getType();
            if (type == IArguments.class || context.contains(type)) continue;
            if (parameter.isAnnotationPresent(Cloned.class)) {
                if (type != ScriptValue.class) {
                    LOG.error("@Cloned parameter {} of {}.{} is no ScriptValue: ignored.", parameter.getName(), method.getDeclaringClass().getName(), method.getName());
                } else {
                    cloned.add(argument);
                }
            }
            argument++;
        }
        return cloned;
    }

    /** The positions of the script arguments of {@code method} that are bytes: {@code ByteBuffer} or {@code Optional<ByteBuffer>}. */
    Set<Integer> bytesArguments(Method method, boolean generic) {
        var parameters = method.getParameters();
        var bytes = new HashSet<Integer>();
        var argument = 0;
        for (var i = generic ? 1 : 0; i < parameters.length; i++) {
            var parameter = parameters[i];
            var type = parameter.getType();
            if (type == IArguments.class || context.contains(type)) continue;
            if (type == ByteBuffer.class || type == Optional.class
                && parameter.getParameterizedType() instanceof ParameterizedType optional
                && optional.getActualTypeArguments()[0] == ByteBuffer.class) {
                bytes.add(argument);
            }
            argument++;
        }
        return bytes;
    }

    Optional<Candidate> getGenericCandidate(GenericMethod method) {
        return genericCandidates.getUnchecked(method);
    }

    private T instance(Candidate candidate) {
        var instance = factory.apply(candidate.handle());
        return candidate.mainThread() ? wrap.apply(instance) : instance;
    }

    /**
     * One method for several Java methods with the same script name (overloads). The candidates are ordered by
     * specificity: one whose accepted types are a subset of another's at every position goes first. A call runs the
     * first candidate whose {@link Signature#mismatch} accepts the arguments; if none does, the candidate that
     * accepted the most leading arguments runs, and so reports the argument error.
     *
     * @throws IllegalArgumentException If two candidates could take the same arguments, or disagree on
     *                                  {@link ScriptFunction#mainThread()}.
     */
    T overloads(String name, List<Candidate> candidates) {
        var mainThread = candidates.getFirst().mainThread();
        for (var candidate : candidates) {
            if (candidate.mainThread() != mainThread) {
                throw new IllegalArgumentException("Overloads of " + name + " disagree on mainThread");
            }
        }
        var ordered = order(name, candidates);
        var type = ordered.getFirst().handle().type();
        var signatures = ordered.stream().map(Candidate::signature).toArray(Signature[]::new);
        var handles = ordered.stream().map(c -> c.handle().asType(type)).toArray(MethodHandle[]::new);

        // (Object, context..., IArguments) -> MethodHandle, choosing the candidate to call.
        var chooser = MethodHandles.insertArguments(CHOOSE, 0, signatures, handles);
        chooser = MethodHandles.dropArguments(chooser, 0, type.parameterList().subList(0, type.parameterCount() - 1));
        var dispatcher = MethodHandles.foldArguments(MethodHandles.exactInvoker(type), chooser);

        var instance = factory.apply(dispatcher);
        return mainThread ? wrap.apply(instance) : instance;
    }

    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static MethodHandle choose(Signature[] signatures, MethodHandle[] handles, IArguments args) throws ScriptException {
        var best = 0;
        var depth = -1;
        var mismatches = new int[signatures.length];
        for (var i = 0; i < signatures.length; i++) {
            var mismatch = mismatches[i] = signatures[i].mismatch(args);
            if (mismatch < 0) return handles[i];
            if (mismatch > depth) {
                depth = mismatch;
                best = i;
            }
        }
        var merged = mergedTypeError(signatures, mismatches, depth, args);
        if (merged != null) throw merged;
        return handles[best];
    }

    /**
     * The type error for arguments no overload takes, when every overload that got furthest stops at the same
     * parameter (by name): what any of them takes there is expected. {@code null} where they disagree, so the furthest
     * overload reports the error itself.
     */
    private static @Nullable ScriptException mergedTypeError(Signature[] signatures, int[] mismatches, int depth, IArguments args) throws ScriptException {
        String name = null;
        var expected = EnumSet.noneOf(ScriptValue.Type.class);
        var any = false;
        for (var i = 0; i < signatures.length; i++) {
            if (mismatches[i] != depth) continue;
            var param = signatures[i].fixedAt(depth);
            if (param == null) return null;
            if (any && !Objects.equals(name, param.name)) return null;
            name = param.name;
            any = true;
            expected.addAll(param.expected());
        }
        if (!any) return null;
        return ArgumentError.type(ArgumentError.Position.of(depth, name), expected, args.typeOf(depth));
    }

    /** Order overloads by specificity (see {@link #overloads}); refuse ambiguous ones. */
    private static List<Candidate> order(String name, List<Candidate> candidates) {
        var sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparing(c -> c.signature().toString()));
        var n = sorted.size();
        var before = new boolean[n][n];
        for (var i = 0; i < n; i++) {
            for (var j = i + 1; j < n; j++) {
                var a = sorted.get(i).signature();
                var b = sorted.get(j).signature();
                var width = Math.max(a.width(), b.width()) + 1;
                boolean aInB = true, bInA = true, overlap = true;
                for (var k = 0; k < width; k++) {
                    var sa = a.shapeAt(k);
                    var sb = b.shapeAt(k);
                    if (!sb.containsAll(sa)) aInB = false;
                    if (!sa.containsAll(sb)) bInA = false;
                    if (Collections.disjoint(sa, sb)) overlap = false;
                }
                if (aInB && bInA) throw new IllegalArgumentException("Overloads " + a + " and " + b + " of " + name + " take the same arguments");
                if (aInB) {
                    before[i][j] = true;
                } else if (bInA) {
                    before[j][i] = true;
                } else if (overlap) {
                    throw new IllegalArgumentException("Overloads " + a + " and " + b + " of " + name + " are ambiguous");
                }
            }
        }

        var out = new ArrayList<Candidate>(n);
        var done = new boolean[n];
        while (out.size() < n) {
            for (var i = 0; i < n; i++) {
                if (done[i]) continue;
                var ready = true;
                for (var j = 0; j < n; j++) {
                    if (!done[j] && before[j][i]) {
                        ready = false;
                        break;
                    }
                }
                if (ready) {
                    done[i] = true;
                    out.add(sorted.get(i));
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Check if a {@link ScriptFunction}-annotated method can be used in this context.
     *
     * @param method The method to check.
     * @return Whether the method is valid.
     */
    private boolean checkMethod(Method method) {
        if (method.isBridge()) {
            LOG.debug("Skipping bridge script Method {}.{}", method.getDeclaringClass().getName(), method.getName());
            return false;
        }

        // Check we don't throw additional exceptions.
        var exceptions = method.getExceptionTypes();
        for (var exception : exceptions) {
            if (exception != ScriptException.class) {
                GenerationProblems.report(method, "it may not throw " + exception.getName() + ", only ScriptException");
                return false;
            }
        }

        // Instance methods must be final - this prevents them being overridden and potentially exposed twice.
        var modifiers = method.getModifiers();
        if (!Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers) && !Modifier.isFinal(method.getDeclaringClass().getModifiers())) {
            LOG.warn("Script Method {}.{} should be final.", method.getDeclaringClass().getName(), method.getName());
        }

        return true;
    }

    private Optional<Candidate> buildInstanceMethod(Method method) {
        if (!checkMethod(method)) return Optional.empty();

        var handle = tryUnreflect(method);
        if (handle == null) return Optional.empty();

        return build(method, handle, Arrays.asList(method.getGenericParameterTypes()), Arrays.asList(method.getParameters()));
    }

    private Optional<Candidate> buildGenericMethod(GenericMethod method) {
        if (!checkMethod(method.method)) return Optional.empty();

        var handle = tryUnreflect(method.method);
        if (handle == null) return Optional.empty();

        var types = Arrays.asList(method.method.getGenericParameterTypes());
        var parameters = Arrays.asList(method.method.getParameters());
        return build(
            method.method,
            Modifier.isStatic(method.method.getModifiers()) ? handle : handle.bindTo(method.source),
            types.subList(1, types.size()), // Drop the instance argument.
            parameters.subList(1, parameters.size())
        );
    }

    private Optional<Candidate> build(Method method, MethodHandle handle, List<Type> types, List<Parameter> parameters) {
        LOG.debug("Generating method wrapper for {}.{}.", method.getDeclaringClass().getName(), method.getName());

        var annotation = method.getAnnotation(ScriptFunction.class);
        var built = buildMethodHandle(method, handle, types, parameters);
        if (built == null) return Optional.empty();
        return Optional.of(new Candidate(method, built.handle(), built.signature(), annotation.mainThread()));
    }

    private record Built(MethodHandle handle, Signature signature) {
    }

    /**
     * Convert the given handle from type {@code (target, args...) -> ret} to {@code (Object, context..., IArguments) -> MethodResult},
     * inserting calls to {@link IArguments}'s getters, and wrapping the result with {@link MethodResult#of()}.
     *
     * @param method         The original method, for error reporting.
     * @param handle         The method handle to wrap.
     * @param parameterTypes The generic parameter types to this method. This should have the same type as the {@code handle}.
     * @param parameters     The parameters, for their names and annotations.
     * @return The wrapped method handle and its signature.
     */
    private @Nullable Built buildMethodHandle(Method method, MethodHandle handle, List<Type> parameterTypes, List<Parameter> parameters) {
        if (handle.type().parameterCount() != parameterTypes.size() + 1) {
            throw new IllegalArgumentException("Argument lists are mismatched");
        }

        // We start off with a method handle of type (target, args...) -> _. We then append the context and IArguments
        // to the end, leaving a handle with type (target, args..., context..., IArguments) -> _.
        handle = MethodHandles.dropArguments(handle, handle.type().parameterCount(), contextWithArguments);

        // Then for each argument, generate a method handle of type (context..., IArguments) -> _, which is used to
        // extract this argument.
        var argCount = 0;
        var fixed = new ArrayList<Signature.Param>();
        // Where the @Index arguments are, by script argument position.
        var shapes = new ArrayList<@Nullable IndexShape>();
        Signature.Param rest = null;
        List<MethodHandle> argSelectors = new ArrayList<>(parameterTypes.size());
        for (var i = 0; i < parameterTypes.size(); i++) {
            var paramType = parameterTypes.get(i);
            var parameter = parameters.get(i);
            var paramClass = Reflect.getRawType(method, paramType, true);
            if (paramClass == null) return null;

            // We first generate a method handle of type (context..., IArguments) -> _, which is used to extract this
            // argument.
            MethodHandle argSelector;
            if (paramClass == IArguments.class) {
                argSelector = argumentGetter;
                // The method reads the arguments itself: anything goes from here on.
                rest = new Signature.Param(argCount, null, Signature.ANY, false, true, null, null);
            } else {
                var idx = context.indexOf(paramClass);
                if (idx >= 0) {
                    argSelector = contextGetters.get(idx);
                } else {
                    var isRest = method.isVarArgs() && i == parameterTypes.size() - 1;
                    var param = describe(method, parameter, paramClass, paramType, argCount, isRest);
                    if (param == null) return null;
                    if (isRest) {
                        rest = param;
                    } else {
                        if (rest != null) {
                            GenerationProblems.report(method, "it has parameters after its IArguments");
                            return null;
                        }
                        fixed.add(param);
                    }
                    var selector = isRest
                        ? loadRest(method, paramClass.getComponentType(), argCount, param)
                        : loadArg(method, paramClass, paramType, argCount, param);
                    if (selector == null) return null;
                    selector = checked(selector, isRest ? null : integerTarget(method, paramClass, paramType, param), param);
                    var shape = isRest ? null : IndexShape.of(parameter, parameter.getAnnotatedType());
                    if (shape != null) {
                        while (shapes.size() < argCount) shapes.add(null);
                        shapes.add(shape);
                        // A range error of an index says so: another language shows its bounds shifted.
                        selector = MethodHandles.catchException(selector, ScriptException.class, setReturn(INDEX_ERROR, selector.type().returnType()));
                    }
                    argCount++;
                    argSelector = MethodHandles.filterReturnValue(argumentGetter, setReturn(selector, paramClass));
                }
            }

            argSelectors.add(argSelector);
        }

        // Fold over the original method's arguments, excluding the target in reverse. For each argument, we reduce
        // a method of type (target, args..., arg_n, context..., IArguments) -> _ to (target, args..., context..., IArguments) -> _
        // until eventually we've flattened the whole list.
        for (var i = parameterTypes.size() - 1; i >= 0; i--) {
            handle = MethodHandles.foldArguments(handle, i + 1, argSelectors.get(i));
        }

        // Indices reach the native counted from 0 (after the arguments are remapped below, which runs first).
        if (!shapes.isEmpty()) {
            var shifter = MethodHandles.insertArguments(SHIFT_ARGUMENTS, 0, (Object) shapes.toArray(new IndexShape[0]));
            handle = MethodHandles.filterArguments(handle, handle.type().parameterCount() - 1, shifter);
        }

        var signature = new Signature(method.getDeclaringClass().getSimpleName() + "." + method.getName(), fixed, rest);
        // Skippable parameters: every getter reads the arguments as the signature places them.
        if (signature.remaps) {
            handle = MethodHandles.filterArguments(handle, handle.type().parameterCount() - 1, REMAP.bindTo(signature));
        }

        // Then cast the target to Object, so it's compatible with the desired type.
        handle = handle.asType(handle.type().changeParameterType(0, Object.class));

        // Finally wrap the returned value into a MethodResult.
        var type = handle.type();
        var ret = type.returnType();
        MethodHandle result;
        if (ret == MethodResult.class) {
            result = handle;
        } else if (ret == void.class) {
            result = MethodHandles.filterReturnValue(handle, METHOD_RESULT_OF_VOID);
        } else if (ret == Optional.class) {
            // An empty Optional is no result, as void.
            result = MethodHandles.filterReturnValue(handle, METHOD_RESULT_OF_OPTIONAL);
        } else {
            // Every other return — including Object[], List and Map — is a single value. toJs renders arrays and
            // collections as one JS array, so there is no "multiple return values" collapse.
            result = MethodHandles.filterReturnValue(handle.asType(type.changeReturnType(Object.class)), METHOD_RESULT_OF_ONE);
        }

        // Indices in the result count from the calling language's base.
        var resultShape = IndexShape.ofResult(method);
        if (resultShape != null) {
            var shifter = MethodHandles.insertArguments(SHIFT_RESULT, 0, resultShape);
            var params = result.type().parameterList();
            shifter = MethodHandles.dropArguments(shifter, 1, params.subList(0, params.size() - 1));
            result = MethodHandles.foldArguments(shifter, result);
        }
        return new Built(result, signature);
    }

    /** The declared shape of one script parameter, or {@code null} if its type is not supported. */
    private static Signature.@Nullable Param describe(
        Method method, Parameter parameter, Class<?> type, Type generic, int position, boolean rest
    ) {
        var name = parameter.isNamePresent() ? parameter.getName() : null;
        var skippable = parameter.isAnnotationPresent(Skippable.class);
        if (skippable && type != Optional.class) {
            GenerationProblems.report(method, "the @Skippable parameter " + name + " must be an Optional");
            return null;
        }

        var optional = type == Optional.class;
        Class<?> inner = type;
        if (rest) {
            inner = type.getComponentType();
        } else if (optional) {
            inner = Reflect.getRawType(method, TypeToken.of(generic).resolveType(Reflect.OPTIONAL_IN).getType(), true);
            if (inner == null) return null;
        }

        Set<ScriptValue.Type> accepts;
        if (inner == Coerced.class || inner == Object.class || inner == ScriptValue.class) {
            accepts = Signature.ANY;
        } else if (inner == ScriptCallback.class) {
            accepts = EnumSet.of(ScriptValue.Type.FUNCTION);
        } else if (isUnion(inner)) {
            accepts = UnionParam.of(inner).shape();
        } else {
            accepts = UnionParam.shapeOf(inner);
        }
        if (optional) {
            accepts = EnumSet.copyOf(accepts);
            accepts.add(ScriptValue.Type.NOTHING);
        }
        return new Signature.Param(position, name, Collections.unmodifiableSet(accepts), skippable, rest,
            Constraints.of(parameter), inner.isEnum() ? inner : null);
    }

    /** Wrap a getter with the parameter's constraints and its argument errors (see {@link Signature.Param#enrich}). */
    private static MethodHandle checked(MethodHandle selector, @Nullable Class<?> integerTarget, Signature.Param param) {
        if (param.constraints != null) {
            var check = integerTarget != null
                ? MethodHandles.insertArguments(CHECK_NUMBER, 0, param, integerTarget)
                : MethodHandles.insertArguments(CHECK, 0, param);
            selector = MethodHandles.foldArguments(check, setReturn(selector, Object.class));
        }
        var handler = MethodHandles.insertArguments(RETHROW, 0, param);
        return MethodHandles.catchException(selector, ScriptException.class, setReturn(handler, selector.type().returnType()));
    }

    /**
     * The integer type ({@link Integer} or {@link Long}) of a parameter whose number constraints are checked before
     * it is converted (it is read as a {@code double}), or {@code null}.
     */
    private static @Nullable Class<?> integerTarget(Method method, Class<?> paramClass, Type generic, Signature.Param param) {
        if (param.constraints == null || !param.constraints.numeric()) return null;
        var inner = paramClass == Optional.class
            ? Reflect.getRawType(method, TypeToken.of(generic).resolveType(Reflect.OPTIONAL_IN).getType(), true)
            : paramClass;
        if (inner == null) return null;
        var wrapped = Primitives.wrap(inner);
        return wrapped == Integer.class || wrapped == Long.class ? wrapped : null;
    }

    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static @Nullable Object check(Signature.Param param, @Nullable Object value, IArguments args) throws ScriptException {
        Objects.requireNonNull(param.constraints).check(param.at(args), value);
        return value;
    }

    /** Check a number read as a {@code double}, then convert it to the parameter's integer type. */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static @Nullable Object checkNumber(Signature.Param param, Class<?> target, @Nullable Object value, IArguments args) throws ScriptException {
        Objects.requireNonNull(param.constraints).check(param.at(args), value);
        if (value instanceof Optional<?> optional) return optional.map(n -> toInteger((Number) n, target));
        return value == null ? null : toInteger((Number) value, target);
    }

    private static Object toInteger(Number number, Class<?> target) {
        return target == Integer.class ? (Object) (int) number.longValue() : (Object) number.longValue();
    }

    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Object indexError(ScriptException e) throws ScriptException {
        throw IndexShift.indexError(e);
    }

    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Object rethrow(Signature.Param param, ScriptException e, IArguments args) throws ScriptException {
        throw param.enrich(e, args);
    }

    private @Nullable MethodHandle loadArg(Member method, Class<?> argType, Type genericArg, int argIndex, Signature.Param param) {
        if (argType == Coerced.class) {
            var klass = Reflect.getRawType(method, TypeToken.of(genericArg).resolveType(Reflect.COERCED_IN).getType(), false);
            if (klass == null) return null;

            if (klass == String.class) return MethodHandles.insertArguments(ARG_GET_STRING_COERCED, 1, argIndex);
            if (klass == ByteBuffer.class) return MethodHandles.insertArguments(ARG_GET_BYTES_COERCED, 1, argIndex);
        }

        // A callback's type argument only describes the value it is called with.
        if (argType == ScriptCallback.class) return MethodHandles.insertArguments(ARG_GET_CALLBACK, 1, argIndex);

        var numeric = param.constraints != null && param.constraints.numeric();

        if (argType == Optional.class) {
            var optType = Reflect.getRawType(method, TypeToken.of(genericArg).resolveType(Reflect.OPTIONAL_IN).getType(), true);
            if (optType == null) return null;

            if (optType == ScriptCallback.class) return MethodHandles.insertArguments(ARG_OPT_CALLBACK, 1, argIndex);
            if (isUnion(optType)) {
                return MethodHandles.insertArguments(UNION_OPT.bindTo(UnionParam.of(optType)), 1, argIndex, param);
            }

            if (Enum.class.isAssignableFrom(optType) && optType != Enum.class) {
                return MethodHandles.insertArguments(ARG_OPT_ENUM, 1, argIndex, optType);
            }

            if (optType.isRecord()) return MethodHandles.insertArguments(ARG_OPT_RECORD, 1, argIndex, optType, param);

            if (optType == List.class) {
                var element = listElement(method, TypeToken.of(genericArg).resolveType(Reflect.OPTIONAL_IN).getType());
                if (element == null) return null;
                if (element != Object.class) return MethodHandles.insertArguments(ARG_OPT_LIST, 1, argIndex, element, param);
            }

            if (Reflect.getRawType(method, TypeToken.of(genericArg).resolveType(Reflect.OPTIONAL_IN).getType(), false) == null) return null;
            var unwrapped = Primitives.unwrap(optType);
            if (numeric && (unwrapped == int.class || unwrapped == long.class)) unwrapped = double.class;
            var getter = argMethods.get(unwrapped);
            if (getter != null) return MethodHandles.insertArguments(getter.opt(), 1, argIndex);
        }

        if (isUnion(argType)) {
            return MethodHandles.insertArguments(UNION_GET.bindTo(UnionParam.of(argType)), 1, argIndex, param);
        }

        if (Enum.class.isAssignableFrom(argType) && argType != Enum.class) {
            return setReturn(MethodHandles.insertArguments(ARG_GET_ENUM, 1, argIndex, argType), argType);
        }

        if (argType == Object.class) return MethodHandles.insertArguments(ARG_GET_OBJECT, 1, argIndex);
        if (argType == ScriptValue.class) return MethodHandles.insertArguments(ARG_GET_VALUE, 1, argIndex);

        // Coerce a table into a record, reading each component by name (see #getRecord).
        if (argType.isRecord()) {
            return setReturn(MethodHandles.insertArguments(ARG_GET_RECORD, 1, argIndex, argType, param), argType);
        }

        if (argType == List.class) {
            var element = listElement(method, genericArg);
            if (element == null) return null;
            if (element != Object.class) {
                return setReturn(MethodHandles.insertArguments(ARG_GET_LIST, 1, argIndex, element, param), argType);
            }
        }

        // Check we don't have a non-wildcard generic.
        if (Reflect.getRawType(method, genericArg, false) == null) return null;

        var unwrapped = Primitives.unwrap(argType);
        if (numeric && (unwrapped == int.class || unwrapped == long.class)) unwrapped = double.class;
        var getter = argMethods.get(unwrapped);
        if (getter != null) return MethodHandles.insertArguments(getter.get(), 1, argIndex);

        GenerationProblems.report(method, "unknown parameter type " + argType.getName());
        return null;
    }

    /**
     * The item type of a {@code List<E>} parameter: {@link Object} for {@code List<?>} (the items as they come), or
     * {@code null} (reported) for an item type the arguments cannot be converted to.
     */
    private static @Nullable Class<?> listElement(Member method, Type generic) {
        var element = TypeToken.of(generic).resolveType(Reflect.LIST_IN).getType();
        if (element instanceof WildcardType || element instanceof TypeVariable<?>) return Object.class;
        if (element instanceof Class<?> klass && (klass == String.class || klass == Boolean.class || klass == Integer.class
            || klass == Long.class || klass == Double.class || klass.isRecord() || isUnion(klass))) {
            return klass;
        }
        GenerationProblems.report(method, "a list of " + element.getTypeName()
            + " (take strings, numbers, booleans, records or unions, or List<?>)");
        return null;
    }

    /** Read a list argument, converting each item to {@code element} (see {@link ScriptUtil#convert}). */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Object getList(IArguments arguments, int index, Class<?> element, Signature.Param param) throws ScriptException {
        return items(arguments.getList(index), element, param.at(arguments));
    }

    /** Read an optional list argument: absent/{@code null} is {@link Optional#empty()}, see {@link #getList}. */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Optional<?> optList(IArguments arguments, int index, Class<?> element, Signature.Param param) throws ScriptException {
        var list = arguments.optList(index);
        return list.isPresent() ? Optional.of(items(list.get(), element, param.at(arguments))) : Optional.empty();
    }

    private static List<?> items(List<?> list, Class<?> element, ArgumentError.Position at) throws ScriptException {
        var out = new ArrayList<Object>(list.size());
        for (var i = 0; i < list.size(); i++) out.add(ScriptUtil.convert(list.get(i), element, at.item(i)));
        return List.copyOf(out);
    }

    /** A getter {@code (IArguments, int) -> Object} for one element of a rest parameter, or {@code null}. */
    private static @Nullable MethodHandle elementGetter(Class<?> type) {
        MethodHandle getter;
        if (type == Object.class) {
            getter = ARG_GET_OBJECT;
        } else if (type == ScriptValue.class) {
            getter = ARG_GET_VALUE;
        } else {
            var methods = argMethods.get(Primitives.unwrap(type));
            if (methods == null) return null;
            getter = methods.get();
        }
        return getter.asType(MethodType.methodType(Object.class, IArguments.class, int.class));
    }

    private static @Nullable MethodHandle loadRest(Member method, Class<?> component, int from, Signature.Param param) {
        var element = elementGetter(component);
        if (element == null) {
            GenerationProblems.report(method, "unknown rest parameter type " + component.getName());
            return null;
        }
        return MethodHandles.insertArguments(LOAD_REST, 1, from, component, element, param);
    }

    /** The arguments from {@code from} on, each read by {@code element}, as an array of {@code component}. */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Object loadRest(IArguments args, int from, Class<?> component, MethodHandle element, Signature.Param param) throws ScriptException {
        var count = Math.max(0, args.count() - from);
        var array = Array.newInstance(component, count);
        for (var i = 0; i < count; i++) {
            Object value;
            try {
                value = element.invoke(args, from + i);
            } catch (ScriptException e) {
                var actual = args instanceof Signature.Remapped remapped ? remapped.actual(from + i) : from + i;
                var at = ArgumentError.Position.of(actual, param.name == null ? null : param.name + "[" + i + "]");
                throw param.enrich(e, args, from + i, at);
            } catch (Throwable e) {
                throw ResultHelpers.throwUnchecked(e);
            }
            if (param.constraints != null) {
                var actual = args instanceof Signature.Remapped remapped ? remapped.actual(from + i) : from + i;
                param.constraints.check(ArgumentError.Position.of(actual, param.name == null ? null : param.name + "[" + i + "]"), value);
            }
            Array.set(array, i, value);
        }
        return array;
    }

    /** A union parameter: a sealed interface of records (the value model's own {@link ScriptValue} is not one). */
    private static boolean isUnion(Class<?> type) {
        return type.isSealed() && type.isInterface() && type != ScriptValue.class;
    }

    private static MethodHandle setReturn(MethodHandle handle, Class<?> retTy) {
        return handle.asType(handle.type().changeReturnType(retTy));
    }

    /**
     * Read a record argument from a table, used by {@link #loadArg}. The argument is fetched as a table and each record
     * component is read from it by name (see {@link ScriptUtil#toRecord(Map, Class, ArgumentError.Position)}).
     */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Object getRecord(IArguments arguments, int index, Class<?> type, Signature.Param param) throws ScriptException {
        return ScriptUtil.toRecord(arguments.getTable(index), type, param.at(arguments));
    }

    /** Read an optional record argument: absent/{@code null} is {@link Optional#empty()}, see {@link #getRecord}. */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Optional<?> optRecord(IArguments arguments, int index, Class<?> type, Signature.Param param) throws ScriptException {
        var table = arguments.optTable(index);
        return table.isPresent() ? Optional.of(ScriptUtil.toRecord(table.get(), type, param.at(arguments))) : Optional.empty();
    }

    /** Read an optional callback argument: absent/{@code null} is {@link Optional#empty()}. */
    @SuppressWarnings("UnusedMethod") // Called through a MethodHandle.
    private static Optional<?> optCallback(IArguments arguments, int index) throws ScriptException {
        return arguments.typeOf(index) == ScriptValue.Type.NOTHING ? Optional.empty() : Optional.of(arguments.getCallback(index));
    }

    /**
     * A wrapper over {@link MethodHandles.Lookup#unreflect(Method)} which discards errors.
     *
     * @param method The method to unreflect.
     * @return The resulting handle, or {@code null} if it cannot be unreflected.
     */
    private static @Nullable MethodHandle tryUnreflect(Method method) {
        try {
            method.setAccessible(true);
            return LOOKUP.unreflect(method);
        } catch (SecurityException | InaccessibleObjectException | IllegalAccessException e) {
            GenerationProblems.report(method, "it is not accessible");
            return null;
        }
    }

    @SuppressWarnings("Guava")
    static <T, U> com.google.common.base.Function<T, U> catching(Function<T, U> function, U def) {
        return x -> {
            try {
                return function.apply(x);
            } catch (Exception | LinkageError e) {
                // LinkageError due to possible codegen bugs and NoClassDefFoundError. The latter occurs when fetching
                // methods on a class which references non-existent (i.e. client-only) types.
                LOG.error("Error generating @ScriptFunction for {}", x, e);
                return def;
            }
        };
    }
}
