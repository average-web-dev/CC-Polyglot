// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.util.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The script parameters of one {@link ScriptFunction} method, as declared: what each accepts (neutral types), its
 * name, whether it may be absent or left out ({@link Skippable}), and a rest parameter. Used to choose between
 * overloads, to place {@link Skippable} arguments and to word argument errors.
 */
final class Signature {
    static final Set<ScriptValue.Type> ANY = Collections.unmodifiableSet(EnumSet.allOf(ScriptValue.Type.class));

    /** One script parameter. */
    static final class Param {
        final int position;
        final @Nullable String name;
        final Set<ScriptValue.Type> accepts;
        final boolean skippable;
        final boolean rest;
        final @Nullable Constraints constraints;
        final @Nullable Class<?> enumType;

        Param(int position, @Nullable String name, Set<ScriptValue.Type> accepts, boolean skippable, boolean rest,
              @Nullable Constraints constraints, @Nullable Class<?> enumType) {
            this.position = position;
            this.name = name;
            this.accepts = accepts;
            this.skippable = skippable;
            this.rest = rest;
            this.constraints = constraints;
            this.enumType = enumType;
        }

        boolean accepts(ScriptValue.Type type) {
            return accepts.contains(type);
        }

        /** The types this parameter takes, without "nothing". */
        Set<ScriptValue.Type> expected() {
            var expected = EnumSet.noneOf(ScriptValue.Type.class);
            for (var type : accepts) if (type != ScriptValue.Type.NOTHING) expected.add(type);
            return expected;
        }

        int actualIndex(IArguments args) {
            return args instanceof Remapped remapped ? remapped.actual(position) : position;
        }

        ArgumentError.Position at(IArguments args) {
            return ArgumentError.Position.of(actualIndex(args), name);
        }

        /**
         * Turn an error of an argument getter ({@link IArguments#getString} &amp; co., without a name) into an
         * {@link ArgumentError} at this parameter. Errors that already name their position, and other errors, stay.
         */
        ScriptException enrich(ScriptException e, IArguments args) {
            return enrich(e, args, position, at(args));
        }

        /** {@link #enrich(ScriptException, IArguments)} for the value at {@code index} of {@code args}, placed at {@code at}. */
        ScriptException enrich(ScriptException e, IArguments args, int index, ArgumentError.Position at) {
            var error = e.getError();
            if (error.fields().containsKey("name")) return e;
            try {
                return switch (error.kind()) {
                    case ARGUMENT_TYPE -> {
                        var actual = args.typeOf(index);
                        // The right type, but not finite: the integer getters refuse NaN and infinities.
                        yield accepts(actual)
                            ? ArgumentError.range(at, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, true)
                            : ArgumentError.type(at, expected(), actual);
                    }
                    case ARGUMENT_VALUE -> enumType == null ? e : ArgumentError.value(at, "must be one of: " +
                        Arrays.stream(enumType.getEnumConstants())
                            .map(c -> "'" + ((Enum<?>) c).name().toLowerCase(Locale.ROOT) + "'")
                            .collect(Collectors.joining(", ")));
                    default -> e;
                };
            } catch (ScriptException other) {
                return other;
            }
        }

        @Override
        public String toString() {
            return (rest ? "..." : "") + (name == null ? "#" + (position + 1) : name) + ": " + accepts;
        }
    }

    final String method;
    final List<Param> fixed;
    final @Nullable Param rest;
    final boolean remaps;

    Signature(String method, List<Param> fixed, @Nullable Param rest) {
        this.method = method;
        this.fixed = List.copyOf(fixed);
        this.rest = rest;
        remaps = fixed.stream().anyMatch(p -> p.skippable);
    }

    /** What a call may pass at {@code index}: anything past the declared parameters is ignored. */
    Set<ScriptValue.Type> shapeAt(int index) {
        if (index < fixed.size()) return fixed.get(index).accepts;
        return rest != null ? rest.accepts : ANY;
    }

    /**
     * The fixed parameter that argument {@code index} fills, or {@code null} where that depends on the arguments
     * ({@link Skippable} parameters) or the index is past them.
     */
    @Nullable Param fixedAt(int index) {
        return !remaps && index < fixed.size() ? fixed.get(index) : null;
    }

