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

package rkr.simplekeyboard.inputmethod.latin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;

import rkr.simplekeyboard.inputmethod.keyboard.PointerTracker;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;
import rkr.simplekeyboard.inputmethod.latin.suggest.Aim;
import rkr.simplekeyboard.inputmethod.latin.suggest.Aims;

/**
 * Chargers, wireless ones most of all, can make the touch screen nervous. Knows whether the phone is on
 * one and steadies the touches then, if you want that. A wireless one can stop without a word: then the
 * taps tell. Needs no permission.
 */
public final class PowerSource extends BroadcastReceiver {
    // Android announces the charger a moment before it knows what kind it is
    private static final int ONCE_MORE = 1500;

    private final Handler mHandler = new Handler(Looper.getMainLooper());

    /** One of BatteryManager.BATTERY_PLUGGED_…, 0 on battery. */
    public static int plugged(final Context context) {
        final Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
    }

    static boolean wantsSteady(final String when, final int plugged) {
        switch (when) {
            case Settings.STEADY_TYPING_OFF: return false;
            case Settings.STEADY_TYPING_WIRELESS: return plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS;
            default: return plugged != 0;
        }
    }

    void start(final Context context) {
        final IntentFilter filter = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        context.registerReceiver(this, filter);
        update(context);
    }

    void stop(final Context context) {
        mHandler.removeCallbacksAndMessages(null);
        context.unregisterReceiver(this);
    }

    @Override
    public void onReceive(final Context context, final Intent intent) {
        update(context);
        mHandler.postDelayed(() -> update(context), ONCE_MORE);
    }

    /** Is typing being steadied with this power source? */
    public static boolean isSteady(final int plugged) {
        final SettingsValues settings = Settings.getInstance().getCurrent();
        return settings != null && wantsSteady(settings.mSteadyTyping, plugged);
    }

    /** Something changed: the charger, the settings, or what the taps say about where the phone is. */
    public static void update(final Context context) {
        final int plugged = plugged(context);
        final boolean steady = isSteady(plugged);
        final Aim aim = plugged == 0 && isSteady(BatteryManager.BATTERY_PLUGGED_WIRELESS)
                ? Aims.useIfOnStand(context) : Aims.use(context, steady ? plugged : 0);
        PointerTracker.setSteady(steady || aim != null, aim);
    }
}
