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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.PriorityQueue;

/**
 * A read-only word list stored as a compact trie (see tools/build_dict.py for the format).
 * All words are lowercase. Pure Java, no Android dependencies, so it can be unit tested.
 */
public final class TrieDictionary {
    /** Receives words found by a search. */
    public interface Collector {
        void add(String word, int frequency, float cost);
    }

    static final int MAX_WORD = 48;
    private static final int NODE_SIZE = 8;
    private static final int MAX_COMPLETION_STEPS = 20000;

    private final byte[] mData;
    private final int mBase;
    private final int mNodeCount;
    final char[] mAlphabet;

    public static TrieDictionary read(final InputStream in) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
        final byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return new TrieDictionary(out.toByteArray());
    }

    TrieDictionary(final byte[] data) throws IOException {
        if (data.length < 9 || data[0] != 'S' || data[1] != 'K' || data[2] != 'D' || data[3] != '1') {
            throw new IOException("Not a Klawo Keyboard dictionary");
        }
        final int alphabetSize = data[4] & 0xFF;
        mAlphabet = new char[alphabetSize];
        int p = 5;
        for (int i = 0; i < alphabetSize; i++) {
            mAlphabet[i] = (char) (((data[p] & 0xFF) << 8) | (data[p + 1] & 0xFF));
            p += 2;
        }
        mNodeCount = readInt(data, p);
        p += 4;
        mBase = p;
        mData = data;
        if (mBase + (long) mNodeCount * NODE_SIZE > data.length) {
            throw new IOException("Truncated dictionary");
        }
    }

    // ------------------------------------------------------------------ node access

    private static int readInt(final byte[] d, final int p) {
        return ((d[p] & 0xFF) << 24) | ((d[p + 1] & 0xFF) << 16) | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
    }

    private int charIndex(final int node) {
        return mData[mBase + node * NODE_SIZE] & 0xFF;
    }

    private int freq(final int node) {
        return mData[mBase + node * NODE_SIZE + 1] & 0x7F;
    }

    private boolean capitalized(final int node) {
        return (mData[mBase + node * NODE_SIZE + 1] & 0x80) != 0;
    }

    private int maxFreq(final int node) {
        return mData[mBase + node * NODE_SIZE + 2] & 0xFF;
    }

    private int childCount(final int node) {
        return mData[mBase + node * NODE_SIZE + 3] & 0xFF;
    }

    private int firstChild(final int node) {
        return readInt(mData, mBase + node * NODE_SIZE + 4);
    }

    /** True if every character of the (lowercase) word exists in this dictionary's alphabet. */
    public boolean canSpell(final CharSequence word) {
        for (int i = 0; i < word.length(); i++) {
            if (indexOf(word.charAt(i)) <= 0) return false;
        }
        return word.length() > 0;
    }

    int indexOf(final char c) {
        for (int i = 1; i < mAlphabet.length; i++) {
            if (mAlphabet[i] == c) return i;
        }
        return -1;
    }

    private int find(final CharSequence word) {
        int node = 0;
        for (int i = 0; i < word.length(); i++) {
            final char c = word.charAt(i);
            final int count = childCount(node);
            if (count == 0) return -1;
            final int first = firstChild(node);
            int next = -1;
            for (int k = 0; k < count; k++) {
                if (mAlphabet[charIndex(first + k)] == c) {
                    next = first + k;
                    break;
                }
            }
            if (next < 0) return -1;
            node = next;
        }
        return node;
    }

    /**
     * For each of these letters: the bucket of the most frequent word that starts with the prefix and goes on
     * with it, 0 if there's none.
     */
    int[] next(final CharSequence prefix, final char[] letters) {
        final int[] out = new int[letters.length];
        final int node = find(prefix);
        if (node < 0) return out;
        final int first = firstChild(node);
        for (int k = 0; k < childCount(node); k++) {
            final char c = mAlphabet[charIndex(first + k)];
            for (int i = 0; i < letters.length; i++) if (letters[i] == c) out[i] = maxFreq(first + k);
        }
        return out;
    }

    /** Frequency bucket (1..127) of an exact lowercase word, or 0 if it's not in the dictionary. */
    public int frequency(final CharSequence word) {
        if (word.length() == 0) return 0;
        final int node = find(word);
        return node < 0 ? 0 : freq(node);
    }

    /** True if the (lowercase) word is a name that's normally written with a capital letter. */
    public boolean isCapitalized(final CharSequence word) {
        if (word.length() == 0) return false;
        final int node = find(word);
        return node >= 0 && freq(node) > 0 && capitalized(node);
    }

    // ------------------------------------------------------------------ completions

    private static final class Item {
        final int node;
        final String text;
        final int score;
        final boolean isWord;

        Item(final int node, final String text, final int score, final boolean isWord) {
            this.node = node;
            this.text = text;
            this.score = score;
            this.isWord = isWord;
        }
    }

    /** The most frequent words starting with the prefix (the prefix itself included if it's a word). */
    public void completions(final String prefix, final int limit, final Collector out) {
        final int start = find(prefix);
        if (start < 0) return;
        final PriorityQueue<Item> queue = new PriorityQueue<>(64, (a, b) -> b.score - a.score);
        queue.add(new Item(start, prefix, maxFreq(start), false));
        int found = 0;
        int steps = 0;
        while (!queue.isEmpty() && found < limit && steps++ < MAX_COMPLETION_STEPS) {
            final Item it = queue.poll();
            if (it.isWord) {
                out.add(it.text, it.score, 0f);
                found++;
                continue;
            }
            final int f = freq(it.node);
            if (f > 0) queue.add(new Item(it.node, it.text, f, true));
            final int count = childCount(it.node);
            final int first = firstChild(it.node);
            for (int k = 0; k < count; k++) {
                final int child = first + k;
                queue.add(new Item(child, it.text + mAlphabet[charIndex(child)], maxFreq(child), false));
            }
        }
    }

    // ------------------------------------------------------------------ typo-tolerant search

    /**
     * All words whose weighted Damerau-Levenshtein distance to {@code typed} is at most
     * {@code maxCost}. Walks the trie once, pruning branches that can't get under the limit.
     */
    public void fuzzy(final String typed, final float maxCost, final CostModel costs, final Collector out) {
        final int m = typed.length();
        if (m == 0 || m > MAX_WORD) return;
        final char[] t = typed.toCharArray();
        final float[][] sub = costs.substitutionTable(t, mAlphabet);
        final float[] ins = costs.insertionCosts(t);
        final float[][] rows = new float[MAX_WORD + 2][m + 1];
        final char[] path = new char[MAX_WORD + 1];
        rows[0][0] = 0f;
        for (int j = 1; j <= m; j++) rows[0][j] = rows[0][j - 1] + ins[j - 1];
        search(0, 0, t, sub, ins, rows, path, maxCost, costs, out);
    }

    private void search(final int node, final int depth, final char[] t, final float[][] sub,
            final float[] ins, final float[][] rows, final char[] path, final float maxCost,
            final CostModel costs, final Collector out) {
        final int count = childCount(node);
        if (count == 0 || depth >= MAX_WORD) return;
        final int first = firstChild(node);
        final int m = t.length;
        final float[] prev = rows[depth];
        final float[] row = rows[depth + 1];
        final char prevC = depth > 0 ? path[depth - 1] : 0;
        for (int k = 0; k < count; k++) {
            final int child = first + k;
            final int ci = charIndex(child);
            final char c = mAlphabet[ci];
            path[depth] = c;
            final float del = costs.deletion(c, prevC);
            row[0] = prev[0] + del;
            float best = row[0];
            for (int j = 1; j <= m; j++) {
                float v = prev[j - 1] + sub[j - 1][ci];
                final float d = prev[j] + del;
                if (d < v) v = d;
                final float in = row[j - 1] + ins[j - 1];
                if (in < v) v = in;
                if (depth > 0 && j > 1 && c == t[j - 2] && prevC == t[j - 1]) {
                    final float tr = rows[depth - 1][j - 2] + CostModel.TRANSPOSITION;
                    if (tr < v) v = tr;
                }
                row[j] = v;
                if (v < best) best = v;
            }
            if (best > maxCost) continue;
            final int f = freq(child);
            if (f > 0 && row[m] <= maxCost) {
                out.add(new String(path, 0, depth + 1), f, row[m]);
            }
            search(child, depth + 1, t, sub, ins, rows, path, maxCost, costs, out);
        }
    }
}
