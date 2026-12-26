import com.sun.jna.NativeLibrary;
import io.gitlab.marcosfariasdev.tyba.desktop.player.LibMpvPort;
import java.nio.*; import java.nio.file.*;

public class Probe {
    static String numeric(String lib) {
        var p = NativeLibrary.getInstance(lib).getFunction("setlocale").invokePointer(new Object[]{4, null});
        return lib + "=" + p.getString(0);
    }
    public static void main(String[] a) throws Exception {
        System.out.println("PROBE at start " + numeric("ucrtbase") + " " + numeric("msvcrt"));
        for (String l : new String[]{"ucrtbase", "msvcrt"}) NativeLibrary.getInstance(l).getFunction("setlocale").invokePointer(new Object[]{0, "Portuguese_Brazil.1252"});
        System.out.println("PROBE comma set " + numeric("ucrtbase") + " " + numeric("msvcrt"));
        var mpv = NativeLibrary.getInstance("mpv-2");
        System.out.println("PROBE libmpv is " + mpv.getFile());
        var h = mpv.getFunction("mpv_create").invokePointer(new Object[]{});
        System.out.println("PROBE mpv_create with a comma in ucrtbase: " + (h == null ? "refused (null)" : "handle"));
        NativeLibrary.getInstance("msvcrt").getFunction("setlocale").invokePointer(new Object[]{4, "C"});
        h = mpv.getFunction("mpv_create").invokePointer(new Object[]{});
        System.out.println("PROBE mpv_create after setting msvcrt alone: " + (h == null ? "refused (null)" : "handle"));
        var port = new LibMpvPort(kotlinx.coroutines.CoroutineScopeKt.CoroutineScope(kotlinx.coroutines.Dispatchers.getDefault()));
        System.out.println("PROBE after LibMpvPort " + numeric("ucrtbase") + " " + numeric("msvcrt"));
        port.set("ao", "null");
        Path clip = Files.createTempFile("clip", ".wav");
        int rate = 44100, n = rate * 5 * 2;
        var b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(n);
        Files.write(clip, b.array());
        port.load(clip.toString());
        for (int i = 0; i < 8; i++) { Thread.sleep(500); System.out.println("PROBE time-pos " + port.get("time-pos") + " codec " + port.get("audio-codec-name") + " mpv " + port.get("mpv-version")); }
        Runtime.getRuntime().halt(0);
    }
}
