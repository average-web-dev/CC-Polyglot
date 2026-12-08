// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.engine.graal.GraalJSMachine;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.core.methods.MethodSupplier;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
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
 * Test helper for constructing {@link JSMachine}s with custom bios source, native APIs, a filesystem, a
 * {@link IContext} (for main-thread tasks) and a {@link TimeoutState}.
 *
 * <p>APIs are registered by name with a fixed set of {@link ApiMethod}s; the generated {@link MethodSupplier}
 * looks methods up per-object so each registered API exposes only its own methods.
 */
final class JSMachineBuilder {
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
    private boolean restrictInternal = false;
    private Kernel kernel = new Kernel();
    private final List<IComputerAPI> apis = new ArrayList<>();
    private final Map<Object, Map<String, ApiMethod>> methods = new HashMap<>();

    JSMachineBuilder bios(String js) {
        this.bios = js;
        return this;
    }

    JSMachineBuilder timeout(TimeoutState timeout) {
        this.timeout = timeout;
        return this;
    }

    JSMachineBuilder context(IContext context) {
        this.context = context;
        return this;
    }

    /** Called whenever the machine asks for a {@code cc:js-tick} (see {@link MachineEnvironment#scheduleTick()}). */
    JSMachineBuilder scheduleTick(Runnable scheduleTick) {
        this.scheduleTick = scheduleTick;
        return this;
    }

    /** The game-tick timers behind {@code setTimeout} &amp; co. (see {@link MachineEnvironment#timers()}). */
    JSMachineBuilder kernel(Kernel kernel) {
        this.kernel = kernel;
        return this;
    }

    JSMachineBuilder timers(MachineTimers timers) {
        this.timers = timers;
        return this;
    }

    /**
     * Allow {@code internal/*} only to ROM library code, as on a real computer (#78). Off by default: engine tests
     * have no ROM, so their bios and modules require the native modules directly.
     */
    JSMachineBuilder restrictInternal() {
        this.restrictInternal = true;
        return this;
    }

    JSMachineBuilder fileSystem(FileSystem fileSystem) {
        this.fileSystem = fileSystem;
        return this;
    }

    /** Register a native module with the given name and methods. */
    JSMachineBuilder api(String name, Map<String, ApiMethod> apiMethods) {
        return api(new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[]{ name };
            }
        }, apiMethods);
    }

    /** Register a real {@link IComputerAPI} whose methods are generated from its {@code @ScriptFunction}s. */
    JSMachineBuilder api(IComputerAPI api) {
        apis.add(api);
        return this;
    }

    /** Register an explicit {@link IComputerAPI} with the given methods (e.g. a {@link Recorder}). */
    JSMachineBuilder api(IComputerAPI api, Map<String, ApiMethod> apiMethods) {
        apis.add(api);
        methods.put(api, apiMethods);
        return this;
    }

    JSMachine build() throws IOException {
        return new JSMachine(environment(), biosStream(), restrictInternal);
    }

    /** The same machine on GraalJS (Phase 18.2): every process a context of its own; the kernel boots it. */
    GraalJSMachine buildGraal() throws IOException {
        var machine = new GraalJSMachine(environment(), biosStream());
        kernel.boot(machine);
        return machine;
    }

    /** A machine on {@code engine} ({@link MachineEngines#RHINO} or {@link MachineEngines#GRAALJS}). */
    IMachine build(String engine) throws IOException {
        return MachineEngines.GRAALJS.equals(engine) ? buildGraal() : build();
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
