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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.content.res.Configuration;
import android.text.InputType;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.keyboard.KeyDetector;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardId;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardLayoutSet;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardTheme;
import rkr.simplekeyboard.inputmethod.keyboard.MoreKeysKeyboard;
import rkr.simplekeyboard.inputmethod.keyboard.SplitKeyboard;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** All layouts there are, in two halves: nothing is lost, nothing covers anything, and thumbs reach all of it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS-sw800dp-w1280dp-h800dp-land")
public class SplitKeyboardTest {
    private static final int HEIGHT = 540;
    private static final int[] ELEMENTS = {KeyboardId.ELEMENT_ALPHABET, KeyboardId.ELEMENT_ALPHABET_MANUAL_SHIFTED,
            KeyboardId.ELEMENT_SYMBOLS, KeyboardId.ELEMENT_SYMBOLS_SHIFTED};

    private final Application mApp = RuntimeEnvironment.getApplication();

    private Keyboard load(final Subtype subtype, final int element, final boolean numbers, final int width, final int half,
            final int inputType) {
        final KeyboardTheme theme = KeyboardTheme.getKeyboardTheme(mApp);
        final EditorInfo field = new EditorInfo();
        field.inputType = inputType;
        final KeyboardLayoutSet.Builder b = new KeyboardLayoutSet.Builder(new ContextThemeWrapper(mApp, theme.mStyleId), field);
        b.setKeyboardTheme(theme.mThemeId);
        b.setKeyboardGeometry(width, HEIGHT, 0);
        b.setSubtype(subtype);
        b.setLanguageSwitchKeyEnabled(true);
        b.setShowNumberRow(numbers);
        b.setShowSpecialChars(true);
        b.setSplit(half);
        return b.build().getKeyboard(element);
    }

    private static TreeMap<Integer, List<Key>> rows(final Keyboard k) {
        final TreeMap<Integer, List<Key>> rows = new TreeMap<>();
        for (Key key : k.getSortedKeys()) {
            if (!key.isSpacer()) rows.computeIfAbsent(key.getY(), y -> new ArrayList<>()).add(key);
        }
        return rows;
    }

    private static String labels(final Keyboard k) {
        final StringBuilder all = new StringBuilder();
        for (List<Key> row : rows(k).values()) {
            for (Key key : row) all.append(key.getCode()).append('/').append(key.getOutputText()).append(' ');
            all.append('\n');
        }
        return all.toString();
    }

    private void allLayouts(final int width, final int half) {
        RichInputMethodManager.init(mApp);
        int layouts = 0;
        for (String locale : SubtypeLocaleUtils.getSupportedLocales()) {
            for (Subtype subtype : SubtypeLocaleUtils.getSubtypes(locale, mApp.getResources())) {
                for (int element : ELEMENTS) {
                    for (boolean numbers : new boolean[] {false, true}) {
                        check(locale + " " + subtype.getKeyboardLayoutSet() + " " + element + " " + numbers,
                                load(subtype, element, numbers, width, 0, 1), load(subtype, element, numbers, width, half, 1), width, half);
                    }
                }
                layouts++;
            }
        }
        assertTrue("" + layouts, layouts > 60);
    }

    private static int shared(final Key left, final Key right) {
        return left.getX() + left.getWidth() + left.getRightPadding() - (right.getX() - right.getLeftPadding());
    }

    private void check(final String name, final Keyboard whole, final Keyboard split, final int width, final int half) {
        assertEquals(name, labels(whole), labels(split));
        assertEquals(whole.mShiftKeys.size(), split.mShiftKeys.size());
        for (Key shift : split.mShiftKeys) assertTrue(name, split.getSortedKeys().contains(shift));
        final KeyDetector detector = new KeyDetector();
        detector.setKeyboard(split, 0, 0);
        int widest = 0;
        final List<List<Key>> before = new ArrayList<>(rows(whole).values());
        int r = 0;
        for (List<Key> row : rows(split).values()) {
            final List<Key> was = before.get(r++);
            boolean space = false;
            Key last = null;
            for (Key key : row) {
                final String what = name + ": " + key;
                final int right = key.getX() + key.getWidth();
                if (key.getCode() == Constants.CODE_SPACE) {
                    space = true;
                    assertTrue(what, key.getX() < half && right > width - half);
                } else {
                    final boolean left = right <= half + 1;
                    assertTrue(what, left || key.getX() >= width - half - 1);
                    widest = Math.max(widest, left ? right : width - key.getX());
                }
                assertTrue(what, key.getX() >= 0 && right <= width && key.getWidth() > width / 60);
                if (last != null) {
                    assertTrue(what, last.getX() + last.getWidth() <= key.getX() + 1);
                    // some layouts come with a few pixels where two keys meet
                    final int i = row.indexOf(key);
                    final int shared = Math.max(0, shared(was.get(i - 1), was.get(i)));
                    assertTrue(what + " " + shared(last, key) + ">" + shared, shared(last, key) <= shared + 1);
                }
                // what you touch is what you get
                final int y = key.getY() + key.getHeight() / 2;
                assertSame(what, key, detector.detectHitKey(key.getX() + key.getWidth() / 2, y));
                last = key;
            }
            if (!space) assertNull(name, detector.detectHitKey(width / 2, row.get(0).getY() + row.get(0).getHeight() / 2));
        }
        // and it uses the room it has
        assertTrue(name + " " + widest, widest > half - 3);
    }

