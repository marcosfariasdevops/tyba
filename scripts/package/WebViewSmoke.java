import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Starts the WebView helper of a desktop package with the Java inside it, the way the app does (helperProcessCommand in
 * DesktopWebViewProtocol.kt), and has it open a page: java scripts/package/WebViewSmoke.java &lt;package folder&gt; [page].
 * Fails when the helper gives no answer; with "page" also when the system's web engine did not show the page.
 */
public class WebViewSmoke {
    private static final String TEXT = "opened by the packaged helper";
    private static final int SECONDS = 60;

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toAbsolutePath();
        boolean pageNeeded = args.length > 1 && args[1].equals("page");
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        // why: the runtime's folder differs on each system, and the file all three keep is the module image
        Path runtime = find(root, "modules").getParent().getParent();
        Path java = runtime.resolve("bin").resolve(windows ? "java.exe" : "java");
        if (!Files.isExecutable(java)) fail("the package has no " + root.relativize(java) + ", which the WebView helper starts with");
        Path app = find(root, "tyba.cfg").getParent();
        String jars;
        try (Stream<Path> files = Files.list(app)) {
            jars = files.map(Path::toString).filter(f -> f.endsWith(".jar")).sorted().collect(Collectors.joining(File.pathSeparator));
        }

        Path work = Files.createTempDirectory("tyba-webview");
        try (ServerSocket proxy = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            Thread.ofPlatform().daemon().start(() -> serve(proxy));
            ProcessBuilder builder = new ProcessBuilder(java.toString(), "--enable-native-access=ALL-UNNAMED", "-Xmx256m", "-cp", jars,
                "io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt");
            builder.redirectError(ProcessBuilder.Redirect.INHERIT);
            builder.environment().remove("JAVA_TOOL_OPTIONS");
            builder.environment().put("TYBA_WV_WORKER_CACHE", work.toString());
            Process helper = builder.start();
            // why: a helper that hangs closes its output when it is stopped, which ends the read below
            Thread.ofPlatform().daemon().start(() -> stopLate(helper));
            var input = helper.outputWriter();
            input.write(command(proxy.getLocalPort(), work.resolve("storage")) + "\n");
            input.flush();
            String answer = helper.inputReader().readLine();
            input.close();
            if (!helper.waitFor(10, TimeUnit.SECONDS)) helper.destroyForcibly();
            if (answer == null || !answer.startsWith("{\"ok\":")) fail("the helper gave no answer: " + answer);
            boolean shown = answer.startsWith("{\"ok\":true") && answer.contains(TEXT);
            System.out.println("the packaged helper answered, page shown: " + shown + (shown ? "" : ", answer: " + answer));
            if (pageNeeded && !shown) fail("the page did not open");
        }
        System.exit(0);
    }

    private static Path find(Path root, String name) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(f -> f.getFileName().toString().equalsIgnoreCase(name)).findFirst().orElseThrow(() -> new IOException("no " + name + " in " + root));
        }
    }

    private static String command(int port, Path storage) {
        return "{\"mode\":\"headless\",\"extensionId\":\"smoke\",\"url\":\"http://webview.test/\",\"title\":\"smoke\",\"proxyHost\":\"127.0.0.1\","
            + "\"proxyPort\":" + port + ",\"proxyUser\":\"smoke\",\"proxyPassword\":\"smoke\",\"domains\":[\"webview.test\"],"
            + "\"timeoutMillis\":" + (SECONDS - 15) * 1000 + ",\"storageDir\":\"" + storage.toString().replace("\\", "\\\\") + "\"}";
    }

    private static void stopLate(Process helper) {
        try {
            if (!helper.waitFor(SECONDS, TimeUnit.SECONDS)) helper.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The app's WebView proxy in small: every request gets the page, also one inside a CONNECT tunnel. */
    private static void serve(ServerSocket proxy) {
        while (true) {
            try {
                Socket client = proxy.accept();
                Thread.ofPlatform().daemon().start(() -> answer(client));
            } catch (IOException closed) {
                return;
            }
        }
    }

    private static void answer(Socket client) {
        try (client) {
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
            String request;
            while ((request = in.readLine()) != null) {
                String header = in.readLine();
                while (header != null && !header.isEmpty()) header = in.readLine();
                String page = "<!doctype html><title>smoke</title><p>" + TEXT + "</p>";
                client.getOutputStream().write((request.startsWith("CONNECT ")
                    ? "HTTP/1.1 200 Connection established\r\n\r\n"
                    : "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: " + page.length() + "\r\n\r\n" + page).getBytes());
            }
        } catch (IOException ignored) {
            // why: a browser drops connections it opened ahead of need
        }
    }

    private static void fail(String reason) {
        System.err.println(reason);
        System.exit(1);
    }
}
