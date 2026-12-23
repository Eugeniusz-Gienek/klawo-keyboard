package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Application;
import android.app.Fragment;
import android.content.Intent;
import android.preference.PreferenceActivity;
import android.preference.SwitchPreference;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.HashSet;
import java.util.Set;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.settings.PreferencesSettingsFragment;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.BackupActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.Languages;
import rkr.simplekeyboard.inputmethod.latin.suggest.StartActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.UserWordsActivity;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Opens every screen and starts the keyboard in a simulated Android, so crashes show up in CI. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SmokeTest {

    @Test
    public void appIconOpens() {
        Robolectric.buildActivity(StartActivity.class).setup();
    }

    @Test
    public void settingsOpen() {
        Robolectric.buildActivity(SettingsActivity.class).setup();
    }

    @Test
    public void preferencesScreenOpens() {
        final Intent intent = new Intent(RuntimeEnvironment.getApplication(), SettingsActivity.class)
                .putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT, PreferencesSettingsFragment.class.getName());
        Robolectric.buildActivity(SettingsActivity.class, intent).setup();
    }

    /** Swear words are off, and turning them on takes a yes to the warning. */
    @Test
    public void swearWordsNeedAYes() {
        final Intent intent = new Intent(RuntimeEnvironment.getApplication(), SettingsActivity.class)
                .putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT, PreferencesSettingsFragment.class.getName());
        final SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class, intent).setup().get();
        SwitchPreference swear = null;
        for (Fragment f : activity.getFragmentManager().getFragments()) {
            if (f instanceof PreferencesSettingsFragment) {
                swear = (SwitchPreference) ((PreferencesSettingsFragment) f).findPreference(Settings.PREF_SWEAR_WORDS);
            }
        }
        assertNotNull(swear);
        assertFalse(swear.isChecked());
        assertFalse(swear.getOnPreferenceChangeListener().onPreferenceChange(swear, true));
        assertFalse(swear.isChecked());
        final AlertDialog warning = ShadowAlertDialog.getLatestAlertDialog();
        warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        assertFalse(swear.isChecked());
        assertFalse(swear.getOnPreferenceChangeListener().onPreferenceChange(swear, true));
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(swear.isChecked());
        // turning it off needs no questions
        assertTrue(swear.getOnPreferenceChangeListener().onPreferenceChange(swear, false));
    }

    @Test
    public void backupOpens() {
        Robolectric.buildActivity(BackupActivity.class).setup();
    }

    /** Every language has words, a layout to type it with, and a name. */
    @Test
    public void everyLanguageIsComplete() {
        final Application app = RuntimeEnvironment.getApplication();
        final Set<String> typed = new HashSet<>();
        for (String locale : SubtypeLocaleUtils.getSupportedLocales()) typed.add(Languages.of(locale));
        for (String lang : Languages.ALL) {
            assertTrue(lang, typed.contains(lang));
            assertNotNull(lang, DictionaryManager.getInstance(app).loadBlocking(lang));
            assertFalse(lang, Languages.nameOf(lang).equals(lang));
        }
    }

    @Test
    public void personalDictionaryOpens() {
        Robolectric.buildActivity(UserWordsActivity.class).setup();
    }

    @Test
    public void keyboardStarts() {
        final LatinIME ime = Robolectric.buildService(LatinIME.class).create().get();
        final View view = ime.onCreateInputView();
        assertNotNull(view.findViewById(R.id.suggestion_strip));
        ime.setInputView(view);
        final EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        ime.onStartInput(ei, false);
        ime.onStartInputView(ei, false);
        ime.onCodeInput('t', 0, 0, false);
        ime.onCodeInput('e', 0, 0, false);
        ime.onCodeInput('h', 0, 0, false);
        ime.onCodeInput(' ', 0, 0, false);
        ime.onFinishInputView(true);
    }
}
