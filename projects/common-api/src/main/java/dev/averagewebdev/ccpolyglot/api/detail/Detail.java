// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.detail;

import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The details of an object as scripts see them: the fields of an {@link OpenFields} record, plus the fields other
 * mods' {@link DetailProvider}s add. A script sees one object; a component that is {@code null} is left out.
 * <p>
 * Providers write their fields into this map. The record's fields can be read but not replaced or removed: such a
 * write is ignored (and logged once per field).
 *
 * @param <R> The record with the fields every such object has.
 */
public final class Detail<R extends Record> extends ScriptObject<String, Object> {
    private static final Logger LOG = LoggerFactory.getLogger(Detail.class);
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private final R fields;
    private final Set<String> own = new HashSet<>();

    public Detail(R fields) {
        this.fields = fields;
        for (var component : fields.getClass().getRecordComponents()) {
            Object value;
            try {
                var accessor = component.getAccessor();
                if (!accessor.canAccess(fields)) accessor.trySetAccessible();
                value = accessor.invoke(fields);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read record component " + component, e);
            }
            own.add(component.getName());
            if (value != null) super.put(component.getName(), value);
        }
    }

    /**
     * The record with the fields every such object has.
     *
     * @return The record.
     */
    public R fields() {
        return fields;
    }

    @Override
    public @Nullable Object put(String key, Object value) {
        if (own.contains(key)) {
            ignored(key);
            return get(key);
        }
        return super.put(key, value);
    }

    @Override
    public @Nullable Object remove(Object key) {
        if (key instanceof String name && own.contains(name)) {
            ignored(name);
            return get(name);
        }
        return super.remove(key);
    }

    private void ignored(String key) {
        if (WARNED.add(fields.getClass().getName() + "." + key)) {
            LOG.warn("A detail provider tried to change the field {} of {}, which only the details themselves set", key, fields.getClass().getSimpleName());
        }
    }
}
