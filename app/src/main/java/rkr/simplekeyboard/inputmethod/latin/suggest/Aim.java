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
 * Where your finger lands compared to where the key is. A phone that lies on a charger is typed on
 * differently than one in your hands: the taps can end up closer to the middle of the keyboard, by a
 * quarter of a key at its edges. Always the same way, so it can be learned from the words you type and
 * taken back.
 *
 * It's a straight line, shift = a + b · position, fitted to all the taps with the older ones fading out.
 * What's kept is five sums, no letters and no single taps. All positions go from -1, the left edge of the
 * keyboard, to 1, the right one. Pure Java, unit tested; see tools/context/README.md for the numbers.
 */
public final class Aim {
    // after that many letters an old one counts half
    private static final double FADE = Math.pow(0.5, 1 / 300.);
    // so many taps right in the middle of their keys are assumed from the start: no jumping to conclusions
    private static final double AT_FIRST = 20;
    private static final double SPREAD = 0.35;
    private static final double SETTLED = 60;
    // never more than about a third of a key, and half a key at the edges
    private static final double MOST = 0.06;
    private static final double MOST_AT_THE_EDGE = 0.1;

    private double mCount;
    private double mMeant;
    private double mMeantSquared;
    private double mShift;
    private double mShiftMeant;
    private double mA;
    private double mB;

    /** This key was meant, and the finger was there. */
    public void learn(final double meant, final double touched) {
        final double shift = touched - meant;
        mCount = mCount * FADE + 1;
        mMeant = mMeant * FADE + meant;
        mMeantSquared = mMeantSquared * FADE + meant * meant;
        mShift = mShift * FADE + shift;
        mShiftMeant = mShiftMeant * FADE + shift * meant;
        fit();
    }

    private void fit() {
        final double n = mCount + AT_FIRST, squares = mMeantSquared + AT_FIRST * SPREAD;
        final double d = n * squares - mMeant * mMeant;
        mA = limit((squares * mShift - mMeant * mShiftMeant) / d, MOST);
        mB = limit((n * mShiftMeant - mMeant * mShift) / d, MOST_AT_THE_EDGE);
    }

    private static double limit(final double x, final double most) {
        return Math.max(-most, Math.min(most, x));
    }

    /** Where the finger was meant to be. */
    public double correct(final double touched) {
        return (touched - mA) / (1 + mB);
    }

    /** The other way round: where it really was. */
    public double undo(final double corrected) {
        return corrected * (1 + mB) + mA;
    }

    /** The same in pixels, on a keyboard this wide; it never leaves the keyboard. */
    public int correct(final int x, final int width) {
        if (x < 0 || x >= width) return x;
        final double half = width / 2.;
        return (int) Math.max(0, Math.min(width - 1, Math.round((correct(x / half - 1) + 1) * half)));
    }

    /** Learned from enough words to recognise it again. */
    boolean isSettled() {
        return mCount >= SETTLED;
    }

    public boolean isEmpty() {
        return mCount == 0;
    }

    public String write() {
        return mCount + " " + mMeant + " " + mMeantSquared + " " + mShift + " " + mShiftMeant;
    }

    /** @param text what {@link #write} made; an empty one if it's anything else */
    public static Aim read(final String text) {
        final Aim out = new Aim();
        final String[] f = text == null ? new String[0] : text.split(" ");
        if (f.length != 5) return out;
        final double[] v = new double[5];
        try {
            for (int i = 0; i < 5; i++) {
                v[i] = Double.parseDouble(f[i]);
                if (Double.isNaN(v[i]) || Double.isInfinite(v[i])) return out;
            }
        } catch (NumberFormatException e) {
            return out;
        }
        if (v[0] < 0 || v[2] < 0 || v[2] > v[0] || v[1] * v[1] > v[0] * v[2] + 1e-6) return out;
        out.mCount = v[0];
        out.mMeant = v[1];
        out.mMeantSquared = v[2];
        out.mShift = v[3];
        out.mShiftMeant = v[4];
        out.fit();
        return out;
    }
}
