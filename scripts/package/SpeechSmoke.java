package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Loads the speech recognition library into Java the way the app does: sh scripts/package/device-library.sh speech check &lt;folder with it
 * somewhere inside&gt; [&lt;models&gt;]. Fails when it does not load, when it takes a file that is no model, or, with the folder of
 * `device-library.sh speech models`, when it does not write down what a recording says.
 */
// why: only what Android 11 has too, since the device-libraries workflow also runs it there
public class SpeechSmoke {
    public static void main(String[] args) throws Exception {
        Path given = Paths.get(args[0]).toAbsolutePath();
        String name = System.mapLibraryName("tybaspeech");
        Path library;
        try (Stream<Path> files = Files.walk(given)) {
            library = files.filter(f -> f.endsWith(name)).findFirst().orElseThrow(() -> new AssertionError("no " + name + " in " + given));
        }
        System.load(library.toString());
        TinyAsrNative recognizer = new TinyAsrNative();

        byte[] reason = new byte[256];
        Path noModel = Files.write(Files.createTempFile("tyba-no-model", ".tzf"), utf8("TZF7 and nothing of a model"));
        check(recognizer.load(utf8(noModel.toString()), utf8(noModel.toString()), reason) == 0, "a file that is no model was loaded");
        check(reason[0] != 0, "a refused file came with no reason");

        if (args.length > 1) {
            Path models = Paths.get(args[1]).toAbsolutePath();
            long model = recognizer.load(utf8(models.resolve("en-es-it-pt.tzf").toString()), utf8(models.resolve("silero_vad.onnx").toString()), reason);
            check(model != 0, "the model did not load: " + new String(reason, StandardCharsets.UTF_8).trim());
            long session = recognizer.open(model, utf8("en"), reason);
            check(session != 0, "no session: " + new String(reason, StandardCharsets.UTF_8).trim());

            float[] samples = samples(models.resolve("english.pcm"));
            long start = System.nanoTime();
            boolean wrote = false;
            for (int from = 0; from < samples.length; from += 800) {
                check(recognizer.hear(session, Arrays.copyOfRange(samples, from, Math.min(from + 800, samples.length))), "the session failed");
                // why: on a slow device the text may come only at the pauses, already final
                wrote |= recognizer.text(session, false).length > 0 || recognizer.text(session, true).length > 0;
            }
            check(recognizer.finish(session), "the session did not finish");
            String said = new String(recognizer.text(session, true), StandardCharsets.UTF_8);
            System.out.println(said + " (" + samples.length / 16 + " ms of sound in " + (System.nanoTime() - start) / 1_000_000 + " ms)");
            check(wrote, "no text while the person speaks");
            check(said.contains("what you can do for your country"), "not what the recording says");
            check(recognizer.text(session, false).length == 0, "text that is not final after the end");
            recognizer.close(session);
            recognizer.free(model);
        }
        System.out.println(library + " works on " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
    }

    private static float[] samples(Path recording) throws Exception {
        ByteBuffer bytes = ByteBuffer.wrap(Files.readAllBytes(recording)).order(ByteOrder.LITTLE_ENDIAN);
        float[] samples = new float[bytes.remaining() / 2];
        for (int i = 0; i < samples.length; i++) samples[i] = bytes.getShort() / 32768f;
        return samples;
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void check(boolean holds, String otherwise) {
        if (!holds) throw new AssertionError(otherwise);
    }
}

/** The app's own class of this name (`JniTinyAsr.jvmShared.kt`), whose functions the library finds by the names of the class and its package. */
class TinyAsrNative {
    native long load(byte[] speech, byte[] activity, byte[] reason);

    native long open(long model, byte[] language, byte[] reason);

    native boolean hear(long session, float[] samples);

    native boolean finish(long session);

    native byte[] text(long session, boolean committed);

    native void close(long session);

    native void free(long model);
}
