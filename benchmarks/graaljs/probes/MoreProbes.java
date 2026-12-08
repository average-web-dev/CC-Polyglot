// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import org.graalvm.polyglot.proxy.ProxyExecutable;
/** Async/module related JS options, AsyncContext availability, and a context cancelling itself (process.exit). */
public class MoreProbes {
    public static void main(String[] a) throws Exception {
        var engine = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
        for (var d : engine.getLanguages().get("js").getOptions()) {
            var n = d.getName();
            if (n.contains("async") || n.contains("commonjs") || n.contains("esm") || n.contains("module") || n.contains("shadow-realm") || n.contains("worker") || n.contains("ecmascript-version") || n.contains("snapshot"))
                System.out.println(n + " [" + d.getStability() + "] " + d.getHelp());
        }
        try (var ctx = Context.newBuilder("js").engine(engine).allowExperimentalOptions(true).option("js.ecmascript-version", "staging").build()) {
            System.out.println("AsyncContext global (staging): " + ctx.eval("js", "typeof AsyncContext").asString());
        }
        try (var ctx = Context.newBuilder("js").engine(engine).build()) {
            System.out.println("AsyncContext global (default): " + ctx.eval("js", "typeof AsyncContext").asString());
        }
        // process.exit-like: cancel the own context from inside a host call
        var ctx = Context.newBuilder("js").engine(engine).build();
        ctx.getBindings("js").putMember("exit", (ProxyExecutable) args -> { ctx.close(true); return null; });
        var t = Thread.ofPlatform().start(() -> {
            try {
                var r = ctx.eval("js", "(function () { try { exit() } catch (e) { return 'caught: ' + e } finally { globalThis.fin = 1 } return 'after exit' })()");
                System.out.println("self-close: eval returned " + r);
            } catch (Throwable e) {
                System.out.println("self-close: " + e.getClass().getSimpleName() + " cancelled=" + (e instanceof PolyglotException p && p.isCancelled()) + " " + e.getMessage());
            }
        });
        t.join(5000);
        System.out.println("self-close thread alive after 5 s: " + t.isAlive());
        engine.close();
    }
}
