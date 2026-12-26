import java.net.InetAddress;

public class LocalHost {
    static void time(String what, java.util.concurrent.Callable<Object> c) {
        long t = System.nanoTime();
        Object r;
        try { r = c.call(); } catch (Exception e) { r = e; }
        System.out.printf("LOOKUP %s %d ms: %s%n", what, (System.nanoTime() - t) / 1_000_000, r);
    }
    public static void main(String[] a) {
        for (int i = 1; i <= 3; i++) time("getLocalHost " + i, InetAddress::getLocalHost);
        time("getLocalHost().hostName", () -> InetAddress.getLocalHost().getHostName());
        time("getLoopbackAddress().hostName", () -> InetAddress.getLoopbackAddress().getHostName());
        time("127.0.0.1 hostName", () -> InetAddress.getByAddress(new byte[]{127, 0, 0, 1}).getHostName());
        time("unknown.local", () -> InetAddress.getByName("no-such-computer.local"));
        time("unknown.invalid", () -> InetAddress.getByName("no-such-computer.invalid"));
    }
}
