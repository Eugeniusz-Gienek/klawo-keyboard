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

package rkr.simplekeyboard.inputmethod.keyboard;

import android.content.res.Configuration;
import android.content.res.Resources;

import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;

/** One half at each edge, for thumbs: when is that of any use, and how wide are they? */
public final class SplitKeyboard {
    // narrower ones are in reach as a whole
    public static final int MIN_WIDTH = 600;
    // about 5 to 6 cm: thumbs that hold something get that far
    private static final int HALF = 330;
    // leave something between them, otherwise it isn't split
    private static final float MAX = 0.45f;

    private SplitKeyboard() {
    }

    /** The way the device is held now. */
    public static boolean isPossible(final Configuration config) {
        return config.screenWidthDp >= MIN_WIDTH;
    }

    /** The setting for the way the device is held now: everybody holds it differently upright and sideways. */
    public static String preference(final Configuration config) {
        return config.orientation == Configuration.ORIENTATION_LANDSCAPE
                ? Settings.PREF_SPLIT_SIDEWAYS : Settings.PREF_SPLIT_UPRIGHT;
    }

    /** How many pixels a half may take, 0 if the keyboard is in one piece. */
    public static int half(final Resources res, final SettingsValues settings, final int keyboardWidth) {
        if (!settings.mSplit || !isPossible(res.getConfiguration())) return 0;
        return Math.round(Math.min(MAX * keyboardWidth, HALF * settings.mSplitWidth * res.getDisplayMetrics().density));
    }
}
