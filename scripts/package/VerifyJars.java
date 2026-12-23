import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.Collections;
import java.util.jar.JarFile;

/** Has the JVM verify every class of the jars in a folder: java scripts/package/VerifyJars.java &lt;folder&gt;. Exits 1 and names the ones it refuses. */
public class VerifyJars {
    public static void main(String[] args) throws Exception {
        File[] jars = new File(args[0]).listFiles((folder, name) -> name.endsWith(".jar"));
        URL[] urls = new URL[jars.length];
        for (int i = 0; i < jars.length; i++) urls[i] = jars[i].toURI().toURL();
        int seen = 0;
        int refused = 0;
        try (URLClassLoader loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
            for (File file : jars) {
                try (JarFile jar = new JarFile(file)) {
                    for (var entry : Collections.list(jar.entries())) {
                        String name = entry.getName();
                        if (!name.endsWith(".class") || name.startsWith("META-INF/") || name.endsWith("module-info.class")) continue;
                        seen++;
                        try {
                            // why: asking for the methods links the class, which verifies it, and runs none of its code
                            Class.forName(name.substring(0, name.length() - 6).replace('/', '.'), false, loader).getDeclaredMethods();
                        } catch (NoClassDefFoundError absent) {
                            // why: a library may name an optional one that the app does not have
                        } catch (LinkageError bad) {
                            refused++;
                            System.out.println(name + " in " + file.getName());
                            Arrays.stream(String.valueOf(bad.getMessage()).split("\n")).limit(6).forEach(line -> System.out.println("    " + line.strip()));
                        }
                    }
                }
            }
        }
        System.out.println(seen + " classes, " + refused + " refused");
        System.exit(seen == 0 || refused > 0 ? 1 : 0);
    }
}
