package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.atomic.AtomicBoolean;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Science words while typing: on the bar, in their colour, and in names like 2,4,6-trinitrotoluene. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class ScienceTypingTest {

    private TypingTest.ConnectedIme mIme;
    private BaseInputConnection mText;
    private ViewGroup mBar;

    @Before
    public void start() {
        for (String lang : new String[] {"en", "pl", "uk"}) {
            final DictionaryManager dm = DictionaryManager.getInstance(RuntimeEnvironment.getApplication());
            assertNotNull(dm.loadBlocking(lang));
            assertNotNull(dm.getContextIfLoaded(lang));
        }
        detection("off");
        science(true);
        PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putBoolean(Settings.PREF_PRIVATE, false).putString(Settings.PREF_YOU, Settings.YOU_UNSAID).commit();
        DictionaryManager.getInstance(RuntimeEnvironment.getApplication()).forgetWordCounts();
        mIme = Robolectric.buildService(TypingTest.ConnectedIme.class).create().get();
        mText = new BaseInputConnection(new View(mIme), true);
        mIme.mConnection = mText;
        switchTo("en_US");
        final View view = mIme.onCreateInputView();
        mIme.setInputView(view);
        mBar = view.findViewById(R.id.suggestion_strip);
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    }

    private void open(final int inputType) {
        open(inputType, 0);
    }

    private void open(final int inputType, final int imeOptions) {
        final EditorInfo ei = new EditorInfo();
        ei.inputType = inputType;
        ei.imeOptions = imeOptions;
        ei.initialSelStart = 0;
        ei.initialSelEnd = 0;
        mIme.mField = ei;
        mIme.onStartInput(ei, false);
        mIme.onStartInputView(ei, false);
        ShadowLooper.idleMainLooper();
    }

    private void type(final String s) {
        for (char c : s.toCharArray()) {
            mIme.onCodeInput(c, 0, 0, false);
            ShadowLooper.idleMainLooper();
        }
    }

    /** The app takes the message and empties the field, like every messenger does. */
    private void send() {
        final int n = text().length();
        mText.getEditable().clear();
        mIme.onUpdateSelection(n, n, 0, 0, -1, -1);
        // the keyboard re-reads the text in the background
        for (int i = 0; i < 100 && !mIme.textBeforeCursor().isEmpty(); i++) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                return;
            }
            ShadowLooper.idleMainLooper();
        }
        mIme.mSuggestions.update();
    }

    /** Like the globe key: all three languages are enabled, this one becomes the active one. */
    private void switchTo(final String locale) {
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        for (String l : new String[] {"en_US", "pl", "uk"}) {
            imm.addSubtype(SubtypeLocaleUtils.getSubtypes(l, mIme.getResources()).get(0));
        }
        imm.setCurrentSubtype(SubtypeLocaleUtils.getSubtypes(locale, mIme.getResources()).get(0));
        ShadowLooper.idleMainLooper();
        assertEquals(locale, imm.getCurrentSubtype().getLocale());
    }

    private static void science(final boolean on) {
        PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putBoolean(Settings.PREF_SCIENCE, on).commit();
        final DictionaryManager dm = DictionaryManager.getInstance(RuntimeEnvironment.getApplication());
        final AtomicBoolean done = new AtomicBoolean(false);
        dm.setScience(on, () -> done.set(true));
        for (int i = 0; i < 300 && dm.getIfLoaded("en").isKnown("dichloromethane") != on; i++) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                return;
            }
        }
        assertEquals(on, dm.getIfLoaded("en").isKnown("dichloromethane"));
    }

    private static void detection(final String mode) {
        PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putString(Settings.PREF_LANGUAGE_DETECTION, mode).commit();
    }

    private String text() {
        return mText.getEditable().toString();
    }

    private TextView slot(final String label) {
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE
                    && label.contentEquals(((TextView) v).getText())) return (TextView) v;
        }
        return null;
    }

    private int visibleWords() {
        int n = 0;
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE && ((TextView) v).getText().length() > 0) n++;
        }
        return n;
    }

    @Test
    public void inAnotherColour() {
        type("The enthalpy of polym");
        assertNotNull(slot("polym"));
        final TextView word = slot("polymer");
        assertNotNull(word);
        assertNotEquals(slot("polym").getCurrentTextColor(), word.getCurrentTextColor());
        word.performClick();
        assertEquals("The enthalpy of polymer ", text());
        type("hou");
        assertEquals(slot("hou").getCurrentTextColor(), slot("house").getCurrentTextColor());
        assertEquals(3, visibleWords());
    }

    @Test
    public void rightAndCorrected() {
        type("dichloromethane and stochiometry ");
        assertEquals("dichloromethane and stoichiometry ", text());
        send();
        type("teh eigenvalue ");
        assertEquals("the eigenvalue ", text());
    }

    /** 2,4,6- isn't an address: what follows is completed, but never corrected. */
    @Test
    public void numbersInNames() {
        type("2,4,6-trinitrotol");
        assertNotNull(slot("trinitrotoluene"));
        slot("trinitrotoluene").performClick();
        // this field doesn't get the numbers, they are sent as keys
        assertTrue(text(), text().endsWith("-trinitrotoluene "));
        send();
        type("2-methylfoobarane ");
        assertTrue(text(), text().endsWith("-methylfoobarane "));
        send();
        type("well-teh ");
        assertEquals("well-teh ", text());
    }

    @Test
    public void off() {
        science(false);
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type("The enthalpy of 2-methylprop");
        assertNull(slot("2-methylprop"));
        assertEquals(0, visibleWords());
    }

    /** A wide screen has room for five words. */
    @Test
    @Config(sdk = 35, qualifiers = "en-rUS-sw800dp-w1280dp-h800dp-land")
    public void moreOnATablet() {
        type("The enthalpy of chrom");
        assertEquals(5, visibleWords());
        final int n = visibleWords();
        type(" ");
        assertTrue(visibleWords() < n);
        science(false);
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        send();
        type("chrom");
        assertEquals(3, visibleWords());
    }
}
