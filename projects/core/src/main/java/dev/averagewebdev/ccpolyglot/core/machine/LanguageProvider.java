// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import java.util.Set;

/**
 * A language that computers can run programs in. Languages are found with {@link java.util.ServiceLoader} (a
 * {@code META-INF/services} entry next to the provider), never by naming their classes: see
 * {@link LanguageProviders#installed()}. The {@link LanguageRegistry} decides which language runs a program.
 */
public interface LanguageProvider {
    /**
     * The language's id ({@code js}): lower case letters, digits, {@code _} and {@code -}, starting with a letter. It
     * names the language in the registry, in shebang lines and in the configuration, and its ROM directory
     * ({@code /rom/lang/<id>}).
     *
     * @return The id.
     */
    String id();

    /**
     * The file extensions of the language's programs, with their dot ({@code .js}). Matched case-sensitively.
     *
     * @return The extensions; no two languages share one.
     */
    Set<String> extensions();

    /**
     * Further names a shebang line may use for the language besides its {@linkplain #id() id}
     * ({@code #!/usr/bin/env node}).
     *
     * @return The names; no two languages share one.
     */
    Set<String> interpreterNames();

    /**
     * Create the language's runtime for one computer.
     *
     * @param environment The computer's machine environment.
     * @return The runtime.
     * @throws MachineException If the language cannot run (its engine does not start). The message is shown to the
     *                          user.
     */
    LanguageRuntime create(MachineEnvironment environment) throws MachineException;

    /**
     * Load the language's engine in the background, before the first computer starts (the server starting). A
     * failure is only logged: the first computer reports it.
     */
    default void warmUp() {
    }
}
