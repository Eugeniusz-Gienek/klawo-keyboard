package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The past tense on sentences the models haven't seen: of зробив, зробила, зробило, зробили (zrobił, zrobiła...),
 * how often does the keyboard put the one from the sentence first, with and without looking for who it's about?
 *
 *     PastBench <uk|pl> <xx.dict.gz> <xx.ctx> <xx.gram or -> <sentences.txt> <how many>
 */
public final class PastBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final ContextChecker c = Bench.load(lang, a[1], a[2], a[3]);
        final Suggester s = c.suggester();
        final float[] points = {0f, 10f, 20f, 30f, 40f};
        final int[] right = new int[points.length], rightWith = new int[points.length];
        int n = 0, with = 0;
        int used = 0;
        for (String line : Files.readAllLines(Paths.get(a[4]))) {
            if (used++ >= Integer.parseInt(a[5])) break;
            final String text = line.replace('’', '\'') + " ";
            int i = 0;
            while (i < text.length()) {
                if (!Character.isLetter(text.charAt(i))) {
                    i++;
                    continue;
                }
                final int start = i;
                while (i < text.length() && (Character.isLetter(text.charAt(i)) || text.charAt(i) == '\'')) i++;
                final String w = text.substring(start, i);
                if (!w.equals(w.toLowerCase(Locale.ROOT)) || s.pastOf(w) == Suggester.NOBODY) continue;
                final Set<String> forms = forms(s, lang, w);
                if (forms.size() < 2) continue;
                n++;
                final String before = text.substring(0, start);
                final boolean found = subjectFound(c, before, w);
                if (found) with++;
                for (int k = 0; k < points.length; k++) {
                    ContextChecker.sSubjectPoints = points[k];
                    final Suggester.Context x = c.contextAfter(before);
                    String best = null;
                    float bestScore = -1e9f;
                    for (String f : forms) {
                        final float score = s.bucket(f) + x.boost(f);
                        if (score > bestScore) {
                            bestScore = score;
                            best = f;
                        }
                    }
                    if (w.equals(best)) {
                        right[k]++;
                        if (found) rightWith[k]++;
                    }
                }
            }
        }
        System.out.printf("%s: %d past forms, for %d of them (%.0f%%) a word before says who it's about%n",
                lang, n, with, 100.0 * with / n);
        for (int k = 0; k < points.length; k++) {
            System.out.printf("  %2.0f points: the right one first %.1f%% (%.1f%% where it's said who)%n",
                    points[k], 100.0 * right[k] / n, 100.0 * rightWith[k] / Math.max(1, with));
        }
    }

    /** Does a word before it say who it's about? Then the right form gets the points. */
    private static boolean subjectFound(final ContextChecker c, final String before, final String w) {
        ContextChecker.sSubjectPoints = 0f;
        final float without = c.contextAfter(before).boost(w);
        ContextChecker.sSubjectPoints = 7f;
        return c.contextAfter(before).boost(w) != without;
    }

    /** зробив, зробила, зробило, зробили, and whatever else of those is a word. */
    private static Set<String> forms(final Suggester s, final String lang, final String w) {
        final Set<String> out = new LinkedHashSet<>();
        final List<String> stems = new ArrayList<>();
        final List<String> endings = new ArrayList<>();
        String suffix = "";
        String core = w;
        if (lang.equals("uk")) {
            if (w.length() > 5 && (w.endsWith("ся") || w.endsWith("сь"))) {
                suffix = w.substring(w.length() - 2);
                core = w.substring(0, w.length() - 2);
            }
            if (core.endsWith("в")) {
                stems.add(core.substring(0, core.length() - 1));
                if (core.endsWith("ов")) stems.add(core.substring(0, core.length() - 2));
            } else {
                stems.add(core.substring(0, core.length() - 2));
            }
            for (String e : new String[] {"в", "ов", "ла", "ло", "ли"}) endings.add(e);
        } else {
            for (String e : new String[] {"ła", "ło", "li", "ły", "ł"}) {
                if (core.endsWith(e)) {
                    stems.add(core.substring(0, core.length() - e.length()));
                    break;
                }
            }
            for (String e : new String[] {"ł", "ła", "ło", "li", "ły"}) endings.add(e);
        }
        for (String stem : stems) {
            for (String e : endings) {
                for (String x : suffix.isEmpty() ? new String[] {""} : new String[] {"ся", "сь"}) {
                    final String f = stem + e + x;
                    if (s.isInUse(f) && s.pastOf(f) != Suggester.NOBODY) out.add(f);
                }
            }
            if (lang.equals("pl") && stem.endsWith("a") && s.isInUse(stem.substring(0, stem.length() - 1) + "eli")) {
                out.add(stem.substring(0, stem.length() - 1) + "eli");
            }
        }
        out.add(w);
        return out;
    }
}
