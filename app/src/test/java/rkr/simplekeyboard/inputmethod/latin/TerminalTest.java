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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.widget.ImageView;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.suggest.Commands;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Types commands into a terminal that, like real ones, doesn't tell the keyboard what's on the screen. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class TerminalTest {
    private static final String SMOOTHIE = "io.github.eugeniusz_gienek.smoothiessh";
    private static final int TERMUX_TYPE = InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;

    private static final class Shell extends BaseInputConnection {
        final StringBuilder mScreen = new StringBuilder();

        Shell(final View v) {
            super(v, false);
        }

        @Override
        public boolean commitText(final CharSequence text, final int cursor) {
            for (char c : text.toString().toCharArray()) {
                if (c == 0x7f) deleteSurroundingText(1, 0);
                else mScreen.append(c);
            }
            return true;
        }

        @Override
        public boolean deleteSurroundingText(final int before, final int after) {
            mScreen.setLength(Math.max(0, mScreen.length() - before));
            return true;
        }

        @Override
        public boolean performEditorAction(final int action) {
            mScreen.append('\n');
            return true;
        }

        @Override
        public boolean sendKeyEvent(final KeyEvent e) {
            // like in real ones: key presses take the long way, and arrive when everything else is done
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == KeyEvent.KEYCODE_DEL) {
                new Handler(Looper.getMainLooper()).post(() -> deleteSurroundingText(1, 0));
            }
            return true;
        }
    }

    private final SharedPreferences mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication());
    private final DictionaryManager mWords = DictionaryManager.getInstance(RuntimeEnvironment.getApplication());
    private TypingTest.ConnectedIme mIme;
    private Shell mShell;
    private BaseInputConnection mText;
    private ViewGroup mBar;

    @Before
    public void start() {
        assertNotNull(mWords.loadBlocking("en"));
        mPrefs.edit().putBoolean(Settings.PREF_PRIVATE, false).putBoolean(Settings.PREF_COMMANDS_IN_TEXT, false)
                .putString(Settings.PREF_COMMANDS, Commands.LINUX).remove(Settings.PREF_TERMINAL_APPS).commit();
        mWords.forgetWordCounts();
        mIme = Robolectric.buildService(TypingTest.ConnectedIme.class).create().get();
        mShell = new Shell(new View(mIme));
        mText = new TextField(new View(mIme));
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        imm.addSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        imm.setCurrentSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        final View view = mIme.onCreateInputView();
        mIme.setInputView(view);
        mBar = view.findViewById(R.id.suggestion_strip);
    }

    /** A real text field: knows where its cursor is, and what's in it. */
    private static final class TextField extends BaseInputConnection {
        TextField(final View v) {
            super(v, true);
        }

        @Override
        public ExtractedText getExtractedText(final ExtractedTextRequest request, final int flags) {
            final ExtractedText all = new ExtractedText();
            all.text = getEditable().toString();
            return all;
        }
    }

    private void open(final String app, final int inputType) {
        open(app, inputType, (inputType & InputType.TYPE_MASK_CLASS) == 0 ? mShell : mText);
    }

    private void open(final String app, final int inputType, final BaseInputConnection connection) {
        final EditorInfo field = new EditorInfo();
        if (connection == mText) field.initialSelStart = field.initialSelEnd = mText.getEditable().length();
        field.packageName = app;
        field.inputType = inputType;
        mIme.mField = field;
        mIme.mConnection = connection;
        mIme.onFinishInputView(true);
        mIme.onStartInput(field, false);
        mIme.onStartInputView(field, false);
        idle();
        // the list is read in the background
        for (int i = 0; i < 200 && mWords.getCommands() == null; i++) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                return;
            }
            idle();
        }
    }

    private static void idle() {
        ShadowLooper.idleMainLooper();
    }

    private void type(final String s) {
        for (char c : s.toCharArray()) {
            mIme.onCodeInput(c, 0, 0, false);
            idle();
        }
    }

    /** What's on the bar, from left to right. */
    private List<String> bar() {
        final List<String> all = new ArrayList<>();
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE && ((TextView) v).getText().length() > 0) {
                all.add(((TextView) v).getText().toString());
            }
        }
        return all;
    }

    private void tap(final String label) {
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof TextView && label.contentEquals(((TextView) v).getText())) {
                v.performClick();
                idle();
                return;
            }
        }
        throw new AssertionError(label + " isn't on the bar: " + bar());
    }

    private ImageView button(final int description) {
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof ImageView && v.getVisibility() == View.VISIBLE
                    && mIme.getString(description).contentEquals(v.getContentDescription())) return (ImageView) v;
        }
        return null;
    }

    private int count(final String command) {
        return mWords.getWordCounts(DictionaryManager.COMMANDS).count(command);
    }

    @Test
    public void inSmoothieSsh() {
        open(SMOOTHIE, TERMUX_TYPE | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        assertEquals(View.VISIBLE, mBar.getVisibility());
        assertTrue(bar().isEmpty());
        type("sys");
        assertEquals("systemctl", bar().get(1)); // the best one in the middle
        tap("systemctl");
        assertEquals("systemctl ", mShell.mScreen.toString());
        assertEquals(Arrays.asList("restart", "status", "start"), bar());
        type("re");
        tap("restart");
        type("nginx\n");
        assertEquals("systemctl restart nginx\n", mShell.mScreen.toString());
        assertEquals(1, count("systemctl restart"));
        assertEquals(0, count("nginx"));
        type("gti stat"); // nothing happens by itself, ever
        type("\ndd \n");
        assertTrue(mShell.mScreen.toString(), mShell.mScreen.toString().endsWith("\ngti stat\ndd \n"));
        type("sytemctl");
        tap("systemctl");
        assertTrue(mShell.mScreen.toString(), mShell.mScreen.toString().endsWith("\nsystemctl "));
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        type(" st");
        assertEquals("start", bar().get(0));
    }

    /** They say it's a visible password, or any text. It's a terminal all the same. */
    @Test
    public void inDisguise() {
        final int password = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        for (int type : new int[] {password | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, password, InputType.TYPE_CLASS_TEXT,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS}) {
            mShell.mScreen.setLength(0);
            open("com.sonelli.juicessh", type, mShell);
            type("sys");
            assertEquals("systemctl", bar().get(1));
            tap("systemctl");
            type("re");
            tap("restart");
            type("nginx\n");
            assertEquals("systemctl restart nginx\n", mShell.mScreen.toString());
        }
        // the password of a server, shown while you enter it, and its name
        open("com.sonelli.juicessh", password);
        assertEquals(View.GONE, mBar.getVisibility());
        open("com.sonelli.juicessh", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, mShell);
        assertEquals(View.GONE, mBar.getVisibility());
        open("com.sonelli.juicessh", InputType.TYPE_CLASS_TEXT);
        assertNull(button(R.string.klawo_commands));
    }

    /** What's typed there could be anything: it's not shown on the bar, and not counted. */
    @Test
    public void passwords() {
        open("com.termux", TERMUX_TYPE);
        type("sudo ls\n");
        final List<String> message = Arrays.asList(mIme.getString(R.string.klawo_commands_password));
        assertEquals(message, bar());
        type("docker");
        assertEquals(message, bar());
        type("\n");
        assertTrue(bar().isEmpty());
        assertEquals(0, count("docker"));
        type("doc");
        assertEquals("docker", bar().get(1));
        type("\nhunter2\n");
        assertEquals(2, mWords.getWordCounts(DictionaryManager.COMMANDS).size()); // sudo and ls
        // private mode: nothing at all
        button(R.string.klawo_private_mode).performClick();
        type("htop\n");
        assertEquals(0, count("htop"));
        button(R.string.klawo_private_mode).performClick();
    }

    @Test
    public void theButton() {
        open("com.termux", 0);
        type("sys");
        button(R.string.klawo_commands).performClick();
        idle();
        assertEquals(Arrays.asList(mIme.getString(R.string.klawo_commands_off)), bar());
        type("t");
        assertTrue(bar().isEmpty());
        button(R.string.klawo_commands).performClick();
        idle();
        assertEquals(Arrays.asList(mIme.getString(R.string.klawo_commands_on, "Linux")), bar());
        type("e");
        assertEquals("systemctl", bar().get(1));
        // the other fields of a terminal app are ordinary ones
        open("com.termux", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        assertNull(button(R.string.klawo_commands));
        // and off is off
        mPrefs.edit().putString(Settings.PREF_COMMANDS, Settings.COMMANDS_OFF).commit();
        open("com.termux", 0);
        assertEquals(View.GONE, mBar.getVisibility());
        // a game isn't a terminal
        mPrefs.edit().putString(Settings.PREF_COMMANDS, Commands.LINUX).commit();
        open("com.example.game", 0);
        assertEquals(View.GONE, mBar.getVisibility());
    }

    @Test
    public void inOtherApps() {
        final int chat = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        open("com.example.chat", chat);
        assertNull(button(R.string.klawo_commands));
        type("copy it with cp or wget ");
        assertEquals("copy it with up or get ", mText.getEditable().toString());

        mPrefs.edit().putBoolean(Settings.PREF_COMMANDS_IN_TEXT, true).commit();
        mText.getEditable().clear();
        open("com.example.chat", chat);
        type("copy it with cp or wget adn teh ");
        assertEquals("copy it with cp or wget and the ", mText.getEditable().toString()); // the rest works as always
        button(R.string.klawo_commands).performClick();
        idle();
        type("systemc");
        tap("systemctl");
        type("re");
        tap("restart");
        type(".");
        assertEquals("copy it with cp or wget and the systemctl restart.", mText.getEditable().toString());
        button(R.string.klawo_commands).performClick();
        idle();
        type(" adn ");
        assertTrue(mText.getEditable().toString().endsWith("restart. and "));

        // a terminal nobody knows: there's the button, and next time it's remembered
        open("com.example.terminal", 0);
        assertTrue(bar().isEmpty());
        type("sys");
        assertTrue(bar().isEmpty());
        button(R.string.klawo_commands).performClick();
        idle();
        type("t");
        assertEquals("systemctl", bar().get(1));
        assertEquals(new HashSet<>(Arrays.asList("com.example.terminal")), mPrefs.getStringSet(Settings.PREF_TERMINAL_APPS, null));
        open("com.example.chat", chat);
        open("com.example.terminal", 0);
        type("sys");
        assertEquals("systemctl", bar().get(1));
        // passwords, addresses: no button, no bar
        open("com.example.chat", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        assertEquals(View.GONE, mBar.getVisibility());
        open("com.example.chat", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        assertEquals(View.GONE, mBar.getVisibility());
        open("com.example.chat", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        assertEquals(View.GONE, mBar.getVisibility());
    }
}
