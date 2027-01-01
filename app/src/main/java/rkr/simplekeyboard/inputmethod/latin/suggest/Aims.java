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

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.BatteryManager;
import android.os.SystemClock;

import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.PowerSource;

/** Keeps an {@link Aim} for wireless chargers and one for cables, each upright and sideways, in one piece and split. */
public final class Aims {
    static final String PREFS = "pref_aim_";

    private static Aim sAim; // null if there's nothing to correct
    private static String sKey; // null if there's nothing to learn
    private static Aim sStand; // on battery: how the taps would land on the wireless charger, if that's known
    private static final Stance sStance = new Stance();
    private static boolean sChanged;
    private static boolean sSplit;

    private Aims() {
    }

    /** @param plugged one of BatteryManager.BATTERY_PLUGGED_…, 0 if touches should stay as they are */
    public static Aim use(final Context context, final int plugged) {
        save(context);
        sStand = null;
        sKey = plugged == 0 ? null : key(context, plugged);
        sAim = sKey == null ? null : read(context, sKey);
        if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) {
            sStance.maybe();
        } else {
            sStance.no();
        }
        return sAim;
    }

    /** On battery, or on a charger that stopped? @return null if the phone isn't on it, as far as one can tell */
    public static Aim useIfOnStand(final Context context) {
        save(context);
        sKey = null;
        final Aim stand = read(context, key(context, BatteryManager.BATTERY_PLUGGED_WIRELESS));
        sStand = stand.isSettled() ? stand : null;
        sStance.now(SystemClock.uptimeMillis());
        sAim = sStand != null && sStance.isThere() ? sStand : null;
        return sAim;
    }

    /** Call PowerSource.update() afterwards. */
    public static void setSplit(final Context context, final boolean split) {
        if (split == sSplit) return;
        save(context);
        sSplit = split;
    }

    /** What's done to the taps right now, null for nothing. */
    static Aim now() {
        return sAim;
    }

    static boolean wantsTaps() {
        return sKey != null || sStand != null;
    }

    /** @param taps see {@link Stance#typed}; @return true if the phone was picked up or put down, it seems */
    static boolean typed(final double[] taps) {
        if (sStand == null) return false;
        sStance.now(SystemClock.uptimeMillis());
        sStance.typed(sStand, taps);
        return sStance.isThere() != (sAim != null);
    }

    static void learn(final double meant, final double touched) {
        if (sKey == null) return;
        sAim.learn(meant, touched);
        sChanged = true;
    }

    static void save(final Context context) {
        if (sChanged) write(context, sKey, sAim);
        sChanged = false;
    }

    // ------------------------------------------------------------------ for the touch test

    static String key(final Context context, final int plugged) {
        final boolean sideways = context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        return PREFS + (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS ? "wireless" : "cable")
                + (sideways ? "_sideways" : "") + (sSplit ? "_split" : "");
    }

    static Aim read(final Context context, final String key) {
        final Object text = PreferenceManagerCompat.getDeviceSharedPreferences(context).getAll().get(key);
        return Aim.read(text instanceof String ? (String) text : null);
    }

    static void write(final Context context, final String key, final Aim aim) {
        PreferenceManagerCompat.getDeviceSharedPreferences(context).edit().putString(key, aim.write()).apply();
    }

    static void forget(final Context context) {
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        final SharedPreferences.Editor e = prefs.edit();
        for (String key : prefs.getAll().keySet()) if (key.startsWith(PREFS)) e.remove(key);
        e.apply();
        sChanged = false;
        sStand = null;
        sStance.no();
        PowerSource.update(context);
    }
}
