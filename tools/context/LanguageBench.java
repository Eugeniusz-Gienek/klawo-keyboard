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
 * Measures language detection: how soon it notices that a text is in the other language, how
 * often it's wrong about a text in the active one, and what "leave foreign words alone" does to
 * autocorrect in both cases.
 *
 *     LanguageBench <assets folder> <active> <its sentences.txt> <other> <its sentences.txt> <how many>
 */
public final class LanguageBench {
    private static ContextChecker load(final String assets, final String lang) throws Exception {
        try (InputStream in = new GZIPInputStream(new FileInputStream(assets + "/dicts/" + lang + ".dict.gz"));
                FileChannel ch = FileChannel.open(Paths.get(assets + "/context/" + lang + ".ctx"))) {
            return new ContextChecker(new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang))),
                    new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
        }
    }

    private static List<String> sentences(final String file, final int n) throws Exception {
        final List<String> all = new ArrayList<>(Files.readAllLines(Paths.get(file)));
        Collections.shuffle(all, new Random(5));
        final List<String> out = new ArrayList<>();
        for (String l : all) {
            final int words = l.trim().split("\\s+").length;
            if (words >= 5 && words <= 25 && out.size() < n) out.add(l.trim() + " ");
        }
        return out;
    }

    public static void main(final String[] a) throws Exception {
        final ContextChecker active = load(a[0], a[1]);
        final ContextChecker other = load(a[0], a[3]);
        final int n = Integer.parseInt(a[5]);
        final List<String> own = sentences(a[2], n);
        final List<String> foreign = sentences(a[4], n);

        // the other language on the active layout
        final int[] by = new int[7];
        int words = 0, changed = 0, changedNow = 0;
        for (String l : foreign) {
            int w = 0;
            boolean found = false;
            for (int i = 1; i < l.length(); i++) {
                if (l.charAt(i) != ' ' || !Character.isLetterOrDigit(l.charAt(i - 1)) && ",.!?;:'\"".indexOf(l.charAt(i - 1)) < 0) continue;
                w++;
                if (!found && LanguageDetector.isSure(active, other, l.substring(0, i + 1))) {
                    found = true;
                    for (int k = Math.min(w, 6); k < by.length; k++) by[k]++;
                }
            }
            for (int[] sp : spans(l)) {
                final String x = l.substring(sp[0], sp[1]), before = l.substring(0, sp[0]);
                if (x.length() < 2 || Character.isUpperCase(x.charAt(0)) && sp[0] > 0) continue;
                words++;
                final String fix = active.suggester().suggest(x, 3, active.contextAfter(before)).autoCorrection;
                if (fix == null || fix.equals(x)) continue;
                changed++;
                if (!LanguageDetector.isForeignWord(active, other, before, x, fix)) changedNow++;
            }
        }
        System.out.printf("%s typed on %s: noticed by word 2: %.1f%%, 3: %.1f%%, 4: %.1f%%, 5: %.1f%%, ever: %.1f%%%n", a[3], a[1],
                100.0 * by[2] / foreign.size(), 100.0 * by[3] / foreign.size(), 100.0 * by[4] / foreign.size(),
                100.0 * by[5] / foreign.size(), 100.0 * by[6] / foreign.size());
        System.out.printf("  words autocorrect changes: %.1f%% → %.1f%%%n", 100.0 * changed / words, 100.0 * changedNow / words);

        // the active language itself, three sentences in a row
        int wrong = 0, texts = 0;
        final Random r = new Random(9);
        final String letters = "abcdefghijklmnopqrstuvwxyz";
        final CostModel costs = CostModel.forLanguage(a[1]);
        int typos = 0, right = 0, rightNow = 0, marks = 0, marksRight = 0, marksNow = 0;
        for (int s = 0; s + 2 < own.size(); s += 3) {
            final String l = own.get(s) + own.get(s + 1) + own.get(s + 2);
            texts++;
            for (int i = 1; i < l.length(); i++) {
                if (l.charAt(i) == ' ' && LanguageDetector.isSure(active, other, l.substring(0, i + 1))) {
                    wrong++;
                    if (a.length > 6) System.out.println("   wrong: " + l.substring(0, i + 1));
                    break;
                }
            }
            for (int[] sp : spans(l)) {
                final String x = l.substring(sp[0], sp[1]), before = l.substring(0, sp[0]);
                if (x.length() < 2 || Character.isUpperCase(x.charAt(0))) continue;
                final String plain = plain(x);
                for (int kind = 0; kind < 2; kind++) {
                    final int p = r.nextInt(x.length());
                    final char c = letters.charAt(r.nextInt(letters.length()));
                    final String z = kind == 0 ? plain : x.substring(0, p) + c + x.substring(p + 1);
                    if (z.equals(x) || active.knows(z) || kind == 1 && costs.substitution(x.charAt(p), c) > 0.6f) continue;
                    final String fix = active.suggester().suggest(z, 3, active.contextAfter(before)).autoCorrection;
                    final boolean ok = x.equals(fix);
                    final boolean now = ok && !LanguageDetector.isForeignWord(active, other, before, z, fix);
                    if (kind == 0) { marks++; if (ok) marksRight++; if (now) marksNow++; }
                    else { typos++; if (ok) right++; if (now) rightNow++; }
                }
            }
        }
        System.out.printf("%s typed on %s: wrongly noticed in %.2f%% of texts (3 sentences each)%n", a[1], a[1], 100.0 * wrong / texts);
        System.out.printf("  typos fixed: %.1f%% → %.1f%%, forgotten marks fixed: %.1f%% → %.1f%%%n", 100.0 * right / Math.max(1, typos),
                100.0 * rightNow / Math.max(1, typos), 100.0 * marksRight / Math.max(1, marks), 100.0 * marksNow / Math.max(1, marks));
    }

    private static String plain(final String w) {
        final String marked = "ąćęłńóśżź", plain = "acelnoszz";
        final StringBuilder sb = new StringBuilder();
        for (char c : w.toCharArray()) sb.append(marked.indexOf(c) >= 0 ? plain.charAt(marked.indexOf(c)) : c == '\'' ? "" : "" + c);
        return sb.toString();
    }

    private static List<int[]> spans(final String t) {
        final List<int[]> out = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            if (!Character.isLetter(t.charAt(i))) continue;
            final int start = i;
            while (i < t.length() && (Character.isLetter(t.charAt(i)) || t.charAt(i) == '\'' && i + 1 < t.length()
                    && Character.isLetter(t.charAt(i + 1)))) i++;
            out.add(new int[] {start, i});
        }
        return out;
    }
}
