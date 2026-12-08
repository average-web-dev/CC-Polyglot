// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import org.graalvm.polyglot.proxy.ProxyExecutable;
/** Whether AsyncContext (js.async-context) keeps a job id across native await, host-resolved promises and callbacks. */
public class AsyncContextProbe {
    public static void main(String[] a) throws Exception {
        var log = new StringBuilder();
        try (var ctx = Context.newBuilder("js").allowExperimentalOptions(true).option("js.async-context", "true")
                 .option("engine.WarnInterpreterOnly", "false").build()) {
            ctx.getBindings("js").putMember("log", (ProxyExecutable) x -> { log.append(x[0].asString()).append(" | "); return null; });
            ctx.eval("js", """
                const job = new AsyncContext.Variable();
                globalThis.later = [];
                function hostLater(fn) { later.push(AsyncContext.Snapshot.wrap(fn)); }
                for (const name of ['jobA', 'jobB']) {
                    job.run(name, async () => {
                        await null;
                        log(name + ' after await: ' + job.get());
                        await new Promise(r => hostLater(r));
                        log(name + ' after host-resolved await: ' + job.get());
                        setTimeoutLike(() => log(name + ' in callback: ' + job.get()));
                    });
                }
                function setTimeoutLike(fn) { later.push(AsyncContext.Snapshot.wrap(fn)); }
                log('outside: ' + job.get());
                """);
            // The host runs the queued callbacks later, from a fresh top-level call (no context active).
            for (int round = 0; round < 2; round++) {
                ctx.eval("js", "{ const l = later.splice(0); for (const f of l) f(); }");
            }
        }
        System.out.println(log);
    }
}
