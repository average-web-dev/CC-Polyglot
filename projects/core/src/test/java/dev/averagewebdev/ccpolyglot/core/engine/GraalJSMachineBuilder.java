// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Test helper for constructing {@link HostMachine}s with custom bios source, native APIs, a filesystem, a
 * {@link IContext} (for main-thread tasks) and a {@link TimeoutState}.
 *
 * <p>APIs are registered by name with a fixed set of {@link ApiMethod}s; the generated {@link MethodSupplier}
 * looks methods up per-object so each registered API exposes only its own methods.
 */
final class GraalJSMachineBuilder {
    /** A timeout that never aborts — execution runs to completion. */
    static final TimeoutState NO_TIMEOUT = new TimeoutState() {
        @Override
        public void refresh() {
        }
    };

    /** A context that refuses main-thread tasks — use {@link #context} for blocking-API tests. */
    static final IContext NO_CONTEXT = task -> {
        throw new UnsupportedOperationException();
    };

    private String bios = "";
    private TimeoutState timeout = NO_TIMEOUT;
    private IContext context = NO_CONTEXT;
    private @Nullable FileSystem fileSystem;
    private Runnable scheduleTick = () -> {
    };
    private MachineTimers timers = MachineTimers.NONE;
    private Kernel kernel = new Kernel();
    private final List<IComputerAPI> apis = new ArrayList<>();
    private final Map<Object, Map<String, ApiMethod>> methods = new HashMap<>();

    GraalJSMachineBuilder bios(String js) {
        this.bios = js;
        return this;
    }

    GraalJSMachineBuilder timeout(TimeoutState timeout) {
        this.timeout = timeout;
        return this;
    }

    GraalJSMachineBuilder context(IContext context) {
        this.context = context;
        return this;
    }

    /** Called whenever the machine asks for a {@code cc:js-tick} (see {@link MachineEnvironment#scheduleTick()}). */
    GraalJSMachineBuilder scheduleTick(Runnable scheduleTick) {
        this.scheduleTick = scheduleTick;
        return this;
    }

    /** The game-tick timers behind {@code setTimeout} &amp; co. (see {@link MachineEnvironment#timers()}). */
    GraalJSMachineBuilder kernel(Kernel kernel) {
        this.kernel = kernel;
        return this;
    }

    GraalJSMachineBuilder timers(MachineTimers timers) {
        this.timers = timers;
        return this;
    }

    GraalJSMachineBuilder fileSystem(FileSystem fileSystem) {
        this.fileSystem = fileSystem;
        return this;
    }

    /** Register a native module with the given name and methods. */
    GraalJSMachineBuilder api(String name, Map<String, ApiMethod> apiMethods) {
        return api(new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[]{ name };
            }
        }, apiMethods);
    }

    /** Register a real {@link IComputerAPI} whose methods are generated from its {@code @ScriptFunction}s. */
    GraalJSMachineBuilder api(IComputerAPI api) {
        apis.add(api);
        return this;
    }

    /** Register an explicit {@link IComputerAPI} with the given methods (e.g. a {@link Recorder}). */
    GraalJSMachineBuilder api(IComputerAPI api, Map<String, ApiMethod> apiMethods) {
        apis.add(api);
        methods.put(api, apiMethods);
        return this;
    }

    /** A host machine running JS (Phase 18.2): every process a context of its own; the kernel boots it. */
    HostMachine build() throws IOException {
        HostMachine machine;
        try {
            machine = new HostMachine(environment(), biosStream());
        } catch (MachineException e) {
            throw new IllegalStateException(e);
        }
        kernel.boot(machine);
        return machine;
    }

    private ByteArrayInputStream biosStream() {
        return new ByteArrayInputStream(bios.getBytes(StandardCharsets.UTF_8));
    }

    private MachineEnvironment environment() {
        // Objects without registered methods (e.g. the engine's own `events` module) use the real generator.
        var generated = ApiMethodSupplier.create(List.of());
        MethodSupplier<ApiMethod> supplier = new MethodSupplier<>() {
            @Override
            public boolean forEachSelfMethod(Object object, UntargetedConsumer<ApiMethod> consumer) {
                var m = methods.get(object);
                if (m == null) return generated.forEachSelfMethod(object, consumer);
                if (m.isEmpty()) return false;
                m.forEach((name, method) -> consumer.accept(name, method, null));
                return true;
            }

            @Override
            public boolean forEachMethod(Object object, TargetedConsumer<ApiMethod> consumer) {
                var m = methods.get(object);
                if (m == null) return generated.forEachMethod(object, consumer);
                if (m.isEmpty()) return false;
                m.forEach((name, method) -> consumer.accept(object, name, method, null));
                return true;
            }
        };

        return new MachineEnvironment(
            context, MetricsObserver.discard(), timeout, apis, supplier, "test", fileSystem, scheduleTick, timers, kernel);
    }

    /**
     * A native module named {@code probe} exposing {@code record(value)}, which appends each call's first argument
     * to {@link #values}. Lets tests observe JS-side execution order and results without touching the private scope.
     */
    static final class Recorder implements IComputerAPI {
        final List<Object> values = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String[] getNames() {
            return new String[]{ "probe" };
        }

        Map<String, ApiMethod> methods() {
            return Map.of("record", (target, context, args) -> {
                values.add(args.get(0));
                return MethodResult.of();
            });
        }
    }
}
