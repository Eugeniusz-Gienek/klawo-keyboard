package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.zip.GZIPInputStream;

/**
 * Does counting words help? "Types" the first half of somebody's text, then makes typos in the
 * second half and compares autocorrect and word completion with and without the counts.
 *
 *     UsageBench <assets folder> <language> <text by one author or on one topic.txt> <words to learn from>
 */
public final class UsageBench {
    public static void main(final String[] a) throws Exception {
        final String lang = a[1];
        final Suggester s;
        final ContextChecker c;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[0] + "/dicts/" + lang + ".dict.gz"));
                FileChannel ch = FileChannel.open(Paths.get(a[0] + "/context/" + lang + ".ctx"))) {
            s = new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
            c = new ContextChecker(s, new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
        }
        final CostModel costs = CostModel.forLanguage(lang);
        final String letters = lang.equals("uk") ? "абвгдеєжзиіїйклмнопрстуфхцчшщьюя" : "abcdefghijklmnopqrstuvwxyz";
        final List<String> lines = Files.readAllLines(Paths.get(a[2]));
        final WordCounts counts = new WordCounts(null);
        final Random r = new Random(4);
        final int learn = Integer.parseInt(a[3]);
        int seen = 0, typos = 0, prefixes = 0;
        final int[] right = new int[2], wrong = new int[2], completed = new int[2];
        for (String l : lines) {
            l = l + " ";
            int start = -1;
            for (int i = 0; i < l.length(); i++) {
                if (Character.isLetter(l.charAt(i)) || l.charAt(i) == '\'' && start >= 0) {
                    if (start < 0) start = i;
                    continue;
                }
                if (start < 0) continue;
                final String w = l.substring(start, i), before = l.substring(0, start);
                start = -1;
                if (w.length() < 2 || !s.isInUse(w.toLowerCase(Locale.ROOT))) continue;
                if (seen++ < learn) {
                    counts.add(w.toLowerCase(Locale.ROOT));
                    continue;
                }
                if (Character.isUpperCase(w.charAt(0)) || typos >= 15000) continue;
                final int p = r.nextInt(w.length());
                final char x = letters.charAt(r.nextInt(letters.length()));
                final String z = r.nextInt(4) > 0 ? w.substring(0, p) + x + w.substring(p + 1) : w.substring(0, p) + w.substring(p + 1);
                final boolean typo = !z.equals(w) && z.length() > 1 && !s.isInUse(z)
                        && (z.length() < w.length() || costs.substitution(w.charAt(p), x) <= 0.6f);
                if (typo) typos++;
                if (w.length() >= 5) prefixes++;
                for (int k = 0; k < 2; k++) {
                    s.setWordCounts(k == 0 ? null : counts);
                    if (typo) {
                        final String fix = s.suggest(z, 3, c.contextAfter(before)).autoCorrection;
                        if (w.equals(fix)) right[k]++; else if (fix != null) wrong[k]++;
                    }
                    if (w.length() >= 5) {
                        final List<String> bar = s.suggest(w.substring(0, 3), 2, c.contextAfter(before)).suggestions;
                        if (bar.contains(w)) completed[k]++;
                    }
                }
                s.setWordCounts(null);
            }
        }
        System.out.printf("%s, learned from %d words (%d different): typos fixed right %.1f%% → %.1f%%, wrong %.1f%% → %.1f%%; "
                + "word on the bar after 3 letters %.1f%% → %.1f%%%n", lang, Math.min(seen, learn), counts.size(),
                100.0 * right[0] / typos, 100.0 * right[1] / typos, 100.0 * wrong[0] / typos, 100.0 * wrong[1] / typos,
                100.0 * completed[0] / prefixes, 100.0 * completed[1] / prefixes);
    }
}
