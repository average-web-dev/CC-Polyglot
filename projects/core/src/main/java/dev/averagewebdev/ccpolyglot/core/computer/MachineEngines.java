// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProviders;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * The JS engines a computer can run on: {@code graaljs} (Phase 18.2: a GraalJS context per process, see
 * {@link HostMachine}), the only one since Rhino left (Phase 18.7). The name {@code rhino} (a server's
 * {@code default_engine}, {@value #PROPERTY}, a computer's choice) is ignored with a warning: such a computer boots
 * GraalJS. Phase 19 replaces the engine choice with the operating system's ({@code os}).
 */
public final class MachineEngines {
    private static final Logger LOG = LoggerFactory.getLogger(MachineEngines.class);

    /** The system property naming the engine. */
    public static final String PROPERTY = "cc-polyglot.engine";

    /** The name of Mozilla Rhino, removed in Phase 18.7: a computer or server that still names it boots GraalJS. */
    public static final String RHINO = "rhino";

    /** GraalJS, a context and a virtual thread per process. */
    public static final String GRAALJS = "graaljs";

    /** The directory of the ROM, all of {@code /rom} (every language's part under {@code lang/<id>/}). */
    public static final String ROM_DIRECTORY = "rom";

    /** The directory of GraalJS's bios (native ES modules, types stripped only). */
    public static final String BIOS_DIRECTORY = "lang/js";

    /** The GraalJS machine booting GraalJS's build of the bios and ROM (Phase 18.5). */
    private static final IMachine.Factory GRAALJS_FACTORY = new IMachine.Factory() {
        @Override
        public IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
            return new HostMachine(environment, bios);
        }

        @Override
        public String biosDirectory() {
            return BIOS_DIRECTORY;
        }

        @Override
        public void warmUp() {
            for (var language : LanguageProviders.installed()) language.warmUp();
        }

        @Override
        public String name() {
            return GRAALJS;
        }
    };

    /** The engines a computer can choose ({@link #byName}). */
    public static final List<String> NAMES = List.of(GRAALJS);

    /** The default engine. */
    public static final String DEFAULT = GRAALJS;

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

    /**
     * The factory of the engine {@code name} ({@code null}: the default). {@code rhino} and unknown names are logged and
     * the default used.
     */
    public static IMachine.Factory byName(@Nullable String name) {
        var engine = name == null || name.isBlank() ? DEFAULT : name.trim().toLowerCase(Locale.ROOT);
        switch (engine) {
            case GRAALJS -> {
                return GRAALJS_FACTORY;
            }
            case RHINO -> {
                LOG.warn("The JS engine '{}' was removed (Phase 18.7); using {}", name, DEFAULT);
                return GRAALJS_FACTORY;
            }
            default -> {
                LOG.error("Unknown JS engine '{}'; using {}", name, DEFAULT);
                return GRAALJS_FACTORY;
            }
        }
    }
}
