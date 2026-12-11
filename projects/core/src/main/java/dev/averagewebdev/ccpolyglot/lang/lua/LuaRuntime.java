// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;

/**
 * The Lua runtime of one computer. Its processes run on the computer's shared host ({@link HostMachine}), like
 * JavaScript's: a {@link LuaGuest} per process, on the process's own thread.
 */
public final class LuaRuntime implements LanguageRuntime {
    private final MachineEnvironment environment;

    public LuaRuntime(MachineEnvironment environment) {
        this.environment = environment;
    }

    @Override
    public ProcessRuntime start(StartRequest request) {
        return HostMachine.of(environment.kernel()).start(request, this, request.program());
    }

    @Override
    public Guest newGuest(HostProcess process) {
        return new LuaGuest(process, this);
    }
}
