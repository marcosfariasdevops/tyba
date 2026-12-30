import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Starts the WebView helper of a desktop package with the Java inside it, the way the app does (helperProcessCommand in
 * DesktopWebViewProtocol.kt), and has it open a page: java scripts/package/WebViewSmoke.java &lt;package folder&gt;.
 * Fails when the helper gives no answer or the system's web engine did not show the page through a proxy that asks for a login.
 */
public class WebViewSmoke {
    private static final String TEXT = "opened by the packaged helper";
    private static final String PAGE = "http://webview.test/";
    private static final String LOGIN = Base64.getEncoder().encodeToString("smoke:smoke".getBytes());
    private static final int SECONDS = 60;

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toAbsolutePath();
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
            List<String> line = new ArrayList<>(List.of(java.toString(), "--enable-native-access=ALL-UNNAMED", "-Xmx256m"));
            if (windows) line.add("-Dtyba.webview2=" + find(root, "WebView2Loader.dll"));
            line.addAll(List.of("-cp", jars, "io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt"));
            ProcessBuilder builder = new ProcessBuilder(line);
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
            if (!shown) fail("the page did not open");
        }
        System.exit(0);
    }

    private static Path find(Path root, String name) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(f -> f.getFileName().toString().equalsIgnoreCase(name)).findFirst().orElseThrow(() -> new IOException("no " + name + " in " + root));
        }
    }

    private static String command(int port, Path storage) {
        return "{\"mode\":\"headless\",\"extensionId\":\"smoke\",\"url\":\"" + PAGE + "\",\"title\":\"smoke\",\"proxyHost\":\"127.0.0.1\","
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

    /**
     * The app's WebView proxy in small: a request with its login gets the page, also inside a CONNECT tunnel, but only for the page's
     * own address. An engine can ask for another one after the login (#2411), and gets a 404.
     */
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
            boolean login = false;
            boolean tunnel = false;
            while ((request = in.readLine()) != null) {
                String header = in.readLine();
                while (header != null && !header.isEmpty()) {
                    if (header.equalsIgnoreCase("Proxy-Authorization: Basic " + LOGIN)) login = true;
                    header = in.readLine();
                }
                if (!login) {
                    client.getOutputStream().write(("HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"smoke\"\r\n"
                        + "Content-Length: 0\r\n\r\n").getBytes());
                    continue;
                }
                if (request.startsWith("CONNECT ")) {
                    tunnel = true;
                    client.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes());
                    continue;
                }
                boolean found = request.startsWith("GET " + (tunnel ? "/ " : PAGE + " "));
                String page = "<!doctype html><title>smoke</title><p>" + (found ? TEXT : "not the page") + "</p>";
                client.getOutputStream().write(("HTTP/1.1 " + (found ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/html\r\nContent-Length: "
                    + page.length() + "\r\n\r\n" + page).getBytes());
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
