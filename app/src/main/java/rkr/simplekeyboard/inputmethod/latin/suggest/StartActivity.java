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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;

/**
 * What the app icon opens. Normally it goes straight to the settings; if the keyboard crashed
 * since last time, it first shows the crash report with a Copy button (nothing is sent anywhere).
 */
public final class StartActivity extends Activity {

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String crash = CrashLog.read(this);
        if (crash == null) {
            openSettings();
            return;
        }
        final int pad = (int) (16 * getResources().getDisplayMetrics().density);
        final TextView text = new TextView(this);
        text.setText(crash);
        text.setTextIsSelectable(true);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(11);
        text.setPadding(pad, pad, pad, pad);
        final ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        new AlertDialog.Builder(this)
                .setTitle(R.string.klawo_crash_title)
                .setView(scroll)
                .setCancelable(false)
                .setPositiveButton(R.string.klawo_crash_copy, (d, w) -> {
                    final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Klawo Keyboard crash", crash));
                    Toast.makeText(this, R.string.klawo_crash_copied, Toast.LENGTH_SHORT).show();
                    CrashLog.clear(this);
                    openSettings();
                })
                .setNegativeButton(R.string.klawo_crash_dismiss, (d, w) -> {
                    CrashLog.clear(this);
                    openSettings();
                })
                .show();
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
        finish();
        overridePendingTransition(0, 0);
    }
}
