import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Temporary (#2027): starts the app's real main and writes when its window shows and when its picture stops changing. */
public class Bench {
    static final StringBuilder out = new StringBuilder();
    static final long spawn = Long.parseLong(System.getenv("TRIAL_SPAWN"));

    static synchronized void mark(String s) {
        out.append(System.currentTimeMillis() - spawn).append(' ').append(s).append('\n');
    }

    static void save() throws IOException {
        Files.writeString(Path.of(System.getenv("TRIAL_OUT")), out.toString());
    }

    public static void main(String[] args) throws Exception {
        mark("main");
        Thread t = new Thread(Bench::watch, "trial-watch");
        t.setDaemon(true);
        t.start();
        if (System.getenv("TRIAL_STACKS") != null) {
            Thread d = new Thread(Bench::stacks, "trial-stacks");
            d.setDaemon(true);
            d.start();
        }
        io.gitlab.marcosfariasdev.tyba.desktop.MainKt.main(args);
    }

    /** Every thread that stands in the app's code or in a name lookup, every half second, when it is not where it was. */
    static void stacks() {
        Map<String, String> last = new HashMap<>();
        for (int i = 0; i < 160; i++) {
            try { Thread.sleep(500); } catch (InterruptedException e) { return; }
            for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
                String n = e.getKey().getName();
                StackTraceElement[] st = e.getValue();
                boolean lookup = false;
                for (StackTraceElement f : st) lookup |= f.getClassName().contains("InetAddress") || f.getClassName().startsWith("org.freedesktop.dbus.connections.transports");
                if (!n.equals("main") && !lookup) continue;
                StringBuilder b = new StringBuilder();
                int shown = 0;
                for (int k = 0; k < st.length && shown < 14; k++) {
                    String c = st[k].getClassName();
                    boolean plumbing = c.startsWith("org.koin") || c.startsWith("kotlin") || c.startsWith("java.lang.reflect");
                    if (k < 4 || !plumbing) { b.append(" < ").append(st[k].getClassName().replaceAll("^.*\\.", "")).append('.').append(st[k].getMethodName()).append(':').append(st[k].getLineNumber()); shown++; }
                }
                if (!b.toString().equals(last.put(n, b.toString()))) System.err.println("STACK " + (System.currentTimeMillis() - spawn) + " " + n + b);
            }
        }
    }

    static boolean eventQueueRuns() {
        Thread[] all = new Thread[200];
        ThreadGroup g = Thread.currentThread().getThreadGroup();
        while (g.getParent() != null) g = g.getParent();
        int n = g.enumerate(all, true);
        for (int i = 0; i < n; i++) if (all[i].getName().startsWith("AWT-EventQueue")) return true;
        return false;
    }

    static void watch() {
        try {
            // why: touching java.awt while main still loads it can deadlock the two class initialisers
            while (!eventQueueRuns()) {
                Thread.sleep(5);
                if (System.currentTimeMillis() - spawn > 100000) { mark("no event queue"); save(); Runtime.getRuntime().halt(4); }
            }
            Window w = null;
            while (w == null) {
                for (Window x : Window.getWindows()) if (x.isShowing() && x.getWidth() > 300) w = x;
                if (System.currentTimeMillis() - spawn > 100000) { mark("no window"); save(); Runtime.getRuntime().halt(3); }
                Thread.sleep(5);
            }
            mark("window");
            long shown = System.currentTimeMillis();
            Robot robot = new Robot();
            int[] last = null;
            BufferedImage img = null;
            long stay = Long.parseLong(System.getenv("TRIAL_STAY"));
            while (System.currentTimeMillis() - shown < stay) {
                img = robot.createScreenCapture(w.getBounds());
                int n = 0;
                int[] now = new int[(img.getWidth() / 8) * (img.getHeight() / 8)];
                Set<Integer> colours = new HashSet<>();
                for (int y = 0; y + 8 <= img.getHeight(); y += 8) for (int x = 0; x + 8 <= img.getWidth(); x += 8) {
                    if (n < now.length) { now[n++] = img.getRGB(x, y) & 0xf8f8f8; colours.add(now[n - 1]); }
                }
                int changed = 0;
                if (last != null && last.length == now.length) for (int i = 0; i < now.length; i++) if (now[i] != last[i]) changed++;
                if (last == null || changed > 0) mark("picture changed=" + changed + " of=" + now.length + " colours=" + colours.size());
                last = now;
                Thread.sleep(30);
            }
            String shot = System.getenv("TRIAL_SHOT");
            if (shot != null) javax.imageio.ImageIO.write(img, "png", new File(shot));
        } catch (Throwable e) {
            StringWriter s = new StringWriter();
            e.printStackTrace(new PrintWriter(s));
            mark("failed " + s);
        }
        try { save(); } catch (IOException e) { e.printStackTrace(); }
        if (System.getenv("TRIAL_EXIT") != null) System.exit(0);
        Runtime.getRuntime().halt(0);
    }
}
