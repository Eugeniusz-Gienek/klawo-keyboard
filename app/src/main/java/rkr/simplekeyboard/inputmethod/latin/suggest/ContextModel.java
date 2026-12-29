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
 * u8 log10 back-off weight; collisions are resolved by linear probing.
 */
public final class ContextModel {
    public static final String START = "<s>";
    public static final String END = "</s>";
    public static final String UNKNOWN = "<unk>";
    private static final int HEADER = 4 + 3 * 4 + 4 * 4;
    private static final float NOTHING = Float.NaN;

    private final ByteBuffer mData;
    private final int[] mSize = new int[4];
    private final int[] mBase = new int[4];
    private final float mProbLow;
    private final float mProbStep;
    private final float mBackoffLow;
    private final float mBackoffStep;
    private final long mUnknown = hash(UNKNOWN);

    public ContextModel(final ByteBuffer data) throws IOException {
        mData = data.slice().order(ByteOrder.BIG_ENDIAN);
        if (mData.capacity() < HEADER || mData.getInt(0) != 0x534B4C31) {
            throw new IOException("Not a Klawo Keyboard context model");
        }
        for (int n = 1; n <= 3; n++) mSize[n] = mData.getInt(4 * n);
        mProbLow = mData.getFloat(16);
        mProbStep = mData.getFloat(20);
        mBackoffLow = mData.getFloat(24);
        mBackoffStep = mData.getFloat(28);
        mBase[1] = HEADER;
        mBase[2] = mBase[1] + mSize[1] * 4;
        mBase[3] = mBase[2] + mSize[2] * 4;
        if (mBase[3] + (long) mSize[3] * 3 > mData.capacity()) {
            throw new IOException("Truncated context model");
        }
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
        final int width = order == 3 ? 3 : 4;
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

    /** log10 of how likely {@code w} is after {@code u v}; pass 0 for {@code u} if there's no such word. */
    float probability(final long u, final long v, final long w) {
        if (u == 0) return bigram(v, w);
        final long uv = join(u, v);
        final int cell = find(3, join(uv, w));
        return cell >= 0 ? prob(cell) : backoff(find(2, uv)) + bigram(v, w);
    }
}
