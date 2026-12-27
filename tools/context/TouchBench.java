package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * How much better does autocorrect get if it knows where each letter was touched? Types real sentences
 * with a finger that misses the middle of the keys, more or less.
 *
 * TouchBench lang dict.gz context.ctx|- sentences.txt count inaccuracy…
 *
 * The inaccuracy is the standard deviation in key sizes: 0.2 for careful typing, 0.3 for a hurry.
 */
public final class TouchBench {
    private static final float AROUND = 1.6f * 1.6f;

    private static final class Key {
        final char letter;
        final float x;
        final float y;

        Key(final char letter, final float x, final float y) {
            this.letter = letter;
            this.x = x;
            this.y = y;
        }

        float distance(final float px, final float py) {
            return (px - x) * (px - x) + (py - y) * (py - y);
        }
    }

    private static Touch touch(final List<Key> keys, final Key meant, final float off, final Random r) {
        final float x = meant.x + (float) r.nextGaussian() * off;
        final float y = meant.y + (float) r.nextGaussian() * off * 0.8f; // keys are higher than wide
        Key hit = meant;
        for (Key k : keys) {
            // whole keys, not circles: first the row, then the column
            if (Math.abs(y - k.y) <= 0.5f && Math.abs(x - k.x) <= 0.5f) hit = k;
        }
        final StringBuilder near = new StringBuilder();
        final List<Float> distances = new ArrayList<>();
        for (Key k : keys) {
            if (k == hit || k.distance(x, y) > AROUND) continue;
            near.append(k.letter);
            distances.add(k.distance(x, y));
        }
        final float[] d = new float[distances.size()];
        for (int i = 0; i < d.length; i++) d[i] = distances.get(i);
        return new Touch(hit.letter, near.toString().toCharArray(), d, hit.distance(x, y));
    }

    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final Locale locale = new Locale(lang);
        final TrieDictionary dict;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[1]))) {
            dict = TrieDictionary.read(in);
        }
        final Suggester s = new Suggester(lang, dict, new UserDictionary(null, locale));
        ContextChecker c = null;
        if (!"-".equals(a[2])) {
            try (FileChannel ch = FileChannel.open(Paths.get(a[2]))) {
                c = new ContextChecker(s, new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
            }
        }
        final List<Key> keys = new ArrayList<>();
        final String[] rows = Languages.rowsOf(lang);
        int widest = 0;
        for (int r = 0; r < 3; r++) widest = Math.max(widest, rows[r].length());
        for (int r = 0; r < 3; r++) {
            final float from = "uk".equals(lang) ? 0f : (widest - rows[r].length()) / 2f;
            for (int k = 0; k < rows[r].length(); k++) {
                if (rows[r].charAt(k) != ' ') keys.add(new Key(rows[r].charAt(k), from + k, r));
            }
        }
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[3])));
        Collections.shuffle(lines, new Random(5));
        for (int arg = 5; arg < a.length; arg++) {
            final float off = Float.parseFloat(a[arg]);
            final Random r = new Random(7);
            int words = 0, typos = 0, letters = 0, slips = 0, strange = 0, slipsLeft = 0, strangeWrong = 0, strangeWrongLeft = 0;
            final int[] right = new int[3], wrong = new int[3], spoiled = new int[3], offered = new int[3],
                    spoiledStrange = new int[3];
            for (int n = 0; n < Math.min(lines.size(), Integer.parseInt(a[4])); n++) {
                final String line = lines.get(n);
                for (int i = 0; i < line.length(); i++) {
                    if (!Character.isLetter(line.charAt(i))) continue;
                    final int start = i;
                    while (i < line.length() && Character.isLetter(line.charAt(i))) i++;
                    final String w = line.substring(start, i);
                    final String lower = w.toLowerCase(locale);
                    if (lower.length() < 2 || !s.canSpell(w) || lower.length() != w.length()
                            || Character.isUpperCase(w.charAt(w.length() - 1))) continue;
                    final Touch[] touches = new Touch[lower.length()];
                    final StringBuilder typed = new StringBuilder();
                    // the dictionary decides between two keys
                    final Touch[] chosen = new Touch[lower.length()];
                    final StringBuilder helped = new StringBuilder();
                    for (int p = 0; p < lower.length(); p++) {
                        Key meant = null;
                        for (Key k : keys) if (k.letter == lower.charAt(p)) meant = k;
                        touches[p] = meant == null ? null : touch(keys, meant, off, r);
                        final char t = meant == null ? lower.charAt(p) : touches[p].typed;
                        typed.append(p == 0 && Character.isUpperCase(w.charAt(0)) ? Character.toUpperCase(t) : t);
                        letters++;
                        if (t != lower.charAt(p)) slips++;
                        chosen[p] = touches[p];
                        if (touches[p] != null) {
                            final char best = s.meant(helped.toString().toLowerCase(locale), touches[p], Collections.<Suggester>emptyList());
                            if (best != t) chosen[p] = touches[p].as(best);
                        }
                        final char h = chosen[p] == null ? t : chosen[p].typed;
                        if (h != lower.charAt(p)) slipsLeft++;
                        helped.append(p == 0 && Character.isUpperCase(w.charAt(0)) ? Character.toUpperCase(h) : h);
                    }
                    final boolean known = s.isKnown(w);
                    if (known) words++;
                    final boolean typo = !typed.toString().equalsIgnoreCase(w);
                    final boolean typoLeft = !helped.toString().equalsIgnoreCase(w);
                    if (!known) {
                        if (typo) strangeWrong++;
                        if (typoLeft) strangeWrongLeft++;
                    }
                    // a name or a new word, typed right: leave it alone
                    if (!known && (typo || Character.isUpperCase(w.charAt(0)))) continue;
                    if (!known) strange++;
                    if (typo) typos++;
                    final Suggester.Context context = c == null ? null : c.contextAfter(line.substring(0, start));
                    for (int k = 0; k < 3; k++) {
                        final Suggester.Result res = s.suggest((k == 2 ? helped : typed).toString(), 3, context,
                                k == 0 ? null : k == 1 ? touches : chosen);
                        if (k == 2) { // here it only matters what comes out in the end
                            final String out = res.autoCorrection == null ? helped.toString() : res.autoCorrection;
                            if (out.equalsIgnoreCase(w)) {
                                if (typo) right[k]++;
                            } else if (!typo) {
                                (known ? spoiled : spoiledStrange)[k]++;
                            } else if (res.autoCorrection != null) {
                                wrong[k]++;
                            }
                            continue;
                        }
                        final String fix = res.autoCorrection;
                        if (!typo) {
                            if (fix != null && !fix.equalsIgnoreCase(w)) (known ? spoiled : spoiledStrange)[k]++;
                            continue;
                        }
                        if (fix != null && fix.equalsIgnoreCase(w)) right[k]++; else if (fix != null) wrong[k]++;
                        boolean there = w.equalsIgnoreCase(fix);
                        for (String o : res.suggestions) there |= o.equalsIgnoreCase(w);
                        if (there) offered[k]++;
                    }
                }
            }
            System.out.printf("%s %.2f: %d words, %.1f%% of letters slipped, %.2f%% if the dictionary decides, %.1f%% of words;"
                    + " unknown words slipped: %d, now %d%n", lang, off, words, 100f * slips / letters, 100f * slipsLeft / letters,
                    100f * typos / words, strangeWrong, strangeWrongLeft);
            for (int k = 0; k < 3; k++) {
                System.out.printf("   %s: %.1f%% fixed, %.1f%% made worse, %.1f%% offered, right words changed %.2f per 1000, "
                        + "unknown ones %.1f%%, words wrong in the end %.2f%%%n", k == 0 ? "as before     " : k == 1 ? "knows the spot" : "and decides   ", 100f * right[k] / typos,
                        100f * wrong[k] / typos, 100f * offered[k] / typos, 1000f * spoiled[k] / (words - typos), 100f * spoiledStrange[k] / Math.max(1, strange),
                        100f * (typos - right[k] + spoiled[k]) / words);
            }
        }
    }
}
