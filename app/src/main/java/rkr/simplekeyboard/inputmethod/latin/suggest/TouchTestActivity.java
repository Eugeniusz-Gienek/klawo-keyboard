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

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.storage.StorageManager;
import android.preference.PreferenceActivity;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.keyboard.internal.TouchLog;
import rkr.simplekeyboard.inputmethod.latin.PowerSource;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.settings.LanguagesSettingsFragment;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/**
 * Type a few given sentences, once without a charger and once on it, and see how nervous it makes the
 * screen and how much the keyboard can do about it. What's written down stays on the phone unless you
 * save it as a file.
 */
public final class TouchTestActivity extends FileActivity {
    private static final String TAG = "TouchTestActivity";
    private static final String FILE = "touch-test.txt";
    private static final int SAVE = 1;

    private final TouchLog mLog = new TouchLog();
    private StringBuilder mRun; // null if nobody's typing
    private TextView mPower;
    private final BroadcastReceiver mPowerListener = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent battery) {
            if (mPower != null) mPower.setText(power());
        }
    };
    private String[] mSentences;
    private int mAt;
    private boolean mLearn; // there's a new run

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RichInputMethodManager.init(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(mPowerListener, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (mRun == null) {
            showStart();
        } else {
            TouchLog.use(mLog);
        }
    }

    @Override
    protected void onPause() {
        TouchLog.use(null);
        unregisterReceiver(mPowerListener);
        super.onPause();
    }

    // ------------------------------------------------------------------ typing

    private void start() {
        final String keyboard = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        if (keyboard == null || !keyboard.startsWith(getPackageName() + "/")) {
            say(R.string.klawo_touch_test_keyboard, R.string.klawo_touch_test_choose, () ->
                    ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker());
            return;
        }
        final Subtype layout = RichInputMethodManager.getInstance().getCurrentSubtype();
        String lang = Languages.of(layout.getLocale());
        if (!TouchTest.SENTENCES.containsKey(lang)) {
            lang = "en";
            if (!SubtypeLocaleUtils.hasEnglishLetters(layout)) {
                say(R.string.klawo_touch_test_letters, R.string.select_language, () ->
                        startActivity(new Intent(this, SettingsActivity.class).putExtra(
                                PreferenceActivity.EXTRA_SHOW_FRAGMENT, LanguagesSettingsFragment.class.getName())));
                return;
            }
        }
        mSentences = TouchTest.SENTENCES.get(lang);
        final SettingsValues settings = rkr.simplekeyboard.inputmethod.latin.settings.Settings.getInstance().getCurrent();
        final int swipeDelay = settings == null || !settings.mSpaceSwipeEnabled ? -1 : settings.mKeyLongpressTimeout / 3;
        final int plugged = PowerSource.plugged(this);
        mRun = new StringBuilder("run ").append(plugged).append(' ')
                .append(lang).append(' ')
                .append(getResources().getDisplayMetrics().density).append(' ').append(swipeDelay);
        final Aim aim = PowerSource.isSteady(plugged) ? Aims.read(this, Aims.key(this, plugged)) : Aims.now();
        if (aim != null) mRun.append(' ').append(aim.write());
        mRun.append('\n');
        mAt = 0;
        mLog.take();
        TouchLog.use(mLog);
        showSentence();
    }

    private void showSentence() {
        clear();
        addText(getString(R.string.klawo_touch_test_type, mAt + 1, mSentences.length));
        final TextView sentence = new TextView(this);
        sentence.setText(mSentences[mAt]);
        sentence.setTextSize(24);
        sentence.setPadding(0, 0, 0, dp(16));
        addView(sentence);
        final EditText field = new EditText(this);
        field.setTextSize(20);
        // bare letters: no autocorrect in between
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        field.setOnEditorActionListener((v, action, event) -> {
            next();
            return true;
        });
        addView(field);
        addButton(getText(R.string.klawo_touch_test_next), this::next);
        field.requestFocus();
        field.postDelayed(() -> ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(field, 0), 200);
    }

    private void next() {
        if (mRun == null) return;
        mRun.append("say ").append(mSentences[mAt]).append('\n').append(mLog.take());
        if (++mAt < mSentences.length) {
            showSentence();
            return;
        }
        TouchLog.use(null);
        final String run = mRun.toString();
        mRun = null;
        try (OutputStream out = new FileOutputStream(file(), true)) {
            out.write(run.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "Can't keep the touch test", e);
            say(getString(R.string.klawo_smart_no_room, "1 MB"), R.string.klawo_smart_free_space, () ->
                    startActivity(new Intent(StorageManager.ACTION_MANAGE_STORAGE)));
        }
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
        mLearn = true;
        showStart();
    }

    @Override
    public void onBackPressed() {
        if (mRun == null) {
            super.onBackPressed();
            return;
        }
        TouchLog.use(null);
        mRun = null;
        showStart();
    }

    // ------------------------------------------------------------------ results

    private File file() {
        return new File(getNoBackupFilesDir(), FILE);
    }

    private String readFile() throws IOException {
        if (!file().exists()) return "";
        try (InputStream in = new FileInputStream(file())) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer)) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void showStart() {
        clear();
        addText(getText(R.string.klawo_touch_test_about));
        mPower = addText(power());
        addButton(getText(R.string.klawo_touch_test_start), this::start);
        addProgress();
        inBackground(() -> {
            final List<String> lines = new ArrayList<>();
            final List<TouchTest.Run> runs = TouchTest.read(readFile());
            learnFrom(runs);
            final Aim stand = Aims.read(this, Aims.key(this, BatteryManager.BATTERY_PLUGGED_WIRELESS));
            final boolean guess = stand.isSettled() && PowerSource.isSteady(BatteryManager.BATTERY_PLUGGED_WIRELESS);
            for (TouchTest.Run run : runs) lines.add(describe(run, guess && run.power == 0 ? stand : null));
            return lines;
        }, lines -> {
            if (lines.isEmpty() || mRun != null) return;
            for (String line : lines) addText(line).setPadding(0, dp(8), 0, dp(16));
            addButton(getText(R.string.klawo_touch_test_save), this::save);
            addButton(getText(R.string.klawo_touch_test_delete), () -> {
                if (!file().delete()) Log.w(TAG, "Can't delete the touch test");
                Aims.forget(this);
                showStart();
            });
        }, e -> {
            Log.w(TAG, "Can't read the touch test", e);
            say(R.string.klawo_touch_test_broken, R.string.klawo_touch_test_delete, () -> {
                if (!file().delete()) Log.w(TAG, "Can't delete the touch test");
                showStart();
            });
        });
    }

    /** Nobody has to type for days first: the test knows best what was meant. */
    private void learnFrom(final List<TouchTest.Run> runs) {
        for (int i = runs.size() - 1; i >= 0; i--) {
            final TouchTest.Run run = runs.get(i);
            if (run.power == 0) continue;
            final String key = Aims.key(this, run.power);
            final Aim aim = Aims.read(this, key);
            if (!aim.isEmpty() && !(mLearn && i == runs.size() - 1)) continue;
            TouchTest.teach(aim, run);
            Aims.write(this, key, aim);
        }
        mLearn = false;
    }

    private String power() {
        return getString(R.string.klawo_touch_test_power, nameOf(PowerSource.plugged(this)));
    }

    private String nameOf(final int power) {
        return getString(power == 0 ? R.string.klawo_touch_test_battery
                : power == BatteryManager.BATTERY_PLUGGED_WIRELESS ? R.string.klawo_touch_test_wireless
                : R.string.klawo_touch_test_cable);
    }

    private String describe(final TouchTest.Run run, final Aim stand) {
        final DictionaryManager dictionaries = DictionaryManager.getInstance(this);
        final Suggester suggester = dictionaries.loadBlocking(run.getLanguage());
        final ContextChecker context = dictionaries.getContextIfLoaded(run.getLanguage());
        final TouchTest.Result before = TouchTest.result(run, TouchTest.Rules.BEFORE, suggester, context);
        final TouchTest.Result now = TouchTest.result(run,
                run.power == 0 ? TouchTest.Rules.NOW : TouchTest.Rules.STEADY, suggester, context, stand);
        final TouchTest.Noise noise = TouchTest.noise(run);
        final float[] shift = TouchTest.shift(run);
        return getString(R.string.klawo_touch_test_result, nameOf(run.power), before.letters,
                before.mistakes(), now.mistakes(), before.wrong, now.wrong, before.missing, now.missing,
                before.extra, now.extra, before.wrongWordsInTheEnd, now.wrongWordsInTheEnd, before.words,
                noise.usually, noise.atWorst, noise.echoes, noise.ghosts, noise.cancelled) + '\n'
                + getString(R.string.klawo_touch_test_shift, shift[0], shift[1])
                + (run.power != 0 && PowerSource.isSteady(run.power)
                        ? '\n' + getString(R.string.klawo_touch_test_learned) : "")
                + (now.onStand ? '\n' + getString(R.string.klawo_touch_test_stand) : "");
    }

    // ------------------------------------------------------------------ the file

    private void save() {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "klawo-touch-test.txt"), SAVE);
    }

    @Override
    protected void onActivityResult(final int request, final int result, final Intent data) {
        super.onActivityResult(request, result, data);
        final Uri to = data == null ? null : data.getData();
        if (request != SAVE || result != RESULT_OK || to == null) return;
        inBackground(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(to, "wt")) {
                out.write(readFile().getBytes(StandardCharsets.UTF_8));
            }
            return null;
        }, done -> say(R.string.klawo_touch_test_saved), e -> {
            Log.w(TAG, "Can't save the touch test", e);
            say(R.string.klawo_touch_test_not_saved, R.string.klawo_touch_test_save, this::save);
        });
    }
}
