// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.ScriptTask;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Phase 8.4 — while a blocking call's continuation is pending (a dig in progress), unrelated events still dispatch to
 * their {@code os.on} listeners without resuming the suspended continuation.
 */
@ParameterizedClass
@ValueSource(strings = { MachineEngines.RHINO, MachineEngines.GRAALJS })
class JSConcurrentEventTest {
    @Parameter
    String engine;

    private static final class ImmediateContext implements IContext {
        long lastTaskId = 0;

        @Override
        public long issueMainThreadTask(ScriptTask task) throws ScriptException {
            task.execute();
            return ++lastTaskId;
        }
    }

    @Test
    void event_fires_while_continuation_pending() throws Exception {
        var ctx = new ImmediateContext();
        var rec = new JSMachineBuilder.Recorder();
        Map<String, ApiMethod> turtle = Map.of("dig", (target, context, args) ->
            context.executeMainThreadTask(() -> new Object[]{ true }));

        var machine = new JSMachineBuilder()
            .context(ctx)
            .api("turtle", turtle)
            .api("events", Map.of())
            .api(rec, rec.methods())
            .bios("""
                var turtle = require('turtle');
                var events = require('internal/events');
                var probe = require('probe');
                events.on("redstone", function () { probe.record("redstone"); });
                var ok = turtle.dig();
                probe.record("after:" + ok);
                """)
            .build(engine);
        try {
            // Boot: dig() suspends. The redstone listener is registered; nothing has fired yet.
            assertFalse(machine.handleEvent(null, null).isError(), "boot should succeed");
            assertEquals(List.of(), rec.values);

            // redstone fires while dig is pending: the listener runs but the continuation must NOT resume.
            var redstone = machine.handleEvent("redstone", new Object[0]);
            assertFalse(redstone.isError(), "redstone dispatch should succeed: " + redstone.getMessage());
            // GraalJS: a blocked process runs nothing else (Node's sync semantics); the listener runs after the call.
            var graal = MachineEngines.GRAALJS.equals(engine);
            assertEquals(graal ? List.of() : List.of("redstone"), rec.values, "redstone listener should fire; dig must stay suspended");

            // Now the dig's own event resumes it.
            var done = machine.handleEvent("task_complete", new Object[]{ ctx.lastTaskId, true });
            assertFalse(done.isError(), "resume should succeed: " + done.getMessage());
            assertEquals(graal ? List.of("after:true", "redstone") : List.of("redstone", "after:true"), rec.values,
                "dig should resume only on task_complete");
        } finally {
            machine.close();
        }
    }
}
