package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.view.ContextThemeWrapper;
import android.view.inputmethod.EditorInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardId;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardLayoutSet;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardTheme;
import rkr.simplekeyboard.inputmethod.keyboard.internal.MoreKeySpec;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Both Ukrainian layouts, with and without the number row and the symbols, on phones and tablets. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class UkrainianLayoutTest {
    private static final String ALPHABET = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя";
    private static final int WIDTH = 1080;

    private final Application mApp = RuntimeEnvironment.getApplication();

    private Keyboard load(final Subtype subtype, final int element, final boolean numbers, final boolean symbols) {
        final KeyboardTheme theme = KeyboardTheme.getKeyboardTheme(mApp);
        final KeyboardLayoutSet.Builder b = new KeyboardLayoutSet.Builder(
                new ContextThemeWrapper(mApp, theme.mStyleId), new EditorInfo());
        b.setKeyboardTheme(theme.mThemeId);
        b.setKeyboardGeometry(WIDTH, 700, 0);
        b.setSubtype(subtype);
        b.setLanguageSwitchKeyEnabled(true);
        b.setShowNumberRow(numbers);
        b.setShowSpecialChars(symbols);
        return b.build().getKeyboard(element);
    }

    private static Set<String> keys(final Keyboard k, final boolean longPress) {
        final Set<String> all = new TreeSet<>();
        for (Key key : k.getSortedKeys()) {
            if (key.isSpacer()) continue;
            if (key.getCode() > 32) all.add(new String(Character.toChars(key.getCode())));
            if (!longPress || key.getMoreKeys() == null || key.getCode() == ',' || key.getCode() == '.') continue;
            for (MoreKeySpec m : key.getMoreKeys()) if (m.mCode > 32) all.add(new String(Character.toChars(m.mCode)));
        }
        return all;
    }

    private void check() {
        RichInputMethodManager.init(mApp);
        final List<Subtype> two = SubtypeLocaleUtils.getSubtypes("uk", mApp.getResources());
        assertEquals(2, two.size());
        final Subtype usual = two.get(0), full = two.get(1);
        assertEquals("east_slavic", usual.getKeyboardLayoutSet());
        assertEquals(usual, SubtypeLocaleUtils.getDefaultSubtype("uk", mApp.getResources()));
        assertFalse(usual.getLayoutDisplayName().equals(full.getLayoutDisplayName()));
        for (int options = 0; options < 4; options++) {
            final boolean numbers = (options & 1) != 0, symbols = (options & 2) != 0;
            final Keyboard k = load(full, KeyboardId.ELEMENT_ALPHABET, numbers, symbols);
            final Set<String> direct = keys(k, false);
            for (char c : (ALPHABET + "'").toCharArray()) assertTrue("" + c, direct.contains("" + c));
            assertNotNull(k.getKey(Constants.CODE_DELETE));
            assertNotNull(k.getKey(Constants.CODE_SHIFT));
            final Set<String> big = keys(load(full, KeyboardId.ELEMENT_ALPHABET_MANUAL_SHIFTED, numbers, symbols), false);
            for (char c : ALPHABET.toUpperCase().toCharArray()) assertTrue("" + c, big.contains("" + c));

            // nothing the usual layout has gets lost
            final Set<String> old = keys(load(usual, KeyboardId.ELEMENT_ALPHABET, numbers, symbols), true);
            for (char c : (ALPHABET + (numbers || !symbols ? "" : "'")).toCharArray()) assertTrue("" + c, old.contains("" + c));
            for (Set<String> all : java.util.Arrays.asList(old, keys(k, true))) { // and Ukrainian letters only
                for (String s : all) {
                    assertTrue(s, ALPHABET.contains(s)
                            || Character.UnicodeScript.of(s.codePointAt(0)) != Character.UnicodeScript.CYRILLIC);
                }
            }
            old.removeAll(keys(k, true));
            assertEquals("[]", old.toString());

            // and every key is on the screen, without covering another one
            Key last = null;
            for (Key key : k.getSortedKeys()) {
                assertTrue(key.toShortString(), key.getX() >= 0 && key.getX() + key.getWidth() <= WIDTH);
                if (last != null && last.getY() == key.getY()) {
                    assertTrue(last + " " + key, last.getX() + last.getWidth() <= key.getX() + 1);
                }
                if (Character.isLetter(key.getCode())) assertTrue(key.toShortString(), key.getWidth() > WIDTH * 0.06);
                last = key;
            }
        }
    }

    @Test
    public void phone() {
        check();
    }

    @Test
    @Config(qualifiers = "sw800dp-w800dp-h1280dp")
    public void tablet() {
        check();
    }
}
