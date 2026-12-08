import java.lang.module.ModuleFinder;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Puts several jars as automatic modules into one child layer with one class loader (as NeoForge's game layer). */
public class SplitMain {
    public static void main(String[] args) {
        var boot = ModuleLayer.boot();
        var finder = ModuleFinder.of(Arrays.stream(args).map(Path::of).toArray(Path[]::new));
        var roots = finder.findAll().stream().map(m -> m.descriptor().name()).collect(Collectors.toSet());
        try {
            var cf = boot.configuration().resolve(finder, ModuleFinder.of(), roots);
            boot.defineModulesWithOneLoader(cf, ClassLoader.getSystemClassLoader());
            System.out.println("layer created with " + roots);
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }
}
