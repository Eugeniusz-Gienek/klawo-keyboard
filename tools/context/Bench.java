package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Loads a dictionary, its context model and (unless it's "-") its endings model, for the benches. */
final class Bench {
    private Bench() {
    }

    static ContextChecker load(final String lang, final String dict, final String ctx, final String gram) throws IOException {
        final Suggester s;
        try (InputStream in = new GZIPInputStream(new FileInputStream(dict))) {
            s = new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
        }
        final ContextModel m;
        try (FileChannel ch = FileChannel.open(Paths.get(ctx))) {
            m = new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()));
        }
        GrammarModel g = null;
        if (!"-".equals(gram)) {
            try (FileChannel ch = FileChannel.open(Paths.get(gram))) {
                g = new GrammarModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), lang);
            }
        }
        return new ContextChecker(s, m, g);
    }

    static String letters(final String lang) {
        return lang.equals("uk") ? "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя"
                : lang.equals("pl") ? "abcdefghijklmnopqrstuvwxyząćęłńóśźż" : "abcdefghijklmnopqrstuvwxyz";
    }

    /** Where the words of a sentence are; the l' of l'homme isn't one. */
    static List<int[]> spans(final String t, final Suggester s) {
        final List<int[]> out = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            if (!Character.isLetter(t.charAt(i))) continue;
            final int start = i;
            while (i < t.length() && (Character.isLetter(t.charAt(i)) || ((t.charAt(i) == '\'' || t.charAt(i) == '’')
                    && i + 1 < t.length() && Character.isLetter(t.charAt(i + 1))))) i++;
            out.add(new int[] {start + s.elision(t.substring(start, i)), i});
        }
        return out;
    }

    /** The end of the k-th word and the character after it: the word is finished there. */
    static int end(final List<int[]> spans, final int k, final String full) {
        return k < spans.size() ? spans.get(k)[1] + 1 : full.length();
    }

    /** A slip of the finger in this word: a neighbouring key, a missing or an extra letter; null if it didn't work out. */
    static String slip(final String w, final java.util.Random r, final CostModel costs, final String letters) {
        final int p = r.nextInt(w.length());
        final char x = letters.charAt(r.nextInt(letters.length()));
        final int kind = r.nextInt(4) < 2 ? 0 : 1 + r.nextInt(2);
        final String z;
        if (kind == 0) {
            if (x == w.charAt(p) || costs.substitution(w.charAt(p), x) > 0.6f) return null;
            z = w.substring(0, p) + x + w.substring(p + 1);
        } else if (kind == 1) {
            z = w.substring(0, p) + w.substring(p + 1);
        } else {
            if (x != w.charAt(p) && costs.substitution(w.charAt(p), x) > 0.6f) return null;
            z = w.substring(0, p) + x + w.substring(p);
        }
        return z.equals(w) ? null : z;
    }
}