    @Test
    public void sideways() {
        allLayouts(1920, 495);
    }

    @Test
    @Config(qualifiers = "en-rUS-sw800dp-w800dp-h1280dp-port")
    public void upright() {
        allLayouts(1200, 495);
    }

    @Test
    @Config(qualifiers = "en-rUS-sw411dp-w914dp-h411dp-land")
    public void phoneSideways() {
        allLayouts(2400, 866);
    }

    private static String left(final Keyboard k, final int width) {
        final StringBuilder left = new StringBuilder();
        for (List<Key> row : rows(k).values()) {
            for (Key key : row) if (Character.isLetter(key.getCode()) && key.getX() < width / 2) left.appendCodePoint(key.getCode());
            left.append(' ');
        }
        return left.toString().trim();
    }

    /** Where hands part on a real keyboard. */
    @Test
    public void whichKeyGoesWhere() {
        RichInputMethodManager.init(mApp);
        final String[][] all = {{"en_US", "qwert asdfg zxcvb"}, {"pl", "qwert asdfg zxcvb"}, {"de", "qwert asdfg yxcvb"},
                {"fr", "azert qsdfg wxcvb"}, {"uk", "йцукен фівапр ячсми"}};
        for (String[] l : all) {
            final Subtype s = SubtypeLocaleUtils.getDefaultSubtype(l[0], mApp.getResources());
            assertEquals(l[1], left(load(s, KeyboardId.ELEMENT_ALPHABET, false, 1920, 495, 1), 1920));
        }
        // numbers have their big keys in the middle
        final Subtype s = SubtypeLocaleUtils.getDefaultSubtype("en_US", mApp.getResources());
        for (int type : new int[] {InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE}) {
            final Keyboard k = load(s, KeyboardId.ELEMENT_ALPHABET, false, 1920, 495, type);
            assertNotNull(k.getKey('5'));
            assertTrue(Math.abs(k.getKey('5').getX() + k.getKey('5').getWidth() / 2 - 960) < 200);
        }
    }

    private static int halfOf(final Keyboard k, final int code) {
        for (Key key : k.getSortedKeys()) if (key.getCode() == code) return key.getX() < 960 ? 1 : 2;
        return 0;
    }

    @Test
    public void numbersAreCutInTheMiddle() {
        RichInputMethodManager.init(mApp);
        for (String locale : new String[] {"en_US", "uk"}) {
            final Subtype s = SubtypeLocaleUtils.getDefaultSubtype(locale, mApp.getResources());
            for (Keyboard k : new Keyboard[] {load(s, KeyboardId.ELEMENT_SYMBOLS, false, 1920, 495, 1),
                    load(s, KeyboardId.ELEMENT_ALPHABET, true, 1920, 495, 1)}) {
                for (char c : "12345".toCharArray()) assertEquals(locale + c, 1, halfOf(k, c));
                for (char c : "67890".toCharArray()) assertEquals(locale + c, 2, halfOf(k, c));
            }
        }
    }

    /** What a long press shows: as narrow as the keys around it, and never beyond the edge. */
    @Test
    public void longPress() {
        RichInputMethodManager.init(mApp);
        final Subtype s = SubtypeLocaleUtils.getDefaultSubtype("fr", mApp.getResources());
        final Keyboard whole = load(s, KeyboardId.ELEMENT_ALPHABET, false, 1920, 0, 1);
        final Keyboard split = load(s, KeyboardId.ELEMENT_ALPHABET, false, 1920, 495, 1);
        for (char c : "aetiu".toCharArray()) {
            final Key key = split.getKey(c);
            if (key.getMoreKeys() == null) continue;
            final Keyboard more = more(split, key), before = more(whole, whole.getKey(c));
            assertEquals(before.getSortedKeys().size(), more.getSortedKeys().size());
            for (Key k : more.getSortedKeys()) {
                assertTrue(c + " " + k.getWidth() + "/" + split.mMostCommonKeyWidth, k.getWidth() <= split.mMostCommonKeyWidth + split.mHorizontalGap + 1);
            }
            assertTrue(c + "", more.getSortedKeys().get(0).getWidth() < before.getSortedKeys().get(0).getWidth());
        }
    }

