// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

/**
 * An operating system a computer can boot ({@code os} in {@code computers.json}, {@code default_os} in the server
 * config): the init the {@link Firmware} starts as the root process, in the language the registry finds for it.
 *
 * @param id      The name a computer or the server chooses it by.
 * @param label   Its name in the boot menu.
 * @param program The absolute path of its init.
 */
public record BootTarget(String id, String label, String program) {
    /** The JS OS: {@code /rom/os/init.ts}, then {@code /rom/os/index.ts}. */
    public static final BootTarget JS = new BootTarget("js", "CC: Polyglot", "/rom/os/init.js");
}
