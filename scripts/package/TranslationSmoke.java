package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

/**
 * Loads the translation library into Java the way the app does: sh scripts/package/device-library.sh translation check &lt;folder with it somewhere
 * inside&gt; [&lt;models&gt;]. Fails when it does not load, when it takes a file that is no model, or, with the folder of
 * `device-library.sh translation models`, when it does not translate.
 */
// why: only what Android 11 has too, since the device-libraries workflow also runs it there
public class TranslationSmoke {
    public static void main(String[] args) throws Exception {
        Path given = Paths.get(args[0]).toAbsolutePath();
        String name = System.mapLibraryName("tybatranslation");
        Path library;
        try (Stream<Path> files = Files.walk(given)) {
            library = files.filter(f -> f.endsWith(name)).findFirst().orElseThrow(() -> new AssertionError("no " + name + " in " + given));
        }
        System.load(library.toString());
        TinyTranslateNative translator = new TinyTranslateNative();

        byte[] reason = new byte[256];
        Path noModel = Files.write(Files.createTempFile("tyba-no-model", ".ttpack"), utf8("TTPACK03 and nothing of a model"));
        check(translator.load(paths(noModel, noModel, noModel, noModel, noModel), utf8("pt"), reason) == 0, "a file that is no model was loaded");
        check(reason[0] != 0, "a refused file came with no reason");

        if (args.length > 1) {
            Path models = Paths.get(args[1]).toAbsolutePath();
            Path[] files = Stream.of("core", "en", "en_in", "pt", "pt_out").map(f -> models.resolve(f + ".ttpack")).toArray(Path[]::new);
            long model = translator.load(paths(files), utf8("pt-BR"), reason);
            check(model != 0, "the model did not load: " + new String(reason, StandardCharsets.UTF_8).trim());
            long start = System.nanoTime();
            String translated = new String(translator.translate(model, utf8("Good morning!")), StandardCharsets.UTF_8);
            System.out.println(translated + " (" + (System.nanoTime() - start) / 1_000_000 + " ms)");
            check(translated.equals("Bom dia!"), "not the translation");
            translator.free(model);
        }
        System.out.println(library + " works on " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
    }

    private static byte[][] paths(Path... files) {
        return Stream.of(files).map(f -> utf8(f.toString())).toArray(byte[][]::new);
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void check(boolean holds, String otherwise) {
        if (!holds) throw new AssertionError(otherwise);
    }
}

/** The app's own class of this name (`JniTinyTranslate.jvmShared.kt`), whose functions the library finds by the names of the class and its package. */
class TinyTranslateNative {
    native long load(byte[][] files, byte[] language, byte[] reason);

    native byte[] translate(long model, byte[] text);

    native void free(long model);
}
