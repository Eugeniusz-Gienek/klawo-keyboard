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
 * Is the phone standing on its wireless charger, although Android says it isn't charging? Chargers stop
 * without telling anybody. But the taps land where they always do on that stand ({@link Aim}), so a few
 * words are enough to tell it from a phone in your hands. It's one number that says how likely that is,
 * and it's only kept in memory. Pure Java, unit tested.
 */
final class Stance {
    // how far taps are spread around the place they are aimed at; half a keyboard is 1
    private static final double SPREAD = 0.041;
    // a single tap doesn't prove more than this
    private static final double AT_MOST = 1;
    // so often the phone is picked up or put down between two words
    private static final double MOVED = 0.01;
    private static final double UNLIKELY = 0.02;
    private static final double SURE = 0.7;
    // after such a break it may be somewhere else
    private static final long BREAK = 60000;

    private double mLikely = UNLIKELY;
    private long mTime;

    /** There's no reason to think so. */
    void no() {
        mLikely = UNLIKELY;
    }

    /** It is right now, so when charging stops it may have been picked up, or not. */
    void maybe() {
        mLikely = 0.5;
    }

    /** Has to be called before {@link #isThere} if some time may have passed. */
    void now(final long time) {
        if (time - mTime > BREAK) mLikely = Math.min(0.5, mLikely);
        mTime = time;
    }

    /**
     * A word was typed.
     * @param stand how taps land on the stand
     * @param taps which key was meant and where the finger was, for each letter, from -1 to 1
     */
    void typed(final Aim stand, final double[] taps) {
        double evidence = 0;
        for (int i = 0; i + 1 < taps.length; i += 2) {
            final double there = stand.undo(taps[i]) - taps[i], shift = taps[i + 1] - taps[i];
            final double e = (shift * shift - (shift - there) * (shift - there)) / (2 * SPREAD * SPREAD);
            evidence += Math.max(-AT_MOST, Math.min(AT_MOST, e));
        }
        final double odds = mLikely / (1 - mLikely) * Math.exp(evidence);
        final double likely = odds / (1 + odds);
        // never quite certain, so it can always change its mind
        mLikely = Math.max(UNLIKELY, likely * (1 - MOVED) + (1 - likely) * MOVED);
    }

    boolean isThere() {
        return mLikely >= SURE;
    }
}
