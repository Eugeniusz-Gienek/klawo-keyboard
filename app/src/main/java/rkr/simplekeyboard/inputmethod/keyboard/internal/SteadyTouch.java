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

package rkr.simplekeyboard.inputmethod.keyboard.internal;

import java.util.Arrays;

/**
 * Where a finger most likely is on a screen that can't make up its mind. Next to some chargers the
 * reported position of a still finger jumps around, by a little all the time and by a lot now and then.
 * The middle of the last few positions hardly moves. Pure Java, so it can be tested off-device.
 */
public final class SteadyTouch {
    // about as long as a tap: long enough to calm down, short enough to follow a finger that slides
    private static final int WINDOW = 100; // milliseconds
    private static final int MAX = 64;

    private final int[] mX = new int[MAX];
    private final int[] mY = new int[MAX];
    private final long[] mTime = new long[MAX];
    private int mCount; // all of them since the finger came down, also those that are forgotten

    public void start(final int x, final int y, final long time) {
        mCount = 0;
        add(x, y, time);
    }

    public void add(final int x, final int y, final long time) {
        final int at = mCount++ % MAX;
        mX[at] = x;
        mY[at] = y;
        mTime[at] = time;
    }

    public int x() {
        return middle(mX);
    }

    public int y() {
        return middle(mY);
    }

    private int middle(final int[] values) {
        // of two nobody knows which one is wrong: stay where the finger came down
        if (mCount == 2) return values[0];
        final long newest = mTime[(mCount - 1) % MAX];
        final int[] recent = new int[Math.min(mCount, MAX)];
        int n = 0;
        for (int i = 0; i < recent.length; i++) {
            if (newest - mTime[i] <= WINDOW) recent[n++] = values[i];
        }
        Arrays.sort(recent, 0, n);
        return n % 2 == 1 ? recent[n / 2] : (recent[n / 2 - 1] + recent[n / 2]) / 2;
    }
}
