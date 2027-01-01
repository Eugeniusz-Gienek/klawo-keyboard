package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * What the science words cost in ordinary texts (they shouldn't do any harm there), and what they're good for with
 * science words.
 *
 *     ScienceBench <language> <xx.dict.gz> <xx.ctx> <xx.gram or -> <science/xx.dict.gz> <sentences.txt> <science words.txt> <how many>
 */
public final class ScienceBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final ContextChecker c = Bench.load(lang, a[1], a[2], a[3]);
        final Suggester s = c.suggester();
        final TrieDictionary science;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[4]))) {
            science = TrieDictionary.read(in);
        }
        final int max = Integer.parseInt(a[7]);
        for (int on = 0; on < 2; on++) {
            s.setScience(on == 1 ? science : null);
            ordinary(on == 1 ? "on " : "off", c, s, lang, a[5], max);
        }
        for (int on = 0; on < 2; on++) {
            s.setScience(on == 1 ? science : null);
            terms(on == 1 ? "on " : "off", s, lang, a[6]);
        }
    }

    private static void ordinary(final String name, final ContextChecker c, final Suggester s, final String lang, final String file,
            final int max) throws Exception {
        final CostModel costs = CostModel.forLanguage(lang);
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(file)));
        final Random r = new Random(5);
        Collections.shuffle(lines, r);
        int typos = 0, right = 0, wrong = 0, words = 0, changed = 0, shown = 0, special = 0, bar = 0;
        for (String line : lines) {
            if (typos >= max) break;
            if (line.length() < 12 || line.length() > 160) continue;
            final List<int[]> spans = Bench.spans(line, s);
            if (spans.size() < 3) continue;
            final List<String> before = new ArrayList<>();
            for (int[] p : spans) {
                final String w = line.substring(p[0], p[1]);
                final float mood = s.scienceIn(before);
                if (w.length() > 1 && !Character.isUpperCase(w.charAt(0))) {
                    words++;
                    final Suggester.Result whole = s.suggest(w, 3, c.contextAfter(line.substring(0, p[0])), null, mood);
                    if (whole.autoCorrection != null) changed++;
                    final String half = w.substring(0, (w.length() + 1) / 2);
                    final Suggester.Result q = s.suggest(half, 3, c.contextAfter(line.substring(0, p[0])), null, mood);
                    if (w.length() > 3) {
                        shown++;
                        if (!q.science.isEmpty()) special++;
                        if (shows(q, w)) bar++;
                    }
                }
                before.add(w.toLowerCase(new Locale(lang)));
            }
            for (int tries = 0; tries < 60; tries++) {
                final int[] p = spans.get(r.nextInt(spans.size()));
                final String w = line.substring(p[0], p[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w)) continue;
                final String z = Bench.slip(w, r, costs, Bench.letters(lang));
                if (z == null || z.length() < 2 || s.bucket(z.toLowerCase(new Locale(lang))) > 0) continue;
                typos++;
                final String fix = s.suggest(z, 3, c.contextAfter(line.substring(0, p[0])), null, 0f).autoCorrection;
                if (w.equalsIgnoreCase(fix)) right++; else if (fix != null) wrong++;
                break;
            }
        }
        System.out.printf("%s science %s: %d typos in ordinary words %.1f%% right / %.1f%% wrong; right words changed %.2f per 1000; "
                + "half a word typed: it's on the bar %.1f%%, a science word is %.1f%%%n", lang, name, typos, 100.0 * right / typos, 100.0 * wrong / typos,
                1000.0 * changed / words, 100.0 * bar / shown, 100.0 * special / shown);
    }

    /** What's visible: one less than asked for. */
    private static boolean shows(final Suggester.Result r, final String w) {
        return r.suggestions.subList(0, Math.min(2, r.suggestions.size())).contains(w);
    }

    private static void terms(final String name, final Suggester s, final String lang, final String file) throws Exception {
        final CostModel costs = CostModel.forLanguage(lang);
        final Random r = new Random(7);
        int n = 0, known = 0, changed = 0, typos = 0, right = 0, wrong = 0, offered = 0;
        final int[] half = new int[3];
        final List<String> missing = new ArrayList<>();
        for (String w : Files.readAllLines(Paths.get(file))) {
            if (w.isEmpty()) continue;
            n++;
            if (s.isKnown(w)) known++; else missing.add(w);
            if (s.suggest(w, 3).autoCorrection != null) changed++;
            for (int m = 0; m < 3; m++) {
                if (shows(s.suggest(w.substring(0, (w.length() + 1) / 2), 3, null, null, m * 14f), w)) half[m]++;
            }
            for (int k = 0; k < 20; k++) {
                final String z = Bench.slip(w, r, costs, Bench.letters(lang));
                if (z == null || s.bucket(z) > 0) continue;
                typos++;
                final Suggester.Result x = s.suggest(z, 3);
                if (w.equals(x.autoCorrection)) right++; else if (x.autoCorrection != null) wrong++;
                if (w.equals(x.autoCorrection) || shows(x, w)) offered++;
            }
        }
        System.out.printf("%s science %s: %d science words: %.0f%% known, %.1f%% changed into something else; %d typos in them: %.0f%% right / %.1f%% wrong, "
                + "%.0f%% on the bar; half typed, on the bar: %.0f%%, after one science word %.0f%%, after two %.0f%%; unknown: %s%n", lang, name, n, 100.0 * known / n,
                100.0 * changed / n, typos, 100.0 * right / typos, 100.0 * wrong / typos, 100.0 * offered / typos, 100.0 * half[0] / n,
                100.0 * half[1] / n, 100.0 * half[2] / n, missing.size() > 40 ? missing.size() : missing);
    }
}
