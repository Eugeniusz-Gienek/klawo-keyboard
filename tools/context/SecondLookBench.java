package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Typos autocorrected as you press space, and looked at once more when the next word is finished: how often is each
 * right? And right words the dictionary doesn't know, how many of them does the second look change?
 *
 *     SecondLookBench <language> <xx.dict.gz> <xx.ctx> <xx.gram or -> <sentences.txt> <how many typos>
 */
public final class SecondLookBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final ContextChecker c = Bench.load(lang, a[1], a[2], a[3]);
        final Suggester s = c.suggester();
        final CostModel costs = CostModel.forLanguage(lang);
        final String letters = Bench.letters(lang);
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[4])));
        final Random r = new Random(5);
        Collections.shuffle(lines, r);
        final int max = Integer.parseInt(a[5]);
        int typos = 0, rightBefore = 0, wrongBefore = 0, rightAfter = 0, wrongAfter = 0, better = 0, worse = 0;
        int unknown = 0, unknownBefore = 0, unknownAfter = 0;
        for (String line : lines) {
            if (typos >= max) break;
            line = line.trim();
            if (line.length() < 12 || line.length() > 160) continue;
            final String full = line + (line.matches(".*[.!?…]$") ? " " : ". ");
            final List<int[]> sp = Bench.spans(full, s);
            if (sp.size() < 3) continue;
            for (int k = 0; k + 1 < sp.size(); k++) { // right, but unknown
                final int[] q = sp.get(k);
                final String w = full.substring(q[0], q[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || s.isKnown(w.replace('’', '\''))
                        || "-@/._".indexOf(q[0] > 0 ? full.charAt(q[0] - 1) : ' ') >= 0) continue;
                unknown++;
                final String before = full.substring(0, q[0]);
                final String now = s.suggest(w, 3, c.contextAfter(before)).autoCorrection;
                if (now != null) unknownBefore++;
                final String then = c.secondLook(before, w, now == null ? w : now, full.substring(q[1], Bench.end(sp, k + 1, full)));
                if (now != null || then != null) unknownAfter++;
            }
            for (int tries = 0; tries < 60; tries++) {
                final int k = r.nextInt(sp.size() - 1);
                final int[] p = sp.get(k);
                final String w = full.substring(p[0], p[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w.replace('’', '\''))) continue;
                final String z = Bench.slip(w, r, costs, letters);
                if (z == null || z.length() < 2 || s.isKnown(z)) continue;
                typos++;
                final String before = full.substring(0, p[0]);
                final String now = s.suggest(z, 3, c.contextAfter(before)).autoCorrection;
                final String then = c.secondLook(before, z, now == null ? z : now, full.substring(p[1], Bench.end(sp, k + 1, full)));
                final String last = then != null ? then : now;
                final boolean okBefore = w.equalsIgnoreCase(now), okAfter = w.equalsIgnoreCase(last);
                if (now != null) { if (okBefore) rightBefore++; else wrongBefore++; }
                if (last != null) { if (okAfter) rightAfter++; else wrongAfter++; }
                if (okAfter && !okBefore) better++;
                if (okBefore && !okAfter) worse++;
                break;
            }
        }
        System.out.printf("%s: %d typos. As you type: %.1f%% right / %.1f%% wrong. After the next word: %.1f%% right / %.1f%% wrong%n",
                lang, typos, 100.0 * rightBefore / typos, 100.0 * wrongBefore / typos, 100.0 * rightAfter / typos, 100.0 * wrongAfter / typos);
        System.out.printf("  the second look put %d right and %d wrong%n", better, worse);
        System.out.printf("  %d right words the dictionary doesn't know: changed as you type %.1f%%, after the next word %.1f%%%n",
                unknown, 100.0 * unknownBefore / Math.max(1, unknown), 100.0 * unknownAfter / Math.max(1, unknown));
    }
}