    private Keyboard more(final Keyboard k, final Key key) {
        final ContextThemeWrapper c = new ContextThemeWrapper(mApp, KeyboardTheme.getKeyboardTheme(mApp).mStyleId);
        return new MoreKeysKeyboard.Builder(c, key, k, false, 0, 0, new Paint()).build();
    }

    private TypingTest.ConnectedIme mIme;
    private ViewGroup mBar;

    private void start() {
        final DictionaryManager words = DictionaryManager.getInstance(mApp);
        assertNotNull(words.loadBlocking("en"));
        mIme = Robolectric.buildService(TypingTest.ConnectedIme.class).create().get();
        mIme.mConnection = new BaseInputConnection(new View(mIme), true);
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        imm.addSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        imm.setCurrentSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        final View view = mIme.onCreateInputView();
        mIme.setInputView(view);
        mBar = view.findViewById(R.id.suggestion_strip);
        final EditorInfo field = new EditorInfo();
        field.packageName = "com.example.notes";
        field.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        mIme.mField = field;
        mIme.onStartInput(field, false);
        mIme.onStartInputView(field, false);
        ShadowLooper.idleMainLooper();
    }

    private View button(final int description) {
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && mIme.getString(description).contentEquals("" + v.getContentDescription())) return v;
        }
        return null;
    }

    private void type(final String s) {
        for (char c : s.toCharArray()) {
            mIme.onCodeInput(c, 0, 0, false);
            ShadowLooper.idleMainLooper();
        }
    }

    private List<String> bar() {
        final List<String> all = new ArrayList<>();
        for (int i = 0; i < mBar.getChildCount(); i++) {
            final View v = mBar.getChildAt(i);
            if (v instanceof TextView && v.getVisibility() == View.VISIBLE) all.add("" + ((TextView) v).getText());
        }
        return all;
    }

    private Keyboard keyboard() {
        return rkr.simplekeyboard.inputmethod.keyboard.KeyboardSwitcher.getInstance().getKeyboard();
    }

    @Test
    public void theButton() {
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mApp);
        prefs.edit().remove(Settings.PREF_SPLIT_SIDEWAYS).remove(Settings.PREF_SPLIT_UPRIGHT).commit();
        start();
        assertEquals(0, keyboard().mId.mSplit);
        final int t = keyboard().getKey('t').getX();
        type("teh");
        final List<String> words = bar();
        assertEquals("the", words.get(1));
        button(R.string.klawo_split).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(keyboard().mId.mSplit > 0);
        assertTrue(keyboard().getKey('t').getX() < t);
        assertTrue(prefs.getBoolean(Settings.PREF_SPLIT_SIDEWAYS, false));
        assertFalse(prefs.getBoolean(Settings.PREF_SPLIT_UPRIGHT, false));
        assertEquals(words, bar()); // the word is still there
        type(" and teh ");
        assertEquals("the and the ", mIme.mConnection.getTextBeforeCursor(99, 0).toString());
        // it's split again next time
        start();
        assertTrue(keyboard().mId.mSplit > 0);
        button(R.string.klawo_split).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(0, keyboard().mId.mSplit);
        assertEquals(t, keyboard().getKey('t').getX());
    }

    @Test
    @Config(qualifiers = "en-rUS-sw411dp-w411dp-h914dp-port")
    public void notOnAPhoneHeldUpright() {
        start();
        assertNull(button(R.string.klawo_split));
        assertEquals(0, keyboard().mId.mSplit);
    }

    @Test
    public void widths() {
        final Configuration config = new Configuration();
        config.screenWidthDp = 1280;
        config.orientation = Configuration.ORIENTATION_LANDSCAPE;
        assertTrue(SplitKeyboard.isPossible(config));
        assertEquals(Settings.PREF_SPLIT_SIDEWAYS, SplitKeyboard.preference(config));
        config.screenWidthDp = 411;
        config.orientation = Configuration.ORIENTATION_PORTRAIT;
        assertFalse(SplitKeyboard.isPossible(config));
        assertEquals(Settings.PREF_SPLIT_UPRIGHT, SplitKeyboard.preference(config));
    }
}
