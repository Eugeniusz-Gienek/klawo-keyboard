package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Fragment;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceScreen;
import android.preference.SwitchPreference;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import org.junit.After;
import org.junit.Before;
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
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.settings.SingleLanguageSettingsFragment;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFile;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFileActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFiles;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Getting a language file, with everything that can go wrong on the way. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LanguageFileScreenTest {
    private static final Uri FILE = Uri.parse("content://downloads/klawo.lang");

    private final Application mApp = RuntimeEnvironment.getApplication();
    private final DictionaryManager mWords = DictionaryManager.getInstance(mApp);
    private final byte[] mFrench = file("fr", 1);
    private final byte[] mBetter = file("fr", 2);
    private final byte[] mSpanish = file("es", 1);

    /** A tiny but complete model: three tables with nothing in them. */
    private static byte[] file(final String lang, final int number) {
        final ByteBuffer b = ByteBuffer.allocate(32 + 32 + 4 + 4 + 3);
        b.put("KLAWOLNG".getBytes(StandardCharsets.US_ASCII)).put((byte) 1);
        b.put(Arrays.copyOf(lang.getBytes(StandardCharsets.US_ASCII), 3)).putInt(number).putInt(43);
        b.position(32);
        b.put("SKL1".getBytes(StandardCharsets.US_ASCII)).putInt(1).putInt(1).putInt(1);
        return b.array();
    }

    private static String line(final String lang, final int number, final byte[] file) {
        try {
            final StringBuilder hex = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(file)) hex.append(String.format("%02x", x));
            return lang + " " + number + " " + file.length + " " + hex + " x\n";
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static void offer(final String list) throws Exception {
        LanguageFiles.setList(LanguageFile.readList(new ByteArrayInputStream(list.getBytes(StandardCharsets.UTF_8))));
    }

    @Before
    public void offerFrenchAndSpanish() throws Exception {
        offer(line("fr", 1, mFrench) + line("es", 1, mSpanish));
        mWords.loadBlocking("fr");
    }

    @After
    public void theRealListAgain() {
        LanguageFiles.setList(null);
    }

    @Test
    public void theWholeWay() throws Exception {
        assertTrue(LanguageFiles.canGet(mApp, "fr"));
        assertFalse(LanguageFiles.canGet(mApp, "de"));
        assertEquals("[en, pl, uk]", LanguageFiles.withContext(mApp).toString());
        assertNull(mWords.getContextIfLoaded("fr"));

        final LanguageFileActivity screen = open();
        final ShadowActivity shadow = Shadow.extract(screen);
        button(screen, "1. ").performClick();
        final Intent browser = shadow.getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, browser.getAction());
        assertTrue(browser.getDataString(), browser.getDataString()
                .startsWith("https://eugeniusz-gienek.github.io/klawo-keyboard/languages/#get=fr&number=1&ui=en"));

        // something else, a broken download, Spanish: each time there's a button that helps
        choose(screen, "not what you're looking for, but long enough".getBytes(StandardCharsets.UTF_8));
        waitFor(R.string.klawo_smart_not_one);
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, shadow.getNextStartedActivityForResult().intent.getAction());
        choose(screen, Arrays.copyOf(mFrench, 70));
        waitFor(R.string.klawo_smart_damaged);
        press(AlertDialog.BUTTON_POSITIVE);
        assertEquals(Intent.ACTION_VIEW, shadow.getNextStartedActivity().getAction());
        choose(screen, mBetter);
        waitFor(R.string.klawo_smart_newer);
        press(AlertDialog.BUTTON_NEGATIVE);
        choose(screen, mSpanish);
        waitFor(() -> mApp.getString(R.string.klawo_smart_other, "Spanish").equals(message()));
        press(AlertDialog.BUTTON_POSITIVE);
        shadow.getNextStartedActivityForResult();
        assertNull(LanguageFiles.installed(mApp, "es"));
        assertNull(LanguageFiles.installed(mApp, "fr"));

        choose(screen, mFrench);
        waitFor(() -> LanguageFiles.installed(mApp, "fr") != null && message() != null
                && message().startsWith("The downloaded file isn't needed"));
        waitFor(() -> mWords.getContextIfLoaded("fr") != null); // at once, without a restart
        assertEquals("[en, fr, pl, uk]", LanguageFiles.withContext(mApp).toString());
        assertFalse(LanguageFiles.canGet(mApp, "fr"));
        press(AlertDialog.BUTTON_NEGATIVE);

        // off for a while: the file stays, and nothing has to be downloaded again
        button(screen, mApp.getString(R.string.klawo_turn_off)).performClick();
        assertNull(mWords.getContextIfLoaded("fr"));
        assertEquals("[en, pl, uk]", LanguageFiles.withContext(mApp).toString());
        assertNotNull(LanguageFiles.installed(mApp, "fr"));
        assertFalse(LanguageFiles.canGet(mApp, "fr"));
        button(screen, mApp.getString(R.string.klawo_turn_on)).performClick();
        assertNotNull(mWords.getContextIfLoaded("fr"));

        // the same with the switch among the layouts
        SwitchPreference onOff = smart("fr");
        assertTrue(onOff.isChecked());
        assertTrue(onOff.getOnPreferenceChangeListener().onPreferenceChange(onOff, false));
        assertNull(mWords.getContextIfLoaded("fr"));
        assertFalse(smart("fr").isChecked());
        assertNull(smart("es")); // no file, no switch

        // taking French off the keyboard altogether doesn't touch the file either
        final RichInputMethodManager layouts = RichInputMethodManager.getInstance();
        final Subtype french = SubtypeLocaleUtils.getSubtypes("fr", mApp.getResources()).get(0);
        layouts.addSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mApp.getResources()).get(0));
        layouts.addSubtype(french);
        assertTrue(layouts.removeSubtype(french));
        assertNotNull(LanguageFiles.installed(mApp, "fr"));

        // Spanish on the French screen, on purpose
        final LanguageFileActivity spanish = Robolectric.buildActivity(LanguageFileActivity.class,
                LanguageFileActivity.intentFor(mApp, "es")).setup().get();
        assertNotNull(button(spanish, "2. "));

        // a better one comes out: the old one works until it's replaced
        offer(line("fr", 1, mFrench) + line("fr", 2, mBetter));
        assertTrue(LanguageFiles.canGet(mApp, "fr"));
        assertEquals(1, LanguageFiles.installed(mApp, "fr").number);
        final LanguageFileActivity again = open();
        choose(again, mBetter);
        waitFor(() -> LanguageFiles.installed(mApp, "fr").number == 2);
        assertTrue(LanguageFiles.isOn(mApp, "fr")); // you wouldn't get it to leave it off
        assertFalse(LanguageFiles.canGet(mApp, "fr"));
        press(AlertDialog.BUTTON_NEGATIVE);

        button(again, mApp.getString(R.string.klawo_smart_remove)).performClick();
        press(AlertDialog.BUTTON_POSITIVE);
        assertNull(LanguageFiles.installed(mApp, "fr"));
        waitFor(() -> mWords.getContextIfLoaded("fr") == null);
        assertTrue(LanguageFiles.canGet(mApp, "fr"));
    }

    /** The switch on a language's screen in the settings, or null if there's none. */
    private SwitchPreference smart(final String locale) {
        final Bundle args = new Bundle();
        args.putString(SingleLanguageSettingsFragment.LOCALE_BUNDLE_KEY, locale);
        final SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class,
                new Intent(mApp, SettingsActivity.class)
                        .putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT, SingleLanguageSettingsFragment.class.getName())
                        .putExtra(PreferenceActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS, args)).setup().get();
        for (Fragment f : settings.getFragmentManager().getFragments()) {
            if (!(f instanceof SingleLanguageSettingsFragment)) continue;
            final PreferenceScreen screen = ((SingleLanguageSettingsFragment) f).getPreferenceScreen();
            assertTrue(screen.getPreferenceCount() > 2);
            final Preference first = screen.getPreference(0);
            return mApp.getString(R.string.klawo_smart).contentEquals(first.getTitle()) ? (SwitchPreference) first : null;
        }
        throw new AssertionError("no settings for " + locale);
    }

    private LanguageFileActivity open() {
        return Robolectric.buildActivity(LanguageFileActivity.class,
                LanguageFileActivity.intentFor(mApp, "fr")).setup().get();
    }

    private void choose(final LanguageFileActivity screen, final byte[] file) {
        final ShadowContentResolver files = Shadow.extract(mApp.getContentResolver());
        files.registerInputStreamSupplier(FILE, () -> new ByteArrayInputStream(file));
        button(screen, "2. ").performClick();
        final ShadowActivity shadow = Shadow.extract(screen);
        shadow.receiveResult(shadow.getNextStartedActivityForResult().intent, Activity.RESULT_OK,
                new Intent().setData(FILE));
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

    private static Button button(final Activity screen, final String start) {
        final List<Button> all = new ArrayList<>();
        find(screen.getWindow().getDecorView(), all);
        for (Button b : all) if (b.getText().toString().startsWith(start)) return b;
        throw new AssertionError("no button " + start);
    }

    private static void find(final View v, final List<Button> found) {
        if (v instanceof Button) found.add((Button) v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) find(((ViewGroup) v).getChildAt(i), found);
        }
    }

    private void waitFor(final int message) throws InterruptedException {
        waitFor(() -> mApp.getString(message).equals(message()));
    }

    private static void waitFor(final Supplier<Boolean> done) throws InterruptedException {
        for (int i = 0; i < 400; i++) {
            ShadowLooper.idleMainLooper();
            if (done.get()) return;
            Thread.sleep(25);
        }
        throw new AssertionError("took too long, last message: " + message());
    }
}
