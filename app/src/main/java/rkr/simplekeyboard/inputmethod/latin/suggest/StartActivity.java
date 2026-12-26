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
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;

/**
 * What the app icon opens. Normally it goes straight to the settings; if the keyboard crashed
 * since last time, it first shows the crash report. "Report" copies it and opens the form for it in
 * the browser; the keyboard itself never sends anything.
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
                .setPositiveButton(R.string.klawo_crash_report, (d, w) -> {
                    copy(crash);
                    CrashLog.clear(this);
                    openSettings();
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.klawo_report_url))));
                        Toast.makeText(this, R.string.klawo_crash_paste, Toast.LENGTH_LONG).show();
                    } catch (ActivityNotFoundException e) { // no browser: here's where to go
                        Toast.makeText(this, getString(R.string.klawo_crash_copied) + "\n"
                                + getString(R.string.klawo_report_url), Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton(R.string.klawo_crash_copy, (d, w) -> {
                    copy(crash);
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

    private void copy(final String crash) {
        final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Klawo Keyboard crash", crash));
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
        finish();
        overridePendingTransition(0, 0);
    }
}
