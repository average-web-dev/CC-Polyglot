// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import java.time.Duration;
/** Whether a JS catch block can swallow Context.interrupt(): top-level try, a catch that loops again, a plain assignment, a catch that returns. */
public class InterruptProbe {
    public static void main(String[] a) throws Exception {
        for (var script : new String[]{
            "globalThis.caught = 'no'; try { while (true) {} } catch (e) { caught = 'yes: ' + e } finally { globalThis.fin = true }",
            "globalThis.caught = 'no'; try { while (true) {} } catch (e) { caught = 'yes, looping: ' + e; while (true) {} }",
            "globalThis.caught = 'no'; try { while (true) {} } catch (e) { caught = 'yes (plain assignment)' }",
            "globalThis.caught = 'no'; globalThis.r = (function () { try { while (true) {} } catch (e) { caught = 'yes, then return'; return 'swallowed' } })()",
        }) {
            var ctx = Context.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
            var err = new Object[1];
            var t = Thread.ofPlatform().start(() -> { try { ctx.eval("js", script); err[0] = "eval RETURNED normally"; } catch (PolyglotException e) { err[0] = "interrupted=" + e.isInterrupted(); } });
            Thread.sleep(300);
            long s = System.nanoTime();
            String r;
            try { ctx.interrupt(Duration.ofSeconds(2)); r = "interrupt ok " + (System.nanoTime() - s) / 1_000_000 + " ms"; } catch (java.util.concurrent.TimeoutException e) { r = "interrupt TIMEOUT"; }
            t.join(3000);
            System.out.println(r + "; thread: " + err[0] + "; caught=" + ctx.eval("js", "caught").asString());
            ctx.close(true);
        }
    }
}
