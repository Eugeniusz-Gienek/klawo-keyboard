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
 * Where the letters of the word being typed were touched. Only positions relative to the keys, only
 * until the word is finished, and only in memory. Pure Java, so it can be tested off-device.
 */
final class TouchTrace {
    private static final int MAX = 48;

    private final StringBuilder mLetters = new StringBuilder();
    private final Touch[] mTouches = new Touch[MAX];

    /** @param touch null if nobody knows where, after a long press for example */
    void add(final char letter, final Touch touch) {
        if (mLetters.length() == MAX) clear();
        mTouches[mLetters.length()] = touch;
        mLetters.append(letter);
    }

    void removeLast() {
        if (mLetters.length() > 0) mLetters.setLength(mLetters.length() - 1);
    }

    void clear() {
        mLetters.setLength(0);
    }

    /** One for each letter of this word, null where it's unknown; null if they all are. */
    Touch[] of(final String lower) {
        final int n = lower.length();
        Touch[] out = null;
        // from the end: the beginning may have been there before
        for (int i = 1; i <= Math.min(n, mLetters.length()); i++) {
            if (mLetters.charAt(mLetters.length() - i) != lower.charAt(n - i)) break;
            final Touch touch = mTouches[mLetters.length() - i];
            if (touch == null) continue;
            if (out == null) out = new Touch[n];
            out[n - i] = touch;
        }
        return out;
    }
}
