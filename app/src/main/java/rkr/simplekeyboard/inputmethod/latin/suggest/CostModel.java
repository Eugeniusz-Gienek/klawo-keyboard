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

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * How expensive each kind of typo is, per language. Cheap: a missing diacritic (zolw → żółw),
 * hitting a neighbouring key, a doubled or missing double letter, a missing apostrophe
 * (dont → don't). Expensive: anything else.
 */
public final class CostModel {
    static final float TRANSPOSITION = 0.7f;
    private static final float NEIGHBOUR = 0.6f;
    private static final float DIACRITIC = 0.25f;
    private static final float DOUBLE_LETTER = 0.5f;
    private static final float APOSTROPHE = 0.3f;
    private static final float DIAGONAL = 0.7f;
    private static final float SOFT_SIGN = 0.5f;

    private final Map<Long, Float> mPairs;
    // a forgotten or needless ь (меньше → менше)
    private float mSoftSign = 1f;
    // where the letters of one typed word were touched; null, or null for some of them, if nobody knows
    private final Touch[] mTouches;

    private CostModel() {
        mPairs = new HashMap<>();
        mTouches = null;
    }

    private CostModel(final CostModel model, final Touch[] touches) {
        mPairs = model.mPairs;
        mSoftSign = model.mSoftSign;
        mTouches = touches;
    }

    /** The same for one word whose letters were touched there; only good for that word. */
    CostModel touched(final Touch[] touches) {
        return touches == null ? this : new CostModel(this, touches);
    }

    /** For a part of that word. */
    CostModel part(final int from, final int to) {
        return mTouches == null ? this : new CostModel(this, Arrays.copyOfRange(mTouches, from, to));
    }

    /** @param letters all letters of the language, to pair the accented ones with the plain ones */
    static CostModel forLanguage(final String lang, final char[] letters) {
        final CostModel m = forLanguage(lang);
        if ("pl".equals(lang) || "uk".equals(lang)) return m;
        for (int i = 0; i < letters.length; i++) {
            final char plain = plain(letters[i]);
            if (plain != letters[i]) m.addPair(plain, letters[i], DIACRITIC);
            for (int k = 0; k < i; k++) {
                if (plain(letters[k]) == plain) m.addPair(letters[k], letters[i], DIACRITIC);
            }
        }
        return m;
    }

    /** ř → r, ß → s, ø → o */
    static char plain(final char c) {
        final int at = "ßøđłıæœþðς".indexOf(c);
        if (at >= 0) return "sodliaotdσ".charAt(at);
        return c < 128 || c == 'й' || c == 'ћ' || c == 'ђ' ? c
                : Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).charAt(0);
    }

    public static CostModel forLanguage(final String lang) {
        final CostModel m = new CostModel();
        switch (lang) {
            case "uk":
                // the first two rows sit exactly above each other, the third starts one key later
                m.addAlignedKeyboard(Languages.rowsOf(lang));
                m.addPair('е', 'и', 0.5f); // unstressed, they sound the same (зелиний → зелений)
                m.mSoftSign = SOFT_SIGN;
                m.addPair('і', 'и', 0.4f);
                m.addPair('і', 'ї', DIACRITIC);
                m.addPair('е', 'є', DIACRITIC);
                m.addPair('г', 'ґ', DIACRITIC);
                m.addPair('і', 'i', 0.1f); // Latin i typed instead of Cyrillic і
                break;
            case "pl":
                m.addKeyboard("qwertyuiop", "asdfghjkl", "zxcvbnm");
                m.addPair('a', 'ą', DIACRITIC);
                m.addPair('c', 'ć', DIACRITIC);
                m.addPair('e', 'ę', DIACRITIC);
                m.addPair('l', 'ł', DIACRITIC);
                m.addPair('n', 'ń', DIACRITIC);
                m.addPair('o', 'ó', DIACRITIC);
                m.addPair('s', 'ś', DIACRITIC);
                m.addPair('z', 'ż', DIACRITIC);
                m.addPair('z', 'ź', DIACRITIC);
                m.addPair('ż', 'ź', DIACRITIC);
                m.addPair('u', 'ó', 0.5f); // classic Polish spelling mix-up
                break;
            default:
                m.addKeyboard(Languages.rowsOf(lang));
                break;
        }
        return m;
    }

    private static long key(final char a, final char b) {
        return ((long) a << 16) | b;
    }

    private void addPair(final char a, final char b, final float cost) {
        final Float old = mPairs.get(key(a, b));
        if (old == null || cost < old) {
            mPairs.put(key(a, b), cost);
            mPairs.put(key(b, a), cost);
        }
    }

    private void addKeyboard(final String... rows) {
        for (int r = 0; r < rows.length; r++) {
            final String row = rows[r];
            if (row.isEmpty()) continue;
            for (int c = 0; c < row.length(); c++) {
                if (c + 1 < row.length()) addPair(row.charAt(c), row.charAt(c + 1), NEIGHBOUR);
                if (r + 1 < rows.length) {
                    // the next row is shifted about half a key to the right
                    final String below = rows[r + 1];
                    if (c < below.length()) addPair(row.charAt(c), below.charAt(c), NEIGHBOUR);
                    if (c - 1 >= 0 && c - 1 < below.length()) addPair(row.charAt(c), below.charAt(c - 1), NEIGHBOUR);
                }
            }
        }
    }

    /** For layouts whose rows aren't shifted by half a key: right above or below, then diagonals. */
    private void addAlignedKeyboard(final String... rows) {
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                addNeighbour(rows, r, c, r, c + 1, NEIGHBOUR);
                addNeighbour(rows, r, c, r + 1, c, NEIGHBOUR);
                addNeighbour(rows, r, c, r + 1, c - 1, DIAGONAL);
                addNeighbour(rows, r, c, r + 1, c + 1, DIAGONAL);
            }
        }
    }

    private void addNeighbour(final String[] rows, final int r, final int c, final int r2, final int c2,
            final float cost) {
        if (r2 >= rows.length || c2 < 0 || c2 >= rows[r2].length()) return;
        if (rows[r].charAt(c) == ' ' || rows[r2].charAt(c2) == ' ') return;
        addPair(rows[r].charAt(c), rows[r2].charAt(c2), cost);
    }

    /** Cost of typing typed[j] where the word has alphabet[a]. */
    float[][] substitutionTable(final char[] typed, final char[] alphabet) {
        final float[][] table = new float[typed.length][alphabet.length];
        for (int j = 0; j < typed.length; j++) {
            for (int a = 0; a < alphabet.length; a++) {
                table[j][a] = substitution(alphabet[a], typed, j);
            }
        }
        return table;
    }

    /** The cost of the word having this letter instead of typed[j]. */
    private float substitution(final char wordChar, final char[] typed, final int j) {
        final float usual = substitution(wordChar, typed[j]);
        final Touch touch = mTouches == null || mTouches.length != typed.length ? null : mTouches[j];
        if (touch == null || touch.typed != typed[j] || wordChar == typed[j]) return usual;
        final float here = touch.cost(wordChar);
        if (here < 0f) return usual;
        // look-alikes and sound-alikes (і and и) get mixed up wherever you touch them
        return usual < NEIGHBOUR ? Math.min(usual, here) : here;
    }

    float substitution(final char wordChar, final char typedChar) {
        if (wordChar == typedChar) return 0f;
        final Float f = mPairs.get(key(wordChar, typedChar));
        return f != null ? f : 1f;
    }

    /** Cost of an extra typed[j] that the word doesn't have. */
    float[] insertionCosts(final char[] typed) {
        final float[] costs = new float[typed.length];
        for (int j = 0; j < typed.length; j++) {
            if (typed[j] == '\'') {
                costs[j] = APOSTROPHE;
            } else if (j > 0 && typed[j] == typed[j - 1]) {
                costs[j] = DOUBLE_LETTER;
            } else if (typed[j] == 'ь') {
                costs[j] = mSoftSign;
            } else {
                costs[j] = 1f;
            }
        }
        return costs;
    }

    /** Cost of the word having {@code c} (after {@code prev}) where nothing was typed. */
    float deletion(final char c, final char prev) {
        if (c == '\'') return APOSTROPHE;
        if (c == prev) return DOUBLE_LETTER;
        if (c == 'ь') return mSoftSign;
        return 1f;
    }

    /** Plain weighted distance between two short strings, for the (small) personal dictionary. */
    float distance(final String word, final String typed, final float maxCost) {
        final char[] t = typed.toCharArray();
        final float[] ins = insertionCosts(t);
        final int n = word.length();
        final int m = t.length;
        final float[][] d = new float[n + 1][m + 1];
        for (int j = 1; j <= m; j++) d[0][j] = d[0][j - 1] + ins[j - 1];
        for (int i = 1; i <= n; i++) {
            final char c = word.charAt(i - 1);
            final char prev = i > 1 ? word.charAt(i - 2) : 0;
            final float del = deletion(c, prev);
            d[i][0] = d[i - 1][0] + del;
            float best = d[i][0];
            for (int j = 1; j <= m; j++) {
                float v = d[i - 1][j - 1] + substitution(c, t, j - 1);
                v = Math.min(v, d[i - 1][j] + del);
                v = Math.min(v, d[i][j - 1] + ins[j - 1]);
                if (i > 1 && j > 1 && c == t[j - 2] && prev == t[j - 1]) {
                    v = Math.min(v, d[i - 2][j - 2] + TRANSPOSITION);
                }
                d[i][j] = v;
                best = Math.min(best, v);
            }
            if (best > maxCost) return Float.MAX_VALUE;
        }
        return d[n][m];
    }
}
