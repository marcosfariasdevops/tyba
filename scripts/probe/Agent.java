import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Inside the running app: loads the library with the app's own function and translates through its own bridge. */
public class Agent {
    public static void premain(String models) {
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(25_000);
                run(models);
            } catch (Throwable problem) {
                System.out.println("PROBE failed " + problem);
                problem.printStackTrace(System.out);
            }
            System.out.flush();
        });
        thread.setDaemon(true);
        thread.start();
    }

    private static void run(String models) throws Exception {
        System.out.println("PROBE command " + ProcessHandle.current().info().command().orElse("?"));
        System.out.println("PROBE resources " + System.getProperty("compose.application.resources.dir"));
        System.out.println("PROBE java " + System.getProperty("java.home") + " " + System.getProperty("java.version") + " " + System.getProperty("os.arch"));
        ClassLoader loader = ClassLoader.getSystemClassLoader();
        Method load = Class.forName("io.gitlab.marcosfariasdev.tyba.desktop.DesktopModuleKt", true, loader).getDeclaredMethod("loadTranslationLibrary");
        load.setAccessible(true);
        Class<?> function0 = Class.forName("kotlin.jvm.functions.Function0", true, loader);
        Class<?> function1 = Class.forName("kotlin.jvm.functions.Function1", true, loader);
        Object loadNative = Proxy.newProxyInstance(loader, new Class<?>[] {function0}, (proxy, method, args) -> {
            try {
                return load.invoke(null);
            } catch (java.lang.reflect.InvocationTargetException wrapped) {
                System.out.println("PROBE load failed " + wrapped.getCause());
                throw wrapped.getCause();
            }
        });
        Object failed = Proxy.newProxyInstance(loader, new Class<?>[] {function1}, (proxy, method, args) -> {
            System.out.println("PROBE reason " + (args == null ? null : args[0]));
            return null;
        });
        Class<?> bridgeClass = Class.forName("io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.JniTinyTranslate", true, loader);
        Object bridge = bridgeClass.getConstructor(function0).newInstance(loadNative);
        System.out.println("PROBE app jar " + bridgeClass.getProtectionDomain().getCodeSource().getLocation());
        System.out.println("PROBE available " + bridgeClass.getMethod("getAvailable").invoke(bridge));
        List<String> files = Stream.of("core", "en", "en_in", "pt", "pt_out").map(f -> models + "/" + f + ".ttpack").toList();
        long model = (long) bridgeClass.getMethod("load", List.class, String.class, function1).invoke(bridge, files, "pt-BR", failed);
        System.out.println("PROBE model " + (model != 0));
        System.out.println("PROBE translated " + bridgeClass.getMethod("translate", long.class, String.class).invoke(bridge, model, "Good morning!"));
        bridgeClass.getMethod("free", long.class).invoke(bridge, model);
        try (Stream<String> maps = Files.lines(Path.of("/proc/self/maps"))) {
            maps.filter(line -> line.contains("tybatranslation")).forEach(line -> System.out.println("PROBE mapped " + line));
        }
    }
}
