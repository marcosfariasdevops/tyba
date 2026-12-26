import java.net.InetAddress;

public class NameProbe {
    public static void main(String[] a) throws Exception {
        Class<?> k = Class.forName("io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Platform_jvmKt");
        for (var m : k.getDeclaredMethods()) {
            if (!m.getName().equals("desktopSyncHost$default")) continue;
            long t = System.nanoTime();
            Object host = m.invoke(null, null, 1, null);
            long ms = (System.nanoTime() - t) / 1_000_000;
            System.out.println("NAME the app gives [" + host.getClass().getMethod("getDeviceName").invoke(host) + "] in " + ms + " ms, HOSTNAME " + System.getenv("HOSTNAME") + ", java.home " + System.getProperty("java.home"));
        }
        System.out.println("NAME getLocalHost gives [" + InetAddress.getLocalHost().getHostName() + "]");
        Runtime.getRuntime().halt(0);
    }
}
