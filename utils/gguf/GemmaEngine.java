package dev.patrickgold.florisboard.ime.nlp.wm;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Desktop JNI smoke test using synthetic English contexts and a local model. */
public final class GemmaEngine {
    private native long open(String path);
    private native void reset(long handle);
    private native void close(long handle);
    private native byte[] next(long handle, byte[] prefix, double[] scores);

    private String predict(long handle, String prefix) {
        double[] scores = new double[6];
        long start = System.nanoTime();
        byte[] bytes = next(handle, prefix.getBytes(StandardCharsets.UTF_8), scores);
        if (bytes == null) throw new AssertionError("No whole words");
        String[] words = new String(bytes, StandardCharsets.UTF_8).split("\n");
        if (words.length < 1 || words.length > scores.length) throw new AssertionError();
        for (int i = 0; i < words.length; ++i) {
            if (!words[i].matches("[a-z']+") || !(scores[i] > 0 && scores[i] <= 1)
                    || (i > 0 && scores[i] > scores[i - 1])) throw new AssertionError();
        }
        System.out.println(Arrays.toString(words) + " " + Arrays.toString(scores)
                + " in " + (System.nanoTime() - start) / 1000000 + " ms");
        return words[0];
    }

    public static void main(String[] args) {
        System.load(args[0]);
        GemmaEngine engine = new GemmaEngine();
        long handle = engine.open(args[1]);
        if (handle == 0) throw new AssertionError("GGUF open failed");
        try {
            String first = engine.predict(handle, "The capital of France is");
            engine.predict(handle, "The capital of France is " + first);
            engine.reset(handle);
            engine.reset(handle);
            if (!first.equals(engine.predict(handle, "The capital of France is"))) throw new AssertionError();
            engine.predict(handle, "How are");
            if (!first.equals(engine.predict(handle, "The capital of France is"))) throw new AssertionError();
        } finally {
            engine.close(handle);
        }
    }
}
