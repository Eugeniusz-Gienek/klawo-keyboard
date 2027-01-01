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

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;

/** Exports everything personal into one encrypted file, and imports it again. See {@link Backup}. */
public final class BackupActivity extends FileActivity {
    private static final int EXPORT = 1;
    private static final int IMPORT = 2;
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_FILE = 16 << 20;

    // Where the file comes from, next to the settings. Files made before 1.5.1 don't say.
    private static final String ABOUT = "#";
    static final String DEVICE = ABOUT + "device";
    static final String TABLET = ABOUT + "tablet";

    // Survives a rotation while the file picker is open. Both are encrypted.
    private static byte[] sExport;
    private static byte[] sImport;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.klawo_backup);
        addText(getText(R.string.klawo_backup_about));
        addButton(getText(R.string.klawo_export), this::askNewPassword);
        addButton(getText(R.string.klawo_import), this::chooseFile);
        addProgress();
    }

    @Override
    protected void onActivityResult(final int request, final int result, final Intent data) {
        super.onActivityResult(request, result, data);
        final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) return;
        if (request == EXPORT) {
            final byte[] file = sExport;
            inBackground(() -> {
                boolean ok = false;
                try {
                    write(uri, file);
                    ok = true;
                } finally {
                    if (!ok) delete(uri); // an empty or broken file looks too much like a backup
                }
                return null;
            }, nothing -> {
                sExport = null;
                say(R.string.klawo_backup_saved);
            }, e -> say(R.string.klawo_backup_cant_save, R.string.klawo_choose_folder, this::choosePlace));
        } else if (request == IMPORT) {
            inBackground(() -> readAll(uri), file -> {
                if (!Backup.looksLikeOne(file)) {
                    say(R.string.klawo_backup_not_one, R.string.klawo_choose_file, this::chooseFile);
                    return;
                }
                sImport = file;
                askPassword();
            }, e -> say(R.string.klawo_backup_cant_open, R.string.klawo_choose_file, this::chooseFile));
        }
    }

    // ------------------------------------------------------------------ export

    private void askNewPassword() {
        final LinearLayout box = passwordBox();
        final EditText first = passwordField(R.string.klawo_password);
        final EditText again = passwordField(R.string.klawo_password_again);
        box.addView(first);
        box.addView(again);
        final AlertDialog dialog = show(new AlertDialog.Builder(this).setTitle(R.string.klawo_export).setView(box)
                .setPositiveButton(android.R.string.ok, null).setNegativeButton(R.string.klawo_cancel, null));
        // not through the builder, so that a mistake doesn't close the dialog
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final char[] password = first.getText().toString().toCharArray();
            if (password.length < MIN_PASSWORD) {
                first.setError(getString(R.string.klawo_password_short, MIN_PASSWORD));
            } else if (!Arrays.equals(password, again.getText().toString().toCharArray())) {
                again.setError(getString(R.string.klawo_password_mismatch));
            } else {
                dialog.dismiss();
                inBackground(() -> collect().encrypt(password), file -> {
                    sExport = file;
                    choosePlace();
                }, e -> say(R.string.klawo_backup_failed, R.string.klawo_try_again, this::askNewPassword));
            }
        });
    }

    private void choosePlace() {
        if (sExport == null) { // Android closed the app while the file picker was open
            askNewPassword();
            return;
        }
        final String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream")
                .putExtra(Intent.EXTRA_TITLE, "keyboard-" + day + ".klawo"), EXPORT);
    }

    Backup collect() {
        final Backup b = new Backup();
        final DictionaryManager dicts = DictionaryManager.getInstance(this);
        for (String lang : Languages.ALL) {
            final List<String> words = dicts.getUserDictionary(lang).words();
            if (!words.isEmpty()) b.words.put(lang, words);
        }
        for (String lang : DictionaryManager.counted()) {
            final WordCounts counts = dicts.getWordCounts(lang);
            if (counts != null && counts.size() > 0) b.counts.put(lang, counts.all());
        }
        for (Map.Entry<String, ?> e : PreferenceManagerCompat.getDeviceSharedPreferences(this).getAll().entrySet()) {
            // private mode is about right now, that's nothing to bring back later
            if (e.getValue() != null && !Settings.PREF_PRIVATE.equals(e.getKey())) b.settings.put(e.getKey(), e.getValue());
        }
        b.settings.put(DEVICE, device());
        b.settings.put(TABLET, isTablet());
        return b;
    }

    private static String device() {
        return Build.MANUFACTURER + " " + Build.MODEL;
    }

    private boolean isTablet() {
        return getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /**
     * Where the taps land beside their keys is about one device. The size of the keyboard is about its screen, so it
     * goes from phone to phone, but not to a tablet. A file that doesn't say where it's from is taken for a phone's.
     *
     * @return what this setting is called if it doesn't fit here, 0 if it does
     */
    private int fitsOnlyThere(final String key, final Map<String, Object> settings) {
        if (key.startsWith(Aims.PREFS)) {
            return device().equals(settings.get(DEVICE)) ? 0 : R.string.klawo_import_left_out_touches;
        }
        if (isTablet() == Boolean.TRUE.equals(settings.get(TABLET))) return 0;
        if (key.equals(Settings.PREF_KEYBOARD_HEIGHT)) return R.string.prefs_keyboard_height_settings;
        if (key.equals(Settings.PREF_SPLIT_UPRIGHT) || key.equals(Settings.PREF_SPLIT_SIDEWAYS)) return R.string.klawo_split;
        if (key.equals(Settings.PREF_SPLIT_WIDTH)) return R.string.klawo_pref_split_width;
        if (key.equals(Settings.PREF_BOTTOM_OFFSET_PORTRAIT)) return R.string.prefs_bottom_offset_portrait_settings;
        return 0;
    }

    // ------------------------------------------------------------------ import

    private void chooseFile() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT);
    }

    private void askPassword() {
        final LinearLayout box = passwordBox();
        final EditText field = passwordField(R.string.klawo_password);
        box.addView(field);
        show(new AlertDialog.Builder(this).setTitle(R.string.klawo_import).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    final byte[] file = sImport;
                    final char[] password = field.getText().toString().toCharArray();
                    if (file == null) {
                        chooseFile();
                        return;
                    }
                    inBackground(() -> Backup.decrypt(file, password), this::askWhat,
                            e -> say(e instanceof Backup.WrongPasswordException ? R.string.klawo_backup_wrong_password
                                    : R.string.klawo_backup_failed, R.string.klawo_try_again, this::askPassword));
                })
                .setNegativeButton(R.string.klawo_cancel, null));
    }

    private void askWhat(final Backup b) {
        sImport = null;
        final String[] parts = {getString(R.string.klawo_import_words, b.wordTotal()),
                getString(R.string.klawo_import_counts, b.countTotal()), getString(R.string.klawo_import_settings)};
        final boolean[] wanted = {true, true, true};
        show(new AlertDialog.Builder(this).setTitle(R.string.klawo_import)
                .setMultiChoiceItems(parts, wanted, (d, which, on) -> wanted[which] = on)
                .setPositiveButton(R.string.klawo_import, (d, w) -> inBackground(
                        () -> apply(b, wanted[0], wanted[1], wanted[2]), leftOut -> {
                    // the keyboard keeps its list of layouts in memory, and would write the old one back
                    if (wanted[2]) {
                        RichInputMethodManager.init(this);
                        RichInputMethodManager.getInstance().reloadSubtypes(this);
                    }
                    if (leftOut.isEmpty()) {
                        say(R.string.klawo_import_done);
                    } else {
                        final StringBuilder message = new StringBuilder(getText(R.string.klawo_import_left_out)).append('\n');
                        for (int what : leftOut) message.append("\n• ").append(getText(what));
                        say(message);
                    }
                }, e -> say(R.string.klawo_backup_failed, R.string.klawo_try_again, () -> askWhat(b))))
                .setNegativeButton(R.string.klawo_cancel, null));
    }

    /**
     * What's there already stays: words and counts are added, settings are taken over.
     *
     * @return the names of what was left out, because it only fits the device it comes from
     */
    Set<Integer> apply(final Backup b, final boolean words, final boolean counts, final boolean settings) {
        final DictionaryManager dicts = DictionaryManager.getInstance(this);
        for (String lang : Languages.ALL) {
            if (words && b.words.containsKey(lang)) dicts.getUserDictionary(lang).addAll(b.words.get(lang));
        }
        for (String lang : DictionaryManager.counted()) {
            final WordCounts mine = dicts.getWordCounts(lang);
            if (counts && mine != null && b.counts.containsKey(lang)) {
                mine.merge(b.counts.get(lang));
                mine.save();
            }
        }
        final Set<Integer> leftOut = new TreeSet<>();
        if (!settings) return leftOut;
        final SharedPreferences.Editor e = PreferenceManagerCompat.getDeviceSharedPreferences(this).edit();
        for (Map.Entry<String, Object> s : b.settings.entrySet()) {
            final String key = s.getKey();
            final Object v = s.getValue();
            if (key.startsWith(ABOUT) || key.equals(Settings.PREF_PRIVATE)) continue;
            final int there = fitsOnlyThere(key, b.settings);
            if (there != 0) {
                leftOut.add(there);
                continue;
            }
            if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
            else if (v instanceof Integer) e.putInt(key, (Integer) v);
            else if (v instanceof Long) e.putLong(key, (Long) v);
            else if (v instanceof Float) e.putFloat(key, (Float) v);
            else if (v instanceof String) e.putString(key, (String) v);
            else if (v instanceof Set) {
                final Set<String> set = new HashSet<>();
                for (Object o : (Set<?>) v) set.add(o.toString());
                e.putStringSet(key, set);
            }
        }
        e.commit();
        return leftOut;
    }

    // ------------------------------------------------------------------ helpers

    private void write(final Uri uri, final byte[] file) throws IOException {
        if (file == null) throw new IOException("Android closed the app while the file picker was open");
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            out.write(file);
        }
        if (!Arrays.equals(file, readAll(uri))) throw new IOException("It isn't what was written");
    }

    private byte[] readAll(final Uri uri) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException();
            final byte[] buf = new byte[1 << 14];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < MAX_FILE) out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private LinearLayout passwordBox() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        return box;
    }

    private EditText passwordField(final int hint) {
        final EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return field;
    }
}
