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
 * Measures the context check on sentences the model hasn't seen (one per line, e.g. Tatoeba):
 * how often it questions words that are fine, how many slips it catches, and how often autocorrect
 * lands on the right word with and without context. See README.md here for how to run it.
 *
 *     ContextBench <language> <xx.dict.gz> <xx.ctx> <sentences.txt> <how many> [show]
 */
public final class ContextBench {
    private static final String[] KINDS = {"neighbouring key", "missing letter", "extra letter"};

    public static void main(final String[] a) throws Exception {
        final String lang = a[0];
        final Suggester s;
        try (InputStream in = new GZIPInputStream(new FileInputStream(a[1]))) {
            s = new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
        }
        final ContextModel m;
        try (FileChannel ch = FileChannel.open(Paths.get(a[2]))) {
            // a bare model, or a language file for downloading
            final int from = a[2].endsWith(".lang") ? LanguageFile.HEADER : 0;
            m = new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, from, ch.size() - from));
        }
        // -Dgrammar=xx.gram: with the endings model (and -Dgrammar.typing / -Dgrammar.hints to weigh it)
        GrammarModel g = null;
        if (System.getProperty("grammar") != null) {
            try (FileChannel ch = FileChannel.open(Paths.get(System.getProperty("grammar")))) {
                g = new GrammarModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), lang);
            }
            ContextChecker.sGrammarTyping = Float.parseFloat(System.getProperty("grammar.typing", "" + ContextChecker.sGrammarTyping));
            ContextChecker.sGrammarHints = Float.parseFloat(System.getProperty("grammar.hints", "" + ContextChecker.sGrammarHints));
        }
        final ContextChecker c = new ContextChecker(s, m, g);
        final CostModel costs = CostModel.forLanguage(lang);
        final String letters = lang.equals("uk") ? "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя"
                : lang.equals("pl") ? "abcdefghijklmnopqrstuvwxyząćęłńóśźż"
                : lang.equals("fi") ? "abcdefghijklmnopqrstuvwxyzäö" : "abcdefghijklmnopqrstuvwxyz";
        final List<String> lines = new ArrayList<>(Files.readAllLines(Paths.get(a[3])));
        final Random r = new Random(7);
        Collections.shuffle(lines, r);

        long words = 0, asked = 0, askedForGood = 0;
        final int[] slips = new int[3], caught = new int[3], caughtEarly = new int[3], wrong = new int[3];
        int typos = 0, plainRight = 0, plainWrong = 0, contextRight = 0, contextWrong = 0;
        int forgotten = 0, forgottenCaught = 0;
        int unknown = 0, unknownPlain = 0, unknownContext = 0;
        int used = 0;
        for (String line : lines) {
            if (used >= Integer.parseInt(a[4])) break;
            line = line.trim();
            if (line.length() < 12 || line.length() > 160) continue;
            final String full = line + (line.matches(".*[.!?…]$") ? " " : ". ");
            final List<int[]> spans = spans(full, s);
            if (spans.size() < 3) continue;
            used++;
            words += spans.size();
            for (int k = 0; k < spans.size(); k++) {
                final int at = spans.get(k)[0];
                final ContextChecker.Hint early = c.checkAt(full.substring(0, spans.get(k)[1] + 1), at);
                final ContextChecker.Hint h = c.checkAt(full.substring(0, end(spans, k + 1, full)), at);
                if (early != null || h != null) asked++;
                if (h != null) {
                    askedForGood++;
                    if (a.length > 5) System.out.printf("   %.1f %s → %s | %s%n", h.score, h.typed, h.suggestion, line);
                }
            }
            for (int k = 0; k < spans.size(); k++) { // a letter that needs a long-press, typed without it
                final int[] sp = spans.get(k);
                final String w = full.substring(sp[0], sp[1]).replace('’', '\'');
                final String z = plain(lang, w);
                if (z.equals(w) || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w) || !s.isInUse(z)) continue;
                forgotten++;
                final String bad = full.substring(0, sp[0]) + z + full.substring(sp[1]);
                final ContextChecker.Hint h = c.checkAt(bad.substring(0, end(spans, k + 1, full) + z.length() - w.length()), sp[0]);
                if (h != null && h.suggestion.equalsIgnoreCase(w)) forgottenCaught++;
            }
            for (int[] sp : spans) { // right words the dictionary doesn't know
                final String w = full.substring(sp[0], sp[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || s.isInUse(w.replace('’', '\''))
                        || "-@/._".indexOf(sp[0] > 0 ? full.charAt(sp[0] - 1) : ' ') >= 0) continue;
                unknown++;
                if (s.suggest(w, 3).autoCorrection != null) unknownPlain++;
                final String fix = s.suggest(w, 3, c.contextAfter(full.substring(0, sp[0]))).autoCorrection;
                if (fix != null) unknownContext++;
                if (fix != null && a.length > 5) System.out.printf("   U %s → %s | %s%n", w, fix, line);
            }
            for (int tries = 0; tries < 60; tries++) {
                final int k = r.nextInt(spans.size());
                final int[] sp = spans.get(k);
                final String w = full.substring(sp[0], sp[1]);
                if (w.length() < 2 || Character.isUpperCase(w.charAt(0)) || !s.isInUse(w.replace('’', '\''))) continue;
                final int p = r.nextInt(w.length());
                final char x = letters.charAt(r.nextInt(letters.length()));
                final int kind = r.nextInt(4) < 2 ? 0 : 1 + r.nextInt(2);
                final String z;
                if (kind == 0) {
                    if (x == w.charAt(p) || costs.substitution(w.charAt(p), x) > 0.6f) continue;
                    z = w.substring(0, p) + x + w.substring(p + 1);
                } else if (kind == 1) {
                    z = w.substring(0, p) + w.substring(p + 1);
                } else {
                    if (x != w.charAt(p) && costs.substitution(w.charAt(p), x) > 0.6f) continue;
                    z = w.substring(0, p) + x + w.substring(p);
                }
                if (z.equals(w)) continue;
                final String before = full.substring(0, sp[0]);
                if (!s.isInUse(z)) {
                    if (typos > used || z.length() < 2) continue;
                    typos++;
                    final String plain = s.suggest(z, 3).autoCorrection;
                    final String context = s.suggest(z, 3, c.contextAfter(before)).autoCorrection;
                    if (plain != null) { if (plain.equalsIgnoreCase(w)) plainRight++; else plainWrong++; }
                    if (context != null) { if (context.equalsIgnoreCase(w)) contextRight++; else contextWrong++; }
                    continue;
                }
                slips[kind]++;
                final String bad = before + z + full.substring(sp[1]);
                final int shift = z.length() - w.length();
                final ContextChecker.Hint early = c.checkAt(bad.substring(0, sp[1] + shift + 1), sp[0]);
                final ContextChecker.Hint h = c.checkAt(bad.substring(0, end(spans, k + 1, full) + shift), sp[0]);
                if (early != null && early.suggestion.equalsIgnoreCase(w)) caughtEarly[kind]++;
                if (h != null) { if (h.suggestion.equalsIgnoreCase(w)) caught[kind]++; else wrong[kind]++; }
                break;
            }
        }
        System.out.printf("%s: %d words. Fine words questioned: %.2f per 1000 (%.2f counting ones that vanish again)%n",
                lang, words, 1000.0 * askedForGood / words, 1000.0 * asked / words);
        for (int k = 0; k < 3; k++) {
            System.out.printf("  %-17s %5d slips: %.0f%% right hint, %.0f%% other hint (%.0f%% right already before the next word)%n",
                    KINDS[k], slips[k], 100.0 * caught[k] / slips[k], 100.0 * wrong[k] / slips[k], 100.0 * caughtEarly[k] / slips[k]);
        }
        System.out.printf("  %-17s %5d slips: %.0f%% right hint%n", "forgotten mark", forgotten,
                100.0 * forgottenCaught / Math.max(1, forgotten));
        System.out.printf("  %d words the dictionary doesn't know: autocorrect changes %.0f%% of them alone, %.0f%% with context%n",
                unknown, 100.0 * unknownPlain / Math.max(1, unknown), 100.0 * unknownContext / Math.max(1, unknown));
        System.out.printf("  autocorrect on %d typos: alone %.1f%% right / %.1f%% wrong, with context %.1f%% right / %.1f%% wrong%n",
                typos, 100.0 * plainRight / typos, 100.0 * plainWrong / typos, 100.0 * contextRight / typos, 100.0 * contextWrong / typos);
    }

    private static String plain(final String lang, final String w) {
        final StringBuilder sb = new StringBuilder();
        for (char ch : w.toCharArray()) {
            if (ch != '\'') sb.append(Languages.withoutLongPress(lang, ch));
        }
        return sb.toString();
    }

    private static int end(final List<int[]> spans, final int k, final String full) {
        return k < spans.size() ? spans.get(k)[1] + 1 : full.length();
    }

    private static List<int[]> spans(final String t, final Suggester s) {
        final List<int[]> out = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            if (!Character.isLetter(t.charAt(i))) continue;
            final int start = i;
            while (i < t.length() && (Character.isLetter(t.charAt(i)) || ((t.charAt(i) == '\'' || t.charAt(i) == '’')
                    && i + 1 < t.length() && Character.isLetter(t.charAt(i + 1))))) i++;
            out.add(new int[] {start + s.elision(t.substring(start, i)), i}); // l'homme: only the homme
        }
        return out;
    }
}
