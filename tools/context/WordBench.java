package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * Types every word of a text, once right and once with a slip, and counts what autocorrect does.
 *
 *     WordBench <language> <xx.dict.gz> <xx.ctx or -> <sentences.txt> <how many> [show]
 */
public final class WordBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final TrieDictionary dict;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[1]))) {
            dict = TrieDictionary.read(in);
        }
        final Locale locale = new Locale(lang);
        final Suggester s = new Suggester(lang, dict, new UserDictionary(null, locale));
        ContextChecker c = null;
        if (!"-".equals(a[2])) {
            try (FileChannel ch = FileChannel.open(Paths.get(a[2]))) {
                c = new ContextChecker(s, new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
            }
        }
        final CostModel costs = CostModel.forLanguage(lang);
        final StringBuilder letters = new StringBuilder();
        for (String row : Languages.rowsOf(lang)) letters.append(row.trim());
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[3])));
        final Random r = new Random(11);
        Collections.shuffle(lines, r);
        final Map<String, Integer> unknown = new HashMap<>();
        int used = 0, words = 0, strange = 0, spoiled = 0, typos = 0, right = 0, wrong = 0, offered = 0, capitals = 0;
        int accents = 0, accentsRight = 0, accentsWrong = 0;
        for (String line : lines) {
            if (used++ >= Integer.parseInt(a[4])) break;
            for (int i = 0; i < line.length(); i++) {
                if (!Character.isLetter(line.charAt(i))) continue;
                final int start = i;
                while (i < line.length() && (Character.isLetter(line.charAt(i)) || ("'’".indexOf(line.charAt(i)) >= 0
                        && i + 1 < line.length() && Character.isLetter(line.charAt(i + 1))))) i++;
                final String w = line.substring(start, i).replace('’', '\'');
                final String lower = w.toLowerCase(locale);
                // names say nothing about the dictionary, except in German, where nouns look the same
                if (w.length() < 2 || !s.canSpell(w) || (Character.isUpperCase(w.charAt(0)) && !"de".equals(lang))
                        || (w.length() > 1 && Character.isUpperCase(w.charAt(1)))) continue;
                final Suggester.Context context = c == null ? null : c.contextAfter(line.substring(0, start));
                words++;
                final boolean known = s.isKnown(w);
                if (!known) {
                    strange++;
                    unknown.merge(w, 1, Integer::sum);
                }
                final String fix = s.suggest(w, 3, context).autoCorrection;
                if (fix != null && !fix.equalsIgnoreCase(w)) {
                    spoiled++;
                    if (a.length > 5) System.out.println("  " + w + " → " + fix + "   " + line);
                }
                if (!lower.equals(w) && start > 0) {
                    final String big = s.suggest(lower, 3, context).autoCorrection;
                    if (w.equals(big)) capitals++;
                }
                if (!known || lower.length() < 3) continue;
                final StringBuilder bare = new StringBuilder();
                for (char x : lower.toCharArray()) bare.append(CostModel.plain(x));
                if (!lower.contentEquals(bare) && !s.isKnown(bare.toString())) {
                    accents++;
                    final String fixed = s.suggest(bare.toString(), 3, context).autoCorrection;
                    if (w.equalsIgnoreCase(fixed)) accentsRight++; else if (fixed != null) accentsWrong++;
                }
                final int p = r.nextInt(lower.length());
                final int kind = r.nextInt(5);
                String z = null;
                if (kind < 3) { // a neighbouring key, or without the accent
                    if (CostModel.plain(lower.charAt(p)) != lower.charAt(p)) {
                        z = lower.substring(0, p) + CostModel.plain(lower.charAt(p)) + lower.substring(p + 1);
                    } else {
                        for (int k = 0; k < 100 && z == null; k++) {
                            final char x = letters.charAt(r.nextInt(letters.length()));
                            if (x != lower.charAt(p) && costs.substitution(lower.charAt(p), x) <= 0.6f) {
                                z = lower.substring(0, p) + x + lower.substring(p + 1);
                            }
                        }
                    }
                } else if (kind == 3) {
                    z = lower.substring(0, p) + lower.substring(p + 1);
                } else if (p + 1 < lower.length()) {
                    z = lower.substring(0, p) + lower.charAt(p + 1) + lower.charAt(p) + lower.substring(p + 2);
                }
                if (z == null || z.equals(lower) || s.isKnown(z)) continue;
                typos++;
                final Suggester.Result res = s.suggest(z, 3, context);
                if (res.autoCorrection != null) {
                    if (res.autoCorrection.equalsIgnoreCase(w)) right++; else wrong++;
                }
                boolean there = w.equalsIgnoreCase(res.autoCorrection);
                for (String o : res.suggestions) there |= o.equalsIgnoreCase(w);
                if (there) offered++;
            }
        }
        System.out.printf("%s: %d words, %.1f%% unknown, right words changed %.1f per 1000 | %d typos: %.0f%% fixed, %.0f%% made worse, "
                + "%.0f%% right word offered%s%n", lang, words, 100.0 * strange / words, 1000.0 * spoiled / words, typos,
                100.0 * right / typos, 100.0 * wrong / typos, 100.0 * offered / typos,
                (accents > 0 ? String.format(" | typed without accents: %.0f%% fixed, %.0f%% made worse", 100.0 * accentsRight / accents,
                        100.0 * accentsWrong / accents) : "") + ("de".equals(lang) ? " | capitals added: " + capitals : ""));
        if (a.length > 5) {
            final List<String> top = new ArrayList<>(unknown.keySet());
            top.sort((x, y) -> unknown.get(y) - unknown.get(x));
            System.out.println("  unknown: " + String.join(" ", top.subList(0, Math.min(60, top.size()))));
        }
    }
}
