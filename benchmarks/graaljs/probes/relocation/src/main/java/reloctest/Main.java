package reloctest;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;

public final class Main {
    public static void main(String[] args) {
        var where = Main.class.getModule().isNamed() ? "module " + Main.class.getModule().getName() : "class path";
        try (var engine = Engine.newBuilder().option("engine.WarnInterpreterOnly", "false").build();
             var context = Context.newBuilder("js").engine(engine).build()) {
            System.out.println("on " + where + ": engine " + engine.getVersion() + ", Truffle runtime " + engine.getImplementationName()
                + ", polyglot class " + Engine.class.getName() + ", java " + System.getProperty("java.vendor.version"));
            var n = context.eval("js", """
                let n = 0, t0 = Date.now();
                while (Date.now() - t0 < 1500) { let s = 0; for (let i = 0; i < 1000; i++) s += (i * i) % 7; n++; }
                n""").asLong();
            System.out.println("iterations in 1.5 s: " + n);
        }
    }
}
