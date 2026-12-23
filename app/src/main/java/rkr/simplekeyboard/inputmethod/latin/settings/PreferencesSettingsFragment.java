/*
 * Copyright (C) 2014 The Android Open Source Project
 * Copyright (C) 2025 Raimondas Rimkus
 * Copyright (C) 2021 wittmane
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

package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.SwitchPreference;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.suggest.BackupActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.Languages;
import rkr.simplekeyboard.inputmethod.latin.suggest.UserWordsActivity;

/**
 * "Preferences" settings sub screen.
 *
 * This settings sub screen handles the following input preferences.
 * - Auto-capitalization
 * - Show separate number row
 * - Show special characters
 * - Show language switch key
 * - Show on-screen keyboard
 * - Switch to other keyboards
 * - Space swipe cursor move
 * - Delete swipe
 */
public final class PreferencesSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        addPreferencesFromResource(R.xml.prefs_screen_preferences);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            removePreference(Settings.PREF_USE_ON_SCREEN);
        }

        for (String key : new String[] {Settings.PREF_CONTEXT_HINTS, Settings.PREF_LANGUAGE_DETECTION}) {
            final StringBuilder names = new StringBuilder();
            for (String lang : key.equals(Settings.PREF_CONTEXT_HINTS) ? Languages.WITH_CONTEXT : Languages.detectable()) {
                names.append(names.length() > 0 ? ", " : "").append(Languages.nameOf(lang));
            }
            final Preference p = findPreference(key);
            // a list shows "%s", its current value, so ask for the text as it's written
            final CharSequence about = p instanceof ListPreference ? "%s" : p.getSummary();
            p.setSummary(about + "\n" + getString(R.string.klawo_so_far, names));
        }

        opens("pref_personal_dictionary", UserWordsActivity.class);
        opens("pref_backup", BackupActivity.class);

        final SwitchPreference swear = (SwitchPreference) findPreference(Settings.PREF_SWEAR_WORDS);
        if (swear != null) {
            swear.setOnPreferenceChangeListener((p, on) -> {
                if (!(Boolean) on) return true;
                // only after you've read what it means
                new AlertDialog.Builder(getActivity())
                        .setTitle(R.string.klawo_pref_swear_words)
                        .setMessage(R.string.klawo_swear_words_warning)
                        .setPositiveButton(R.string.klawo_turn_on, (d, which) -> swear.setChecked(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                return false;
            });
        }

        final Preference forget = findPreference(Settings.PREF_FORGET_WORD_COUNTS);
        if (forget != null) {
            forget.setOnPreferenceClickListener(p -> {
                new AlertDialog.Builder(getActivity())
                        .setMessage(R.string.klawo_forget_word_counts_question)
                        .setPositiveButton(R.string.klawo_forget, (d, which) -> {
                            DictionaryManager.getInstance(getActivity()).forgetWordCounts();
                            showCountedWords();
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                return true;
            });
        }
    }

    private void opens(final String key, final Class<?> screen) {
        final Preference p = findPreference(key);
        if (p == null) return;
        p.setOnPreferenceClickListener(x -> {
            startActivity(new Intent(getActivity(), screen));
            return true;
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        showCountedWords();
    }

    private void showCountedWords() {
        final Preference forget = findPreference(Settings.PREF_FORGET_WORD_COUNTS);
        if (forget == null) return;
        final int n = DictionaryManager.getInstance(getActivity()).countedWords();
        forget.setSummary(getString(R.string.klawo_forget_word_counts_summary, n));
        forget.setEnabled(n > 0);
    }
}
