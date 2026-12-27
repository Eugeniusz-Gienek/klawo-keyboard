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

/**
 * Where exactly a letter was touched. An "o" hit right next to the "i" may well have been meant to be
 * an "i", one hit in the middle hardly.
 */
public final class Touch {
    // at the border of two keys, and for every bit further away (see tools/context/TouchBench.java)
    private static final float AT_THE_BORDER = 0.05f;
    private static final float FURTHER = 0.7f;
    private static final float REACH = 1f;

    /** The letter of the key that was hit. */
    final char typed;
    /** Where the finger really was, from the left (-1) to the right edge of the keyboard (1); NaN if unknown. */
    double where = Double.NaN;
    final char[] near;
    final float[] distances; // of those, squared, in key sizes
    final float own; // the same for the letter that was hit
    private final float[] mCosts;

    /**
     * @param typed the letter of the key that was hit, in lower case
     * @param near the letters around it, in lower case
     * @param distances how far the finger was from the middle of their keys, squared, in key sizes
     * @param own the same for the key that was hit
     */
    public Touch(final char typed, final char[] near, final float[] distances, final float own) {
        this.typed = typed;
        this.near = near;
        this.distances = distances;
        this.own = own;
        mCosts = new float[near.length];
        for (int i = 0; i < near.length; i++) {
            mCosts[i] = Math.min(REACH, AT_THE_BORDER + FURTHER * Math.max(0f, distances[i] - own));
        }
    }

    /** The same place, but this key was chosen. */
    Touch as(final char letter) {
        final char[] others = near.clone();
        final float[] d = distances.clone();
        for (int i = 0; i < others.length; i++) {
            if (others[i] != letter) continue;
            others[i] = typed;
            d[i] = own;
            return new Touch(letter, others, d, distances[i]);
        }
        return this;
    }

    /** What it costs if this letter was meant instead, or -1 if its key isn't around here. */
    float cost(final char letter) {
        for (int i = 0; i < near.length; i++) {
            if (near[i] == letter) return mCosts[i];
        }
        return -1f;
    }
}
