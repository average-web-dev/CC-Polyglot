// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test.shared;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Config options set for the duration of a test. Tests of one batch run at the same time, so several may set the same
 * option: the original value is kept from the first and restored once the last of them ends. They must agree on the
 * value, as an option has one value at a time.
 */
public final class ConfigOverrides {
    private record Active(Object original, Object value, int count) {
    }

    private final Map<Object, Active> active = new HashMap<>();

    /**
     * Set an option until the returned action runs.
     *
     * @param key    The option, the same object for every override of it.
     * @param getter Reads the option.
     * @param setter Writes the option.
     * @param value  The value for the test.
     * @param <T>    The option's type.
     * @return Restores the option once no other override of it is active; running it again does nothing.
     * @throws IllegalStateException If another test has set the option to a different value.
     */
    public <T> Runnable override(Object key, Supplier<T> getter, Consumer<T> setter, T value) {
        var current = active.get(key);
        if (current == null) {
            active.put(key, new Active(getter.get(), value, 1));
            setter.accept(value);
        } else if (Objects.equals(current.value(), value)) {
            active.put(key, new Active(current.original(), value, current.count() + 1));
        } else {
            throw new IllegalStateException(
                "The option " + key + " is set to " + current.value() + " by another test of this batch; give the test with " + value + " a batch of its own"
            );
        }

        var restored = new boolean[1];
        return () -> {
            if (restored[0]) return;
            restored[0] = true;
            var entry = active.get(key);
            if (entry.count() > 1) {
                active.put(key, new Active(entry.original(), entry.value(), entry.count() - 1));
            } else {
                active.remove(key);
                @SuppressWarnings("unchecked") var original = (T) entry.original();
                setter.accept(original);
            }
        };
    }
}
