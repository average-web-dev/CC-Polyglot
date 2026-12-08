import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.nio.file.Path;
import java.util.Set;

/** Loads a jar as an automatic module in a child layer of the boot layer (as NeoForge does with mods) and runs it. */
public class LayerMain {
    public static void main(String[] args) throws Exception {
        var boot = ModuleLayer.boot();
        var cf = boot.configuration().resolve(ModuleFinder.of(Path.of(args[0])), ModuleFinder.of(), Set.of("reloctest"));
        var layer = boot.defineModulesWithOneLoader(cf, ClassLoader.getSystemClassLoader());
        layer.findLoader("reloctest").loadClass("reloctest.Main").getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }
}
