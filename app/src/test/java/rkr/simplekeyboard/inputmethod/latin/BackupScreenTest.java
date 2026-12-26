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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Supplier;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.suggest.BackupActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** The whole way: export on one phone, import on another one that knows nothing yet. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class BackupScreenTest {
    private static final Uri FILE = Uri.parse("content://files/keyboard.klawo");
    private static final String PASSWORD = "żółta łódź 7";

    private final Application mApp = RuntimeEnvironment.getApplication();
    private final DictionaryManager mWords = DictionaryManager.getInstance(mApp);
    private final SharedPreferences mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(mApp);

    @Test
    public void thereAndBack() throws Exception {
        RichInputMethodManager.init(mApp);
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        for (String locale : new String[] {"uk", "pl", "en_US"}) {
            imm.addSubtype(SubtypeLocaleUtils.getSubtypes(locale, mApp.getResources()).get(0));
        }
        imm.addSubtype(SubtypeLocaleUtils.getSubtype("uk", SubtypeLocaleUtils.LAYOUT_UKRAINIAN_FULL, mApp.getResources()));
        final TreeSet<String> layouts = layouts(imm);
        mWords.getUserDictionary("uk").add("ґешефтик");
        mWords.getUserDictionary("pl").add("Klawo");
        for (int i = 0; i < 5; i++) mWords.getWordCounts("uk").add("файно");
        mPrefs.edit().putBoolean(Settings.PREF_SWEAR_WORDS, true).putInt("some_number", 7).commit();

        final byte[] file = export();
        for (String secret : new String[] {"ґешефтик", "Klawo", "файно", Settings.PREF_SWEAR_WORDS, PASSWORD}) {
            final String all = new String(file, StandardCharsets.UTF_8);
            assertFalse(secret, all.substring(8).contains(secret));
        }

        // a phone that knows nothing yet, except for one word
        mWords.getUserDictionary("uk").remove("ґешефтик");
        mWords.getUserDictionary("pl").remove("Klawo");
        mWords.getUserDictionary("pl").add("tylko");
        mWords.forgetWordCounts();
        mPrefs.edit().clear().commit();
        imm.reloadSubtypes(mApp);
        assertFalse(layouts.equals(layouts(imm)));

        final BackupActivity screen = Robolectric.buildActivity(BackupActivity.class).setup().get();
        pick(screen, file, "not the password");
        assertEquals(mApp.getString(R.string.klawo_backup_wrong_password), message());
        assertTrue(mWords.getUserDictionary("uk").words().isEmpty());

        final AlertDialog wrong = ShadowAlertDialog.getLatestAlertDialog();
        press(AlertDialog.BUTTON_POSITIVE); // try again, without choosing the file again
        waitFor(() -> ShadowAlertDialog.getLatestAlertDialog() != wrong);
        final AlertDialog again = ShadowAlertDialog.getLatestAlertDialog();
        fill(PASSWORD);
        press(AlertDialog.BUTTON_POSITIVE);
        waitFor(() -> ShadowAlertDialog.getLatestAlertDialog() != again);
        press(AlertDialog.BUTTON_POSITIVE); // words, favourites and settings are all ticked
        waitFor(() -> mApp.getString(R.string.klawo_import_done).equals(message()));
        assertEquals(Arrays.asList("ґешефтик"), mWords.getUserDictionary("uk").words());
        assertEquals(new TreeSet<>(Arrays.asList("Klawo", "tylko")), new TreeSet<>(mWords.getUserDictionary("pl").words()));
        assertEquals(5, mWords.getWordCounts("uk").count("файно"));
        assertTrue(mPrefs.getBoolean(Settings.PREF_SWEAR_WORDS, false));
        assertEquals(7, mPrefs.getInt("some_number", 0));
        assertEquals(layouts, layouts(imm));
    }

    /** Every dead end has a button that leads out of it. */
    @Test
    public void whatHelps() throws Exception {
        final BackupActivity screen = Robolectric.buildActivity(BackupActivity.class).setup().get();
        final ShadowActivity shadow = Shadow.extract(screen);
        final ShadowContentResolver files = Shadow.extract(mApp.getContentResolver());

        files.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream("a shopping list".getBytes(StandardCharsets.UTF_8)));
        button(screen, R.string.klawo_import).performClick();
        shadow.receiveResult(shadow.getNextStartedActivityForResult().intent, Activity.RESULT_OK, new Intent().setData(FILE));
        waitFor(() -> mApp.getString(R.string.klawo_backup_not_one).equals(message()));
        press(AlertDialog.BUTTON_POSITIVE);
        final Intent picker = shadow.getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.getAction());

        files.registerInputStreamSupplier(FILE, () -> {
            throw new IllegalStateException("no connection");
        });
        shadow.receiveResult(picker, Activity.RESULT_OK, new Intent().setData(FILE));
        waitFor(() -> mApp.getString(R.string.klawo_backup_cant_open).equals(message()));
        press(AlertDialog.BUTTON_NEGATIVE);

        // the card is full: choose another place, without typing the password again
        button(screen, R.string.klawo_export).performClick();
        fill(PASSWORD, PASSWORD);
        press(AlertDialog.BUTTON_POSITIVE);
        waitFor(() -> shadow.peekNextStartedActivityForResult() != null);
        files.registerOutputStream(FILE, new java.io.OutputStream() {
            @Override
            public void write(final int b) throws java.io.IOException {
                throw new java.io.IOException("full");
            }
        });
        shadow.receiveResult(shadow.getNextStartedActivityForResult().intent, Activity.RESULT_OK, new Intent().setData(FILE));
        waitFor(() -> mApp.getString(R.string.klawo_backup_cant_save).equals(message()));
        press(AlertDialog.BUTTON_POSITIVE);
        final Intent place = shadow.getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, place.getAction());
        final ByteArrayOutputStream file = new ByteArrayOutputStream();
        files.registerOutputStream(FILE, file);
        files.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(file.toByteArray()));
        shadow.receiveResult(place, Activity.RESULT_OK, new Intent().setData(FILE));
        waitFor(() -> mApp.getString(R.string.klawo_backup_saved).equals(message()));
        assertTrue(file.size() > 0);
    }

    private byte[] export() throws Exception {
        final BackupActivity screen = Robolectric.buildActivity(BackupActivity.class).setup().get();
        button(screen, R.string.klawo_export).performClick();
        fill("short", "short");
        press(AlertDialog.BUTTON_POSITIVE);
        fill(PASSWORD, PASSWORD + "x");
        press(AlertDialog.BUTTON_POSITIVE);
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        fill(PASSWORD, PASSWORD);
        press(AlertDialog.BUTTON_POSITIVE);
        final ShadowActivity shadow = Shadow.extract(screen);
        waitFor(() -> shadow.peekNextStartedActivityForResult() != null);
        final Intent picker = shadow.getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.getAction());

        final ByteArrayOutputStream file = new ByteArrayOutputStream();
        final ShadowContentResolver files = Shadow.extract(mApp.getContentResolver());
        files.registerOutputStream(FILE, file);
        files.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(file.toByteArray()));
        shadow.receiveResult(picker, Activity.RESULT_OK, new Intent().setData(FILE));
        waitFor(() -> mApp.getString(R.string.klawo_backup_saved).equals(message()));
        return file.toByteArray();
    }

    private void pick(final BackupActivity screen, final byte[] file, final String password) throws Exception {
        final ShadowContentResolver files = Shadow.extract(mApp.getContentResolver());
        files.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(file));
        button(screen, R.string.klawo_import).performClick();
        final ShadowActivity shadow = Shadow.extract(screen);
        final AlertDialog before = ShadowAlertDialog.getLatestAlertDialog();
        shadow.receiveResult(shadow.getNextStartedActivityForResult().intent, Activity.RESULT_OK,
                new Intent().setData(FILE));
        waitFor(() -> ShadowAlertDialog.getLatestAlertDialog() != before);
        final AlertDialog question = ShadowAlertDialog.getLatestAlertDialog();
        fill(password);
        press(AlertDialog.BUTTON_POSITIVE);
        waitFor(() -> ShadowAlertDialog.getLatestAlertDialog() != question);
    }

    private static TreeSet<String> layouts(final RichInputMethodManager imm) {
        final TreeSet<String> all = new TreeSet<>();
        for (Subtype s : imm.getEnabledSubtypes(false)) all.add(s.getLocale() + ":" + s.getKeyboardLayoutSet());
        return all;
    }

    private static void press(final int which) {
        ShadowAlertDialog.getLatestAlertDialog().getButton(which).performClick();
        ShadowLooper.idleMainLooper();
    }

    private static String message() {
        final AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        if (dialog == null) return null;
        final ShadowAlertDialog shadow = Shadow.extract(dialog);
        final CharSequence text = shadow.getMessage();
        return text == null ? null : text.toString();
    }

    private static void fill(final String... texts) {
        final List<EditText> fields = new ArrayList<>();
        find(ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView(), EditText.class, fields);
        assertEquals(texts.length, fields.size());
        for (int i = 0; i < texts.length; i++) fields.get(i).setText(texts[i]);
    }

    private static Button button(final Activity screen, final int label) {
        final List<Button> all = new ArrayList<>();
        find(screen.getWindow().getDecorView(), Button.class, all);
        for (Button b : all) if (screen.getString(label).contentEquals(b.getText())) return b;
        throw new AssertionError("no such button");
    }

    private static <T> void find(final View v, final Class<T> kind, final List<T> found) {
        if (kind.isInstance(v)) found.add(kind.cast(v));
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) find(((ViewGroup) v).getChildAt(i), kind, found);
        }
    }

    /** The encryption runs on another thread and takes its time. */
    private static void waitFor(final Supplier<Boolean> done) throws InterruptedException {
        for (int i = 0; i < 600; i++) {
            ShadowLooper.idleMainLooper();
            if (done.get()) return;
            Thread.sleep(50);
        }
        assertNotNull("took too long, last message: " + message(), null);
    }
}
