// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * The JS engines a computer can run on, chosen by the system property {@value #PROPERTY} while there is more than one
 * (Phase 18): {@code rhino} (the default) and {@code graaljs} (Phase 18.2: a GraalJS context per process, see
 * {@code GraalJSMachine}).
 */
public final class MachineEngines {
    private static final Logger LOG = LoggerFactory.getLogger(MachineEngines.class);

    /** The system property naming the engine. */
    public static final String PROPERTY = "cc-rhino.engine";

    /** Mozilla Rhino, one context for every process of a computer. */
    public static final String RHINO = "rhino";

    /** GraalJS, a context and a virtual thread per process. */
    public static final String GRAALJS = "graaljs";

    /** The directory of Rhino's build of the bios and ROM (CommonJS, lowered by babel-preset-rhino). */
    public static final String RHINO_ROM = "js";

    /** The directory of GraalJS's build of the bios and ROM (native ES modules, types stripped only; Phase 18.4). */
    public static final String GRAALJS_ROM = "js-graal";

    /** The GraalJS machine booting GraalJS's build of the bios and ROM (Phase 18.5). */
    private static final IMachine.Factory GRAALJS_FACTORY = new IMachine.Factory() {
        @Override
        public IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
            return GraalJSLoader.create(environment, bios);
        }

        @Override
        public String romDirectory() {
            return GRAALJS_ROM;
        }

        @Override
        public void warmUp() {
            GraalJSLoader.warmUpInBackground();
        }

        @Override
        public String name() {
            return GRAALJS;
        }
    };

    /** The engines a computer can choose ({@link #byName}). */
    public static final List<String> NAMES = List.of(RHINO, GRAALJS);

    private MachineEngines() {
    }

    /**
     * The engine's canonical name, or {@code null} if there is no such engine.
     *
     * @param name An engine's name, in any case.
     * @return One of {@link #NAMES}, or {@code null}.
     */
    public static @Nullable String canonical(@Nullable String name) {
        if (name == null) return null;
        var engine = name.trim().toLowerCase(Locale.ROOT);
        return NAMES.contains(engine) ? engine : null;
    }

    /** The factory of the engine {@value #PROPERTY} names. */
    public static IMachine.Factory selected() {
        return byName(System.getProperty(PROPERTY));
    }

    /** The factory of the engine {@code name} ({@code null}: the default). An unknown name is logged and Rhino used. */
    public static IMachine.Factory byName(@Nullable String name) {
        var engine = name == null || name.isBlank() ? RHINO : name.trim().toLowerCase(Locale.ROOT);
        switch (engine) {
            case RHINO -> {
                return JSMachine::new;
            }
            case GRAALJS -> {
                return GRAALJS_FACTORY;
            }
            default -> {
                LOG.error("Unknown JS engine '{}' ({}); using {}", name, PROPERTY, RHINO);
                return JSMachine::new;
            }
        }
    }
}
