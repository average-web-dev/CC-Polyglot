// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.test;

import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;

/** The test language on one computer: each process a {@link TestProcess} on a thread of its own, not on the host. */
final class TestRuntime implements LanguageRuntime {
    private final MachineEnvironment environment;

    TestRuntime(MachineEnvironment environment) {
        this.environment = environment;
    }

    @Override
    public ProcessRuntime start(StartRequest request) {
        var program = TestPrograms.get(request.program());
        var process = new TestProcess(environment, request, program != null ? program : self -> {
            self.error("test: no program " + request.program() + "\n");
            return 127;
        });
        process.start();
        return process;
    }

    @Override
    public Guest newGuest(HostProcess process) {
        throw new UnsupportedOperationException("The test language does not run on the shared host");
    }
}
