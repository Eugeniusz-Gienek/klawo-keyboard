package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Application;
import android.app.Fragment;
import android.content.Intent;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceScreen;
import android.widget.LinearLayout;
import android.widget.Switch;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboMenuItem;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.TreeSet;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.settings.LanguagesSettingsFragment;
import rkr.simplekeyboard.inputmethod.latin.settings.PreferencesSettingsFragment;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFile;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFiles;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Settings → Languages: turning a language off for a while, and removing it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LanguagesScreenTest {
    private final Application mApp = RuntimeEnvironment.getApplication();
    private RichInputMethodManager mImm;
    private LanguagesSettingsFragment mScreen;

    @Before
    public void englishGermanPolish() throws Exception {
        LanguageFiles.setList(LanguageFile.readList(new ByteArrayInputStream(
                "de 1 5000 00 x\nes 1 7000 00 x\n".getBytes(StandardCharsets.UTF_8))));
        RichInputMethodManager.init(mApp);
        mImm = RichInputMethodManager.getInstance();
        use("en_US", "de", "pl");
    }

    @After
    public void theRealListAgain() {
        LanguageFiles.setList(null);
        use("en_US");
    }

    private void use(final String... locales) {
        for (Subtype s : mImm.getSubtypesWithPaused()) mImm.setPaused(s.getLocale(), false);
        for (String l : locales) mImm.addSubtype(layout(l, 0));
        for (Subtype s : mImm.getSubtypesWithPaused()) {
            if (!Arrays.asList(locales).contains(s.getLocale())) mImm.removeSubtype(s);
        }
        mImm.setCurrentSubtype(layout(locales[0], 0));
        assertEquals(locales.length, on().size());
    }

    private Subtype layout(final String locale, final int which) {
        return SubtypeLocaleUtils.getSubtypes(locale, mApp.getResources()).get(which);
    }

    private TreeSet<String> on() {
        final TreeSet<String> all = new TreeSet<>();
        for (Subtype s : mImm.getEnabledSubtypes(false)) all.add(s.getLocale());
        return all;
    }

    private void open() {
        final SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class,
                new Intent(mApp, SettingsActivity.class).putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT,
                        LanguagesSettingsFragment.class.getName())).setup().get();
        for (Fragment f : settings.getFragmentManager().getFragments()) {
            if (f instanceof LanguagesSettingsFragment) mScreen = (LanguagesSettingsFragment) f;
        }
        assertNotNull(mScreen);
    }

    private Preference row(final String title) {
        final PreferenceScreen all = mScreen.getPreferenceScreen();
        for (int i = 0; i < all.getPreferenceCount(); i++) {
            if (title.contentEquals(all.getPreference(i).getTitle())) return all.getPreference(i);
        }
        return null;
    }

    private Switch onOff(final String title) {
        return row(title).getView(null, new LinearLayout(mScreen.getActivity())).findViewById(R.id.klawo_language_on);
    }

    private static AlertDialog dialog() {
        ShadowLooper.idleMainLooper();
        return ShadowAlertDialog.getLatestAlertDialog();
    }

    private static String message() {
        final ShadowAlertDialog shadow = Shadow.extract(dialog());
        return String.valueOf(shadow.getMessage());
    }

    @Test
    public void offForNow() {
        mImm.setCurrentSubtype(layout("de", 0));
        open();
        assertFalse(onOff("German").isFocusable()); // or the row couldn't be opened any more
        assertTrue(onOff("German").isChecked());
        onOff("German").performClick();
        assertFalse(onOff("German").isChecked());
        assertEquals(mApp.getString(R.string.klawo_language_off), row("German").getSummary());

        // nobody but the settings knows it now
        assertEquals("[en_US, pl]", on().toString());
        assertFalse("de".equals(mImm.getCurrentSubtype().getLocale()));
        for (int i = 0; i < 5; i++) {
            mImm.switchToNextInputMethod(null, true);
            assertFalse("de".equals(mImm.getCurrentSubtype().getLocale()));
        }
        assertFalse(mImm.setCurrentSubtype(layout("de", 0)));
        assertFalse(DictionaryManager.getInstance(mApp).languagesInUse().contains("de"));

        // also after a restart, and with another layout added meanwhile
        mImm.addSubtype(layout("de", 1));
        mImm.reloadSubtypes(mApp);
        assertTrue(mImm.isPaused("de"));
        assertEquals("[en_US, pl]", on().toString());

        onOff("German").performClick();
        assertFalse(mImm.isPaused("de"));
        assertEquals("[de, en_US, pl]", on().toString());
        assertTrue(mImm.getEnabledSubtypes(false).contains(layout("de", 0)));
        assertTrue(mImm.getEnabledSubtypes(false).contains(layout("de", 1)));
    }

    @Test
    public void oneStaysOn() {
        open();
        onOff("German").performClick();
        onOff("Polish").performClick();
        onOff("English (US)").performClick();
        assertEquals("[en_US]", on().toString());
        assertTrue(onOff("English (US)").isChecked());
        assertEquals(mApp.getString(R.string.klawo_last_language), message());
        // and the way out is right there
        final AlertDialog why = dialog();
        why.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue(dialog() != why && dialog().isShowing());
    }

    private File germanFile() throws Exception {
        final File file = new File(mApp.createDeviceProtectedStorageContext().getFilesDir(), "languages/de-1.lang");
        assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs());
        try (RandomAccessFile f = new RandomAccessFile(file, "rw")) {
            f.setLength(5000);
        }
        assertNotNull(LanguageFiles.installed(mApp, "de"));
        return file;
    }

    private void remove(final int... rows) {
        mScreen.onOptionsItemSelected(new RoboMenuItem(R.id.action_remove_language));
        final AlertDialog which = dialog();
        for (int i : rows) which.getListView().performItemClick(null, i, i);
        which.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
    }

    /** Removed means gone, file included, but only after you've agreed. */
    @Test
    public void removingTakesTheFile() throws Exception {
        final File file = germanFile();
        open();
        remove(1); // English, German, Polish
        assertTrue(message(), message().startsWith("German: the downloaded language file (5"));
        dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        assertFalse(dialog().isShowing());
        assertEquals("[de, en_US, pl]", on().toString());
        assertTrue(file.exists());

        // or just a break from it
        remove(1);
        dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        assertFalse(dialog().isShowing());
        assertTrue(mImm.isPaused("de"));
        assertFalse(onOff("German").isChecked());
        assertTrue(file.exists());

        remove(1);
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertNull(row("German"));
        assertFalse(mImm.isPaused("de"));
        assertFalse(file.exists());

        // nothing to warn about with Polish
        remove(1);
        assertFalse(dialog().isShowing());
        assertEquals("[en_US]", on().toString());
    }

    /** Two kinds of German share one file: it stays as long as one of them does. */
    @Test
    public void theFileStaysForTheOther() throws Exception {
        final File file = germanFile();
        use("en_US", "de", "de_CH");
        open();
        remove(1);
        assertEquals("[de_CH, en_US]", on().toString());
        assertTrue(file.exists());
        remove(1);
        assertEquals("[de_CH, en_US]", on().toString());
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("[en_US]", on().toString());
        assertFalse(file.exists());
    }

    /** After an import, or from an older version: no file without a language you can see. */
    @Test
    public void leftoversShowUp() throws Exception {
        use("en_US", "pl");
        germanFile();
        open();
        assertNotNull(row("German"));
        assertFalse(onOff("German").isChecked());
        assertEquals("[en_US, pl]", on().toString());
        assertEquals("en_US", mImm.getCurrentSubtype().getLocale());
        assertNull(row("Spanish"));
    }

    /** Preferences → More languages: a language you don't have yet is added on the way to its file. */
    @Test
    public void moreLanguagesAddsTheLanguage() {
        final SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class,
                new Intent(mApp, SettingsActivity.class).putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT,
                        PreferencesSettingsFragment.class.getName())).setup().get();
        PreferencesSettingsFragment screen = null;
        for (Fragment f : settings.getFragmentManager().getFragments()) {
            if (f instanceof PreferencesSettingsFragment) screen = (PreferencesSettingsFragment) f;
        }
        final Preference more = screen.findPreference("pref_more_languages");
        final ShadowActivity shadow = Shadow.extract(settings);
        more.getOnPreferenceClickListener().onPreferenceClick(more);
        choose(0); // Deutsch: it's there already
        assertEquals("de", shadow.getNextStartedActivity().getStringExtra("lang"));

        more.getOnPreferenceClickListener().onPreferenceClick(more);
        choose(1); // Español
        assertNull(shadow.getNextStartedActivity());
        assertEquals("[de, en_US, pl]", on().toString());
        choose(0); // Spanish, Spanish (US), Spanish (Latin America)
        assertEquals("es", shadow.getNextStartedActivity().getStringExtra("lang"));
        assertEquals("[de, en_US, es, pl]", on().toString());
    }

    private static void choose(final int item) {
        dialog().getListView().performItemClick(null, item, item);
        ShadowLooper.idleMainLooper();
    }

    /** If only languages that are off are left, one of them has to come on. */
    @Test
    public void removingTheOnlyOneThatIsOn() {
        assertTrue(mImm.setPaused("de", true));
        assertTrue(mImm.setPaused("pl", true));
        open();
        remove(0);
        assertEquals("[de]", on().toString());
        assertTrue(mImm.isPaused("pl"));
        assertEquals("de", mImm.getCurrentSubtype().getLocale());
    }
}
