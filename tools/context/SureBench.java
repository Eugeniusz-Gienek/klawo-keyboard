package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * If the keyboard changed a real word by itself once the next word is there, from which hint score on: how many right
 * words would it change, and how many slips that make another real word ("that us the") would it put right?
 *
 *     SureBench <language> <xx.dict.gz> <xx.ctx> <xx.gram or -> <sentences.txt> <how many>
 */
public final class SureBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        // see everything down to one step below the hint threshold
        ContextChecker.THRESHOLD -= 1f;
        ContextChecker.THRESHOLD_EARLY -= 1f;
        final ContextChecker c = Bench.load(lang, a[1], a[2], a[3]);
        final Suggester s = c.suggester();
        final CostModel costs = CostModel.forLanguage(lang);
        final String letters = Bench.letters(lang);
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[4])));
        final Random r = new Random(11);
        Collections.shuffle(lines, r);
        final float[] levels = {-1f, -0.5f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f};
        final long[] changed = new long[levels.length], fixed = new long[levels.length], wrong = new long[levels.length];
        long words = 0;
        int slips = 0, used = 0;
        for (String line : lines) {
            if (used >= Integer.parseInt(a[5])) break;
            line = line.trim();
            if (line.length() < 12 || line.length() > 160) continue;
            final String full = line + (line.matches(".*[.!?…]$") ? " " : ". ");
            final List<int[]> sp = Bench.spans(full, s);
            if (sp.size() < 3) continue;
            used++;
            words += sp.size();
            for (int k = 0; k < sp.size(); k++) {
                final ContextChecker.Hint h = c.checkAt(full.substring(0, Bench.end(sp, k + 1, full)), sp.get(k)[0]);
                for (int z = 0; z < levels.length; z++) if (h != null && h.score - 1 >= levels[z]) changed[z]++;
            }
            for (int tries = 0; tries < 60; tries++) {
                final int k = r.nextInt(sp.size());
                final int[] p = sp.get(k);
                final String w = full.substring(p[0], p[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w.replace('’', '\''))) continue;
                final String z = Bench.slip(w, r, costs, letters);
                if (z == null || !s.isInUse(z)) continue;
                slips++;
                final String bad = full.substring(0, p[0]) + z + full.substring(p[1]);
                final ContextChecker.Hint h = c.checkAt(bad.substring(0, Bench.end(sp, k + 1, full) + z.length() - w.length()), p[0]);
                for (int q = 0; q < levels.length; q++) {
                    if (h == null || h.score - 1 < levels[q]) continue;
                    if (h.suggestion.equalsIgnoreCase(w)) fixed[q]++; else wrong[q]++;
                }
                break;
            }
        }
        System.out.printf("%s: %d words, %d slips that make another real word; once the next word is there:%n", lang, words, slips);
        for (int z = 0; z < levels.length; z++) {
            System.out.printf("  score ≥ %4.1f: right words changed %.3f per 1000, slips put right %.1f%%, changed to another wrong word %.1f%%%n",
                    levels[z], 1000.0 * changed[z] / words, 100.0 * fixed[z] / slips, 100.0 * wrong[z] / slips);
        }
        System.out.printf("  (the keyboard changes real words from %.1f on, hints from 0)%n", ContextChecker.SURE);
    }
}
