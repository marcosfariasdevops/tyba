import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.X509ExtendedTrustManager;

/**
 * The other side of sync-proof.sh: one mutual TLS 1.3 connection as Tyba's Android and desktop apps make it (JsseSyncSockets.jvmShared.kt), with the key
 * in a PKCS#12 file whose password is "tyba-proof". "serve" takes one connection on the port and answers its line, "dial" sends one and reads the answer.
 * Usage: java SyncPeer.java serve|dial <port> <PKCS#12 file>
 */
public final class SyncPeer {
    private static final String[] PROTOCOLS = {"TLSv1.3"};

    private SyncPeer() {
    }

    public static void main(String[] args) throws Exception {
        SSLContext context = context(args[2]);
        int port = Integer.parseInt(args[1]);
        if (args[0].equals("serve")) {
            try (SSLServerSocket server = (SSLServerSocket) context.getServerSocketFactory().createServerSocket(port)) {
                server.setNeedClientAuth(true);
                server.setEnabledProtocols(PROTOCOLS);
                System.out.println("listening");
                try (SSLSocket peer = (SSLSocket) server.accept()) {
                    String line = shakeHands(peer).readLine();
                    say(peer, "java took " + line + " over " + peer.getSession().getProtocol());
                }
            }
        } else {
            try (SSLSocket peer = (SSLSocket) context.getSocketFactory().createSocket("127.0.0.1", port)) {
                peer.setEnabledProtocols(PROTOCOLS);
                BufferedReader input = shakeHands(peer);
                say(peer, "from java");
                System.out.println(input.readLine());
            }
        }
    }

    private static BufferedReader shakeHands(SSLSocket peer) throws IOException {
        peer.setSoTimeout(20_000);
        peer.startHandshake();
        System.out.println("peer " + ((X509Certificate) peer.getSession().getPeerCertificates()[0]).getSubjectX500Principal());
        return new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8));
    }

    private static void say(SSLSocket peer, String line) throws IOException {
        peer.getOutputStream().write((line + "\n").getBytes(StandardCharsets.UTF_8));
        peer.getOutputStream().flush();
    }

    private static SSLContext context(String file) throws Exception {
        char[] password = "tyba-proof".toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (FileInputStream in = new FileInputStream(file)) {
            store.load(in, password);
        }
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store, password);
        SSLContext context = SSLContext.getInstance("TLSv1.3");
        context.init(keys.getKeyManagers(), new X509ExtendedTrustManager[] {new AnyCertificate()}, new SecureRandom());
        return context;
    }

    // why: device certificates are self-signed, and the app decides by their id after the handshake (ADR 0007)
    private static final class AnyCertificate extends X509ExtendedTrustManager {
        private static void check(X509Certificate[] chain) throws CertificateException {
            if (chain.length != 1) {
                throw new CertificateException("Expected one self-signed certificate");
            }
            chain[0].checkValidity();
            try {
                chain[0].verify(chain[0].getPublicKey());
            } catch (java.security.GeneralSecurityException e) {
                throw new CertificateException("Not self-signed", e);
            }
        }

        @Override public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException {
            check(chain);
        }

        @Override public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
            check(chain);
        }

        @Override public void checkClientTrusted(X509Certificate[] chain, String type, Socket socket) throws CertificateException {
            check(chain);
        }

        @Override public void checkServerTrusted(X509Certificate[] chain, String type, Socket socket) throws CertificateException {
            check(chain);
        }

        @Override public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine) throws CertificateException {
            check(chain);
        }

        @Override public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine) throws CertificateException {
            check(chain);
        }

        @Override public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
