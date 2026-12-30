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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Knows which words usually stand next to each other: a pruned 3-gram language model
 * (Kneser-Ney smoothed, built by tools/context/build.sh) in three small hash tables.
 *
 * The file is memory-mapped, so it takes almost no heap and "loading" is instant. It's plain
 * statistics about public text; nothing you type is ever added to it. Pure Java, unit tested.
 *
 * Format (big-endian): "SKL1", then for orders 1, 2 and 3 a u32 table size, then
 * f32 lowest and f32 step for probabilities, the same for back-off weights, then the tables.
 * Cells are u16 fingerprint (0 = empty), u8 log10 probability and, for orders 1 and 2,
 * u8 log10 back-off weight; collisions are resolved by linear probing. "SKL2" is the same for any
 * number of words: after the magic a u32 with the highest order, then one size per order.
 */
public final class ContextModel {
    public static final String START = "<s>";
    public static final String END = "</s>";
    public static final String UNKNOWN = "<unk>";
    private static final float NOTHING = Float.NaN;
    private static final int MAX_ORDER = 9;

    private final ByteBuffer mData;
    private final int mOrder;
    private final int[] mSize;
    private final int[] mBase;
    private final float mProbLow;
    private final float mProbStep;
    private final float mBackoffLow;
    private final float mBackoffStep;
    private final long mUnknown = hash(UNKNOWN);

    public ContextModel(final ByteBuffer data) throws IOException {
        mData = data.slice().order(ByteOrder.BIG_ENDIAN);
        final int magic = mData.capacity() < 8 ? 0 : mData.getInt(0);
        if (magic != 0x534B4C31 && magic != 0x534B4C32) throw new IOException("Not a Klawo Keyboard context model");
        int at = 4;
        mOrder = magic == 0x534B4C31 ? 3 : mData.getInt(at);
        if (magic == 0x534B4C32) at += 4;
        if (mOrder < 1 || mOrder > MAX_ORDER || mData.capacity() < at + 4 * mOrder + 16) {
            throw new IOException("Not a Klawo Keyboard context model");
        }
        mSize = new int[mOrder + 1];
        mBase = new int[mOrder + 1];
        for (int n = 1; n <= mOrder; n++, at += 4) mSize[n] = mData.getInt(at);
        mProbLow = mData.getFloat(at);
        mProbStep = mData.getFloat(at + 4);
        mBackoffLow = mData.getFloat(at + 8);
        mBackoffStep = mData.getFloat(at + 12);
        long base = at + 16;
        for (int n = 1; n <= mOrder; n++) {
            mBase[n] = (int) base;
            base += (long) mSize[n] * (n == mOrder ? 3 : 4);
            if (base > mData.capacity()) throw new IOException("Truncated context model");
        }
    }

    /** How many words it looks at, the one in question included. */
    int order() {
        return mOrder;
    }

    // ------------------------------------------------------------------ hashing (same in the build tool)

    static long hash(final CharSequence word) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < word.length(); i++) {
            h = (h ^ word.charAt(i)) * 0x100000001b3L;
        }
        return mix(h);
    }

    private static long mix(long h) {
        h ^= h >>> 32;
        h *= 0xd6e8feb86659fd93L;
        h ^= h >>> 32;
        return h;
    }

    private static long join(final long a, final long b) {
        return mix(a * 0x9e3779b97f4a7c15L + b);
    }

    /** Position of the cell for this key, or -1. */
    private int find(final int order, final long key) {
        final int size = mSize[order];
        final int width = order == mOrder ? 3 : 4;
        int fingerprint = (int) (key & 0xFFFF);
        if (fingerprint == 0) fingerprint = 1;
        int slot = (int) ((key >>> 17) % size);
        while (true) {
            final int p = mBase[order] + slot * width;
            final int f = mData.getShort(p) & 0xFFFF;
            if (f == 0) return -1;
            if (f == fingerprint) return p;
            if (++slot == size) slot = 0;
        }
    }

    private float prob(final int cell) {
        return cell < 0 ? NOTHING : mProbLow + mProbStep * (mData.get(cell + 2) & 0xFF);
    }

    private float backoff(final int cell) {
        return cell < 0 ? 0f : mBackoffLow + mBackoffStep * (mData.get(cell + 3) & 0xFF);
    }

    // ------------------------------------------------------------------ probabilities

    /** Is this word in the statistics at all? */
    boolean has(final long w) {
        return find(1, w) >= 0;
    }

    float unigram(final long w) {
        final int cell = find(1, w);
        return prob(cell < 0 ? find(1, mUnknown) : cell);
    }

    private float bigram(final long v, final long w) {
        final int cell = find(2, join(v, w));
        return cell >= 0 ? prob(cell) : backoff(find(1, v)) + unigram(w);
    }

    /**
     * log10 of how likely {@code w} is after the words {@code before[from..to)}, the oldest first. Only the last
     * ones the model can look at count.
     */
    float probability(final long[] before, final int from, final int to, final long w) {
        final int start = Math.max(from, to - (mOrder - 1));
        if (start >= to) return unigram(w);
        long key = before[start];
        for (int i = start + 1; i < to; i++) key = join(key, before[i]);
        final int cell = find(to - start + 1, join(key, w));
        if (cell >= 0) return prob(cell);
        return backoff(find(to - start, key)) + probability(before, start + 1, to, w);
    }

    /** log10 of how likely {@code w} is after {@code u v}; pass 0 for {@code u} if there's no such word. */
    float probability(final long u, final long v, final long w) {
        if (mOrder != 3) {
            return u == 0 ? probability(new long[] {v}, 0, 1, w) : probability(new long[] {u, v}, 0, 2, w);
        }
        if (u == 0) return bigram(v, w);
        final long uv = join(u, v);
        final int cell = find(3, join(uv, w));
        return cell >= 0 ? prob(cell) : backoff(find(2, uv)) + bigram(v, w);
    }
}
