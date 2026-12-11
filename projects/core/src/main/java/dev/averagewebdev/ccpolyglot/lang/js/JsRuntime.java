// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.host.truffle.TruffleEngine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The JS runtime of one computer: the guest of each of its processes ({@link JsGuest}) and what they share. It
 * is loaded through {@link dev.averagewebdev.ccpolyglot.core.host.truffle.TruffleLoader}, with GraalJS, by
 * {@link JsProvider} (by name: the provider is the mod loader's, this class Truffle's). The kernel starts its
 * processes ({@link #start}) on the computer's {@link HostMachine}.
 */
public final class JsRuntime implements LanguageRuntime {
    static final String PROMISES_SUFFIX = "/promises";
    private static final int FILE_FACTS = 256;

    /**
     * The ES module faces of native modules by id: their exports are the same in every process of the computer, and
     * finding them needs the module object (Phase 18.6c).
     */
    final Map<String, String> nativeFaces = new ConcurrentHashMap<>();

    /**
     * What the module loader learnt about the computer's own files (not the ROM's: {@link dev.averagewebdev.ccpolyglot.lang.js.modules.RomCache}), by path and
     * content, for every process: whether a file is an ES module, the face of a CommonJS one. A process that starts a
     * program would otherwise parse it again (Phase 18.6c). The most recently used {@value #FILE_FACTS} are kept.
     */
    final Map<String, Object> fileFacts = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
            return size() > FILE_FACTS;
        }
    });

    /**
     * The module every process of the ROM runs first ({@code /rom/os/process.ts}): it sets up the process's streams and
     * job, then imports the program ({@code internal/kernel.startInfo()}). Without the ROM, the program runs on its own.
     */
    static final String LAUNCHER = "rom/os/process.js";

    /**
     * The module the root process of the ROM runs first ({@code /rom/os/init.ts}): it installs the globals and module
     * paths, then runs the init the firmware chose ({@code internal/kernel.startInfo()}), or the JS OS when that is
     * itself. Without the ROM, the init runs on its own.
     */
    static final String ROOT_LAUNCHER = "rom/os/init.js";

    private final MachineEnvironment environment;

    public JsRuntime(MachineEnvironment environment) {
        this.environment = environment;
        // Fail early (when the computer's machine is created) if GraalJS cannot start.
        TruffleEngine.engine();
    }

    /** Create the shared engine and run a throwaway context on it (called by {@code IsolatedLoader#warmUpInBackground}). */
    public static void warmUp() {
        JsContexts.warmUp();
    }

    @Override
    public ProcessRuntime start(StartRequest request) {
        var machine = HostMachine.of(environment.kernel());
        var launcher = request.pid() == Kernel.ROOT ? ROOT_LAUNCHER : LAUNCHER;
        return machine.start(request, this, exists(machine, launcher) ? "/" + launcher : request.program());
    }

    private static boolean exists(HostMachine machine, String path) {
        var fileSystem = machine.fileSystem();
        try {
            return fileSystem != null && fileSystem.exists(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    @Override
    public Guest newGuest(HostProcess process) {
        return new JsGuest(process, this);
    }

    /** Whether {@code id} is a native module of {@code machine}: an API or its {@code /promises}. */
    static boolean isNativeModule(HostMachine machine, String id) {
        var base = id.endsWith(PROMISES_SUFFIX) ? id.substring(0, id.length() - PROMISES_SUFFIX.length()) : id;
        return machine.api(base) != null;
    }
}
