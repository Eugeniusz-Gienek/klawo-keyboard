/*
 * Copyright (C) 2026 Eugeniusz Gienek
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * Lost spaces: two words of a real sentence typed as one, without the space or with a key above the
 * space bar in its place, and with a typo in none, one or both of them. And the other way round:
 * how often are words torn apart that should stay whole?
 *
 * SpaceBench lang dict.gz context.ctx|- sentences.txt how-many [show]
 */
public final class SpaceBench {
    private static final String[] KINDS = {"no space", "wrong key"};

    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final Suggester s;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[1]))) {
            s = new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new java.util.Locale(lang)));
        }
        ContextChecker c = null;
        if (!a[2].equals("-")) {
            // -Dgrammar=xx.gram: with the endings model
            GrammarModel g = null;
            if (System.getProperty("grammar") != null) {
                try (FileChannel ch = FileChannel.open(Paths.get(System.getProperty("grammar")))) {
                    g = new GrammarModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), lang);
                }
            }
            try (FileChannel ch = FileChannel.open(Paths.get(a[2]))) {
                c = new ContextChecker(s, new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())), g);
            }
        }
        final boolean show = a.length > 5 && a[5].equals("show");
        final CostModel costs = CostModel.forLanguage(lang, letters(a[1]));
        final String letters = new String(letters(a[1])).replaceAll("[^\\p{L}]", "");
        final String above = Languages.aboveSpace(lang);
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[3])));
        final Random r = new Random(11);
        Collections.shuffle(lines, r);
        final int[][] n = new int[2][3], right = new int[2][3], wrong = new int[2][3], offered = new int[2][3];
        int real = 0, whole = 0, torn = 0, unknown = 0, unknownTorn = 0, typos = 0, typoRight = 0, typoWrong = 0, typoTorn = 0;
        long time = 0;
        int calls = 0;
        int used = 0;
        for (String line : lines) {
            if (used >= Integer.parseInt(a[4])) break;
            line = line.trim();
            if (line.length() < 12 || line.length() > 200) continue;
            final List<int[]> spans = spans(line);
            if (spans.size() < 3) continue;
            used++;
            for (int[] sp : spans) { // right words, the ones the dictionary doesn't know are at risk
                final String w = line.substring(sp[0], sp[1]).replace('’', '\'');
                if (w.length() < 2 || glued(line, sp)) continue;
                whole++;
                final boolean known = s.isKnown(w);
                if (!known && Character.isUpperCase(w.charAt(0))) continue; // a name, those are never touched
                if (!known) unknown++;
                final Suggester.Context ctx = c == null ? null : c.contextAfter(line.substring(0, sp[0]));
                final String fix = s.suggest(w, 3, ctx).autoCorrection;
                if (fix != null && fix.indexOf(' ') > 0) {
                    if (known) torn++; else unknownTorn++;
                    if (show) System.out.println("   U " + w + " → " + fix + " | " + line);
                }
            }
            for (int tries = 0; tries < 20; tries++) { // one word with a typo
                final int[] sp = spans.get(r.nextInt(spans.size()));
                final String w = line.substring(sp[0], sp[1]).replace('’', '\'');
                if (w.length() < 3 || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w)) continue;
                final String z = typo(w, r, letters, costs);
                if (s.isKnown(z)) continue;
                typos++;
                final Suggester.Context ctx = c == null ? null : c.contextAfter(line.substring(0, sp[0]));
                final String fix = s.suggest(z, 3, ctx).autoCorrection;
                if (fix == null) break;
                if (fix.equalsIgnoreCase(w)) typoRight++; else typoWrong++;
                if (fix.indexOf(' ') > 0) {
                    typoTorn++;
                    if (show) System.out.println("   T " + z + " (" + w + ") → " + fix + " | " + line);
                }
                break;
            }
            for (int tries = 0; tries < 20; tries++) { // two words, the space is lost
                final int k = r.nextInt(spans.size() - 1);
                final int[] x = spans.get(k), y = spans.get(k + 1);
                if (y[0] != x[1] + 1 || line.charAt(x[1]) != ' ' || Character.isUpperCase(line.charAt(y[0]))
                        || (k > 0 && Character.isUpperCase(line.charAt(x[0])))) continue;
                final String v = line.substring(x[0], x[1]).replace('’', '\''), w = line.substring(y[0], y[1]).replace('’', '\'');
                if (!s.isInUse(v.toLowerCase()) || !s.isInUse(w)) continue;
                final int kind = r.nextInt(10) < 6 ? 0 : 1, bad = r.nextInt(3);
                final boolean first = bad == 2 || (bad == 1 && r.nextBoolean());
                final boolean second = bad == 2 || (bad == 1 && !first);
                if ((first && v.length() < 2) || (second && w.length() < 2)) continue;
                final String z = (first ? typo(v, r, letters, costs) : v)
                        + (kind == 0 ? "" : String.valueOf(above.charAt(r.nextInt(above.length()))))
                        + (second ? typo(w, r, letters, costs) : w);
                n[kind][bad]++;
                if (s.isKnown(z)) {
                    real++;
                    if (show) System.out.println("   R " + z + " (" + v + " " + w + ") | " + line);
                }
                final Suggester.Context ctx = c == null ? null : c.contextAfter(line.substring(0, x[0]));
                final long t = System.nanoTime();
                final Suggester.Result res = s.suggest(z, 3, ctx);
                time += System.nanoTime() - t;
                calls++;
                final boolean ok = (v + " " + w).equalsIgnoreCase(res.autoCorrection);
                if (ok) right[kind][bad]++;
                else if (res.autoCorrection != null) wrong[kind][bad]++;
                for (String o : res.suggestions) if (o.equalsIgnoreCase(v + " " + w)) { offered[kind][bad]++; break; }
                if (show && !ok) System.out.println("   S " + z + " (" + v + " " + w + ") → " + res.autoCorrection + " " + res.suggestions);
                break;
            }
        }
        System.out.printf("%s: %d sentences; %d lost spaces made a real word; %.2f ms each%n", lang, used, real, time / 1e6 / Math.max(1, calls));
        for (int k = 0; k < 2; k++) {
            for (int b = 0; b < 3; b++) {
                System.out.printf("  %-9s typos in %d of the words: %5d, fixed %.0f%%, made worse %.0f%%, right words on the bar %.0f%%%n", KINDS[k], b,
                        n[k][b], 100.0 * right[k][b] / n[k][b], 100.0 * wrong[k][b] / n[k][b], 100.0 * offered[k][b] / n[k][b]);
            }
        }
        System.out.printf("  %d right words, torn apart: %d of the %d unknown ones, %d known ones, %.2f per 1000%n", whole, unknownTorn,
                unknown, torn, 1000.0 * (unknownTorn + torn) / whole);
        System.out.printf("  %d typos in one word: fixed %.1f%%, made worse %.1f%%, torn apart %.2f%%%n", typos, 100.0 * typoRight / typos,
                100.0 * typoWrong / typos, 100.0 * typoTorn / typos);
    }

    private static char[] letters(final String dict) throws Exception {
        try (InputStream in = new GZIPInputStream(new FileInputStream(dict))) {
            return TrieDictionary.read(in).mAlphabet;
        }
    }

    /** A key next to the right one, two swapped letters, a missing or a doubled one. */
    static String typo(final String w, final Random r, final String letters, final CostModel costs) {
        for (int tries = 0; tries < 400; tries++) {
            final int kind = r.nextInt(10), p = r.nextInt(w.length());
            if (kind < 5) {
                final char x = letters.charAt(r.nextInt(letters.length()));
                if (x == w.charAt(p) || costs.substitution(w.charAt(p), x) != 0.6f) continue;
                return w.substring(0, p) + x + w.substring(p + 1);
            }
            if (w.length() < 3) continue;
            if (kind < 7) return w.substring(0, p) + w.substring(p + 1);
            if (kind < 9 && p > 0 && w.charAt(p) != w.charAt(p - 1)) {
                return w.substring(0, p - 1) + w.charAt(p) + w.charAt(p - 1) + w.substring(p + 1);
            }
            if (kind == 9) return w.substring(0, p) + w.charAt(p) + w.substring(p);
        }
        return w;
    }

    private static boolean glued(final String line, final int[] sp) {
        return (sp[0] > 0 && "-@/._#&0123456789".indexOf(line.charAt(sp[0] - 1)) >= 0)
                || (sp[1] < line.length() && "-@/_&0123456789".indexOf(line.charAt(sp[1])) >= 0);
    }

    private static List<int[]> spans(final String t) {
        final List<int[]> out = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            if (!Character.isLetter(t.charAt(i))) continue;
            final int start = i;
            while (i < t.length() && (Character.isLetter(t.charAt(i)) || ((t.charAt(i) == '\'' || t.charAt(i) == '’')
                    && i + 1 < t.length() && Character.isLetter(t.charAt(i + 1))))) i++;
            out.add(new int[] {start, i});
        }
        return out;
    }
}