    /** The number of positions {@link #shapeAt} describes. */
    int width() {
        return fixed.size() + (rest != null ? 1 : 0);
    }

    /** Whether the parameter after {@code index} (fixed or rest) takes {@code type}. */
    private boolean nextAccepts(int index, ScriptValue.Type type) {
        if (index + 1 < fixed.size()) return fixed.get(index + 1).accepts(type);
        return rest != null && rest.accepts(type);
    }

    private boolean skips(int index, ScriptValue.Type type) {
        var param = fixed.get(index);
        return param.skippable && type != ScriptValue.Type.NOTHING && !param.accepts(type) && nextAccepts(index, type);
    }

    /**
     * Check the arguments' types against this signature (no conversion beyond {@link IArguments#typeOf}).
     *
     * @return {@code -1} if they fit, else the index of the first argument that does not.
     */
    int mismatch(IArguments args) throws ScriptException {
        var cursor = 0;
        for (var i = 0; i < fixed.size(); i++) {
            var type = args.typeOf(cursor);
            if (skips(i, type)) continue;
            if (!fixed.get(i).accepts(type)) return cursor;
            cursor++;
        }
        if (rest != null) {
            for (var count = args.count(); cursor < count; cursor++) {
                if (!rest.accepts(args.typeOf(cursor))) return cursor;
            }
        }
        return -1;
    }

    /** The arguments as this signature's parameters see them: {@link Skippable} ones left out where they do not fit. */
    IArguments remap(IArguments args) throws ScriptException {
        var map = new int[fixed.size()];
        var cursor = 0;
        for (var i = 0; i < fixed.size(); i++) {
            if (skips(i, args.typeOf(cursor))) {
                map[i] = -1;
            } else {
                map[i] = cursor++;
            }
        }
        return new Remapped(args, map, cursor);
    }

    @Override
    public String toString() {
        var params = new ArrayList<String>();
        for (var p : fixed) params.add(p.toString());
        if (rest != null) params.add(rest.toString());
        return method + "(" + String.join(", ", params) + ")";
    }

    /**
     * The arguments seen through a {@link Signature} with {@link Skippable} parameters: position {@code i} of the
     * fixed parameters is argument {@code map[i]} ({@code -1}: left out); the rest follows the last one used.
     */
    static final class Remapped implements IArguments {
        private final IArguments args;
        private final int[] map;
        private final int restStart;

        Remapped(IArguments args, int[] map, int restStart) {
            this.args = args;
            this.map = map;
            this.restStart = restStart;
        }

        /** The index in the original arguments of parameter position {@code index}, or {@code -1}. */
        int actual(int index) {
            return index < map.length ? map[index] : restStart + index - map.length;
        }

        @Override
        public int count() {
            return map.length + Math.max(0, args.count() - restStart);
        }

        @Override
        public @Nullable Object get(int index) throws ScriptException {
            var actual = actual(index);
            return actual < 0 ? null : args.get(actual);
        }

        @Override
        public String getType(int index) {
            var actual = actual(index);
            return actual < 0 ? args.getType(args.count()) : args.getType(actual);
        }

        @Override
        public ScriptValue.Type typeOf(int index) throws ScriptException {
            var actual = actual(index);
            return actual < 0 ? ScriptValue.Type.NOTHING : args.typeOf(actual);
        }

        @Override
        public ScriptValue getValue(int index) throws ScriptException {
            var actual = actual(index);
            return actual < 0 ? ScriptValue.from(null) : args.getValue(actual);
        }

        @Override
        public ScriptCallback<Object> getCallback(int index) throws ScriptException {
            var actual = actual(index);
            if (actual < 0) throw ScriptValues.badArgumentOf(this, index, "function");
            return args.getCallback(actual);
        }

        @Override
        public IArguments drop(int count) {
            throw new UnsupportedOperationException("Cannot drop remapped arguments");
        }

        @Override
        public void escapes() throws ScriptException {
            args.escapes();
        }
    }
}
