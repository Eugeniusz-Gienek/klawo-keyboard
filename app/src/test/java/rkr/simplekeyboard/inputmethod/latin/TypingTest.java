package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFiles;
import rkr.simplekeyboard.inputmethod.latin.suggest.Languages;
import rkr.simplekeyboard.inputmethod.latin.suggest.Suggester;
import rkr.simplekeyboard.inputmethod.latin.suggest.SuggestionStripView;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Types real sentences on the keyboard in a simulated Android and looks at the bar and the text. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class TypingTest {

    /** The keyboard, connected to a plain text buffer instead of an app. */
    public static class ConnectedIme extends LatinIME {
        InputConnection mConnection;

        @Override
        public boolean isInputViewShown() {
            return true;
        }

        String textBeforeCursor() {
            return mInputLogic.mConnection.getTextBeforeCursor();
        }

        EditorInfo mField;

        @Override
        public InputConnection getCurrentInputConnection() {
            return mConnection;
        }

        @Override
        public EditorInfo getCurrentInputEditorInfo() {
            return mField;
        }
    }

    private ConnectedIme mIme;
    private BaseInputConnection mText;
    private ViewGroup mBar;

    @Before
    public void start() {
        for (String lang : new String[] {"en", "pl", "uk"}) {
            final DictionaryManager dm = DictionaryManager.getInstance(RuntimeEnvironment.getApplication());
            assertNotNull(dm.loadBlocking(lang));
            assertNotNull(dm.getContextIfLoaded(lang));
        }
        detection("ask");
        PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putBoolean(Settings.PREF_PRIVATE, false).putString(Settings.PREF_YOU, Settings.YOU_UNSAID).commit();
        DictionaryManager.getInstance(RuntimeEnvironment.getApplication()).forgetWordCounts();
        mIme = Robolectric.buildService(ConnectedIme.class).create().get();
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

    private static void detection(final String mode) {
        PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication()).edit()
                .putString(Settings.PREF_LANGUAGE_DETECTION, mode).commit();
    }

    private static int count(final String lang, final String word) {
        return DictionaryManager.getInstance(RuntimeEnvironment.getApplication()).getWordCounts(lang).count(word);
    }

    private static String layout() {
        return RichInputMethodManager.getInstance().getCurrentSubtype().getLocale();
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

    /** Turned off for one language: no hints there, the simple autocorrect still works, the others keep theirs. */
    @Test
    public void smarterSuggestionsOff() {
        // a new one: the shared one may still have the settings of another test's app
        ReflectionHelpers.setStaticField(DictionaryManager.class, "sInstance", null);
        start();
        LanguageFiles.setOn(mIme, "en", false);
        type("this is the end if the ");
        assertNull(slot("if → of"));
        send();
        type("teh ");
        assertEquals("the ", text());
        send();
        assertNotNull(DictionaryManager.getInstance(mIme).getContextIfLoaded("pl"));
        LanguageFiles.setOn(mIme, "en", true);
        type("this is the end if the ");
        assertNotNull(slot("if → of"));
    }

    @Test
    public void hintFixesTheWord() {
        assertEquals(View.VISIBLE, mBar.getVisibility());
        type("this is the end if the ");
        assertEquals("this is the end if the ", text()); // nothing changes by itself
        assertNotNull(slot("✓ if"));
        slot("if → of").performClick();
        assertEquals("this is the end of the ", text());
        assertNull(slot("if → of"));
    }

    @Test
    public void hintStaysWhileTypingOn() {
        type("this is the end if the best thi");
        assertNotNull(slot("if → of"));
        slot("if → of").performClick();
        assertEquals("this is the end of the best thi", text());
        type("ngs ");
        assertEquals("this is the end of the best things ", text());
    }

    @Test
    public void hintGoesAway() {
        type("this is the end if the best things we can do for them ");
        assertNull(slot("if → of"));
    }

    @Test
    public void hintCanBeDismissed() {
        type("this is the end if the ");
        slot("✓ if").performClick();
        assertNull(slot("if → of"));
        type("best ");
        assertNull(slot("if → of"));
        assertEquals("this is the end if the best ", text());
    }

    /** Once the next word shows what was meant: "that us the" → "that is the", and ↩ on the bar brings it back. */
    @Test
    public void secondLook() {
        type("but which click if that us the ");
        assertEquals("but which click if that is the ", text());
        slot("↩ us").performClick();
        assertEquals("but which click if that us the ", text());
        type("key ");
        assertEquals("but which click if that us the key ", text()); // you wanted it like that
        send();
        type("This is one if the best ");
        assertEquals("This is one of the best ", text());
        send();
        type("They gave us the key ");
        assertEquals("They gave us the key ", text());
        send();
        type("Show thm that ");
        assertEquals("Show them that ", text());
    }

    /** The offer to take a change back goes with the sentence, but not before there was time to see it. */
    @Test
    public void theWayBackEndsWithTheSentence() {
        type("but which click if that us the ");
        assertNotNull(slot("↩ us"));
        later(5);
        assertNotNull(slot("↩ us")); // the sentence isn't over yet
        type("key");
        assertNotNull(slot("↩ us"));
        type(".");
        assertNull(slot("↩ us"));
        type(" ");
        assertNull(slot("↩ us"));
        assertEquals("but which click if that is the key. ", text());
        send();
        // over right away: a moment to see it, then it goes by itself
        type("but which click if that us the end. ");
        assertNotNull(slot("↩ us"));
        later(5);
        assertNull(slot("↩ us"));
        send();
        // a smile will do, too
        type("but which click if that us the ");
        later(5);
        type("key :)");
        assertNull(slot("↩ us"));
        send();
        // in time it still works
        type("but which click if that us the end.");
        slot("↩ us").performClick();
        assertEquals("but which click if that us the end.", text());
        later(5);
        assertNull(slot("↩ us"));
    }

    private static void later(final int seconds) {
        ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS);
    }

    /** Private mode: everything works, nothing is learned, until it's switched off again. */
    @Test
    public void privateMode() {
        final View button = mBar.getChildAt(0);
        button.performClick();
        assertTrue(PreferenceManagerCompat.getDeviceSharedPreferences(mIme).getBoolean(Settings.PREF_PRIVATE, false));
        type("one of teh bananas, bananas everywhere ");
        assertEquals("one of the bananas, bananas everywhere ", text());
        send();
        assertEquals(0, count("en", "bananas"));
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); // it stays on
        type("bananas, bananas everywhere ");
        send();
        assertEquals(0, count("en", "bananas"));
        button.performClick();
        type("bananas, bananas everywhere ");
        send();
        assertEquals(2, count("en", "bananas"));
    }

    /** я зробив: from what you write about yourself it learns who you are, on the phone, and only that. */
    @Test
    public void learnsWhoYouAre() {
        switchTo("uk");
        type("я зробив це. я прийшов додому. я вже купив хліб. він зробила. ");
        send();
        assertEquals(3, count("uk", Suggester.COUNTED_HE));
        assertEquals(0, count("uk", Suggester.COUNTED_SHE));
    }

    @Test
    public void autocorrectAndUndo() {
        type("one of teh ");
        assertEquals("one of the ", text());
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("one of teh ", text());
        type("my iPhone ");
        assertEquals("one of teh my iPhone ", text());
    }

    /** Picks the word on the bar, which adds a space, and types on. */
    private String after(final String word, final String more) {
        send();
        type(word);
        slot(word).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(word + " ", text());
        type(more);
        return text();
    }

    /** The space after a picked word gives way to a full stop or a colon, but not to a smile. */
    @Test
    public void smiles() {
        for (String face : new String[] {":)", ";)", ":(", ":-)", ";-)", ":D", ":P", ":p", ":/", ":*", ":'(", ":))", ":O", ":|"}) {
            assertEquals("nice " + face + " ", after("nice", face + " "));
        }
        assertEquals("nice: a, b", after("nice", ": a, b"));
        assertEquals("nice; and", after("nice", "; and"));
        assertEquals("nice. ", after("nice", ". "));
        assertEquals("nice) ", after("nice", ") "));
        assertEquals("nice:d", after("nice", ":d"));
        assertEquals("https://x", after("https", "://x"));
        // you typed no space, so there's none
        send();
        type("nice:) ");
        assertEquals("nice:) ", text());
        // the colon was deleted, or came back later
        send();
        type("nice");
        slot("nice").performClick();
        ShadowLooper.idleMainLooper();
        type(":");
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        type(")");
        assertEquals("nice)", text());
    }

    /** A closing bracket belongs to the last word, whoever typed the space. A smile without one doesn't. */
    @Test
    public void brackets() {
        type("hello (my friend ) ");
        assertEquals("hello (my friend) ", text());
        send();
        type("a [b c ] d {e f } (one (two ) three ) ");
        assertEquals("a [b c] d {e f} (one (two) three) ", text());
        send();
        type("(it was nice :) ) ");
        assertEquals("(it was nice :) ) ", text());
        send();
        type("(it was nice :) really ) ");
        assertEquals("(it was nice :) really) ", text());
        for (String smile : new String[] {"thanks ) ", "thanks :( ) ", "(no) thanks ) ", "( ) "}) {
            send();
            type(smile);
            assertEquals(smile, text());
        }
        // from the bar, with a space typed by habit
        assertEquals("nice day", after("nice", " day"));
        assertEquals("nice  day", after("nice", "  day"));
        assertEquals("nice :) ", after("nice", " :) "));
        assertEquals("nice) ", after("nice", ") "));
    }

    /** я is every 20th word, and ч is right next to it. */
    @Test
    public void lonelyLetters() {
        switchTo("uk");
        type("Ч думаю, ч хочу кави ф чаю ");
        assertEquals("Я думаю, я хочу кави і чаю ", text());
        for (String stays : new String[] {"дивись ч. 2 ", "5 ч роботи ", "о 20 ч ", "пункт ч) ", "це ч-подібне "}) {
            send();
            type(stays);
            // digits are sent as key presses, and there's no app here that would write them down
            assertEquals(stays.replaceAll("[0-9]", ""), text());
        }
        send();
        type("буква ч ");
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("буква ч ", text());
        type("ч ");
        assertEquals("буква ч ч ", text());
    }

    @Test
    public void apostropheNextToTheKey() {
        switchTo("uk");
        type("Навіть українською працю' жо ранку ");
        assertEquals("Навіть українською працює до ранку ", text());
        send();
        type("слово 'працю' тут ");
        assertEquals("слово 'працю' тут ", text());
        send();
        type("він сказав 'люблю працю' і пішов ");
        assertEquals("він сказав 'люблю працю' і пішов ", text());
    }

    /** No word ends with a dash. */
    @Test
    public void dashes() {
        type("nice- but well-known - and e-mail ");
        assertEquals("nice - but well-known - and e-mail ", text());
        assertEquals("nice - but ", after("nice", "- but "));
        for (String stays : new String[] {"- nice ", "5- nice ", "nice-- ", "ls -la ", "xqzt- ", "nice-", "A- "}) {
            send();
            type(stays);
            // digits are sent as key presses, and there's no app here that would write them down
            assertEquals(stays.replaceAll("[0-9]", ""), text());
        }
        send();
        type("high- ");
        assertEquals("high - ", text());
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("high- ", text());
        for (int i = 0; i < mBar.getChildCount(); i++) { // and it's nothing for the dictionary
            if (!(mBar.getChildAt(i) instanceof TextView)) continue;
            assertFalse(String.valueOf(((TextView) mBar.getChildAt(i)).getText()).contains("+"));
        }
        type("and low-end ");
        assertEquals("high- and low-end ", text());
        switchTo("uk");
        send();
        type("добре- але будь-який ");
        assertEquals("добре - але будь-який ", text());
    }

    @Test
    public void lostApostrophe() {
        type("Id say so ");
        assertEquals("I'd say so ", text());
        send();
        type("my id is ");
        assertEquals("my id is ", text());
        send();
        type("Id ");
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        type("number ");
        assertEquals("Id number ", text());
    }

    @Test
    public void postscript() {
        type("Bye! P.s. c'mon ");
        assertEquals("Bye! P.S. c'mon ", text());
        send();
        type("P.s: hi");
        assertEquals("P.S: hi", text());
        for (String ps : new String[] {"Ps also ", "nice :) Ps also ", "Bye. Ps, also ", "Ps. also ", "Ps: also "}) {
            send();
            type(ps);
            assertEquals(ps.replace("Ps.", "P.S.").replace("Ps", "P.S."), text());
        }
        for (String stays : new String[] {"run ps aux ", "my PS is ", "Pss come here "}) {
            send();
            type(stays);
            assertEquals(stays, text());
        }
        send();
        type("p.s. all small on purpose");
        assertEquals("p.s. all small on purpose", text());
        send();
        type("MP.s. ");
        assertEquals("MP.s. ", text());
        // backspace brings yours back, and it stays
        send();
        type("P.s.");
        assertEquals("P.S.", text());
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("P.s.", text());
        type(" P.s. ");
        assertEquals("P.s. P.s. ", text());
    }

    @Test
    public void fullStops() {
        type("fruit, eg ");
        assertEquals("fruit, e.g. ", text());
        type("apples, ie, eg. pears");
        assertEquals("fruit, e.g. apples, i.e., e.g. pears", text());
        // backspace right after it brings yours back, and then it stays
        send();
        type("some eg ");
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("some eg ", text());
        type("eg ");
        assertEquals("some eg eg ", text());
        send();
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); // in another field it's corrected again
        type("some eg.");
        assertEquals("some e.g.", text());
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("some eg.", text());
        send();
        type("some e.g. pears");
        assertEquals("some e.g. pears", text());
    }

    /** Laughing out loud, as long as you like: not corrected, and not a word for the dictionary either. */
    @Test
    public void stretchedWords() {
        switchTo("uk");
        type("Ахахахаха ");
        assertEquals("Ахахахаха ", text());
        for (int i = 0; i < mBar.getChildCount(); i++) {
            if (!(mBar.getChildAt(i) instanceof TextView)) continue;
            assertFalse(String.valueOf(((TextView) mBar.getChildAt(i)).getText()).contains("+"));
        }
        type("ніііі, ооооо ааа ");
        assertEquals("Ахахахаха ніііі, ооооо ааа ", text());
        type("хаха");
        slot("хахахаха").performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("Ахахахаха ніііі, ооооо ааа хахахаха ", text());
        // the way back to the plain word is one tap
        type("таааак");
        slot("так").performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("Ахахахаха ніііі, ооооо ааа хахахаха так ", text());
    }

    @Test
    public void lostSpaces() {
        type("see younthere tomorrow, thanksfor ");
        assertEquals("see you there tomorrow, thanks for ", text());
        mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        assertEquals("see you there tomorrow, thanksfor ", text());
        type("teh ");
        assertEquals("see you there tomorrow, thanksfor the ", text());
        switchTo("pl");
        type("wczorajbylem w domu ");
        assertEquals("see you there tomorrow, thanksfor the wczoraj byłem w domu ", text());
    }

    @Test
    public void lostSpaceFromTheBar() {
        type("so whatdo");
        assertNotNull(slot("whatdo"));
        slot("what do").performClick();
        assertEquals("so what do ", text());
        type("you think ");
        send();
        assertEquals(1, count("en", "so"));
        assertEquals(1, count("en", "what"));
        assertEquals(1, count("en", "do"));
    }

    /** "today" on the Polish layout is English, not "to daj". */
    @Test
    public void foreignWordsAreNotTornApart() {
        switchTo("pl");
        type("hi are you there today ");
        assertEquals("hi are you there today ", text());
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // with real fonts, to measure the text
    public void longPairsFitOnTheBar() {
        final SuggestionStripView bar = (SuggestionStripView) mBar;
        bar.layout(0, 0, 360, 48);
        bar.showSuggestions("so", Arrays.asList("do"), Collections.<String>emptySet(), null, null);
        final float normal = slot("do").getTextSize();
        bar.showSuggestions("najpierwpowinnismy", Arrays.asList("najpierw powinniśmy"), Collections.<String>emptySet(), "najpierw powinniśmy", null);
        assertTrue(slot("najpierw powinniśmy").getTextSize() < normal);
        bar.showSuggestions("so", Arrays.asList("do"), Collections.<String>emptySet(), null, null);
        assertEquals(normal, slot("do").getTextSize(), 0f);
    }

    @Test
    public void ukrainian() {
        switchTo("uk");
        type("ми поговоримо під пас вечері ");
        assertEquals("ми поговоримо під час вечері ", text()); // as soon as вечері shows it
        slot("↩ пас").performClick();
        assertEquals("ми поговоримо під пас вечері ", text());
        assertNull(slot("пас → час")); // no means no
        mText.getEditable().clear();
        type("ми поговоримо під час вечері ");
        type("я дякцю ");
        assertEquals("ми поговоримо під час вечері я дякую ", text());
    }

    @Test
    public void ukrainianWithAllTheKeys() {
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        final Subtype full = SubtypeLocaleUtils.getSubtype("uk", SubtypeLocaleUtils.LAYOUT_UKRAINIAN_FULL,
                mIme.getResources());
        switchTo("uk");
        imm.addSubtype(full);
        imm.setCurrentSubtype(full);
        ShadowLooper.idleMainLooper();
        assertEquals(full, imm.getCurrentSubtype());
        type("її сім'я має ґанок, 'їжак' каже добрийтвечір ");
        assertEquals("її сім'я має ґанок, 'їжак' каже добрий вечір ", text());
        // switching languages leads back to the layout you use, not to the first one
        switchTo("en_US");
        imm.removeSubtype(SubtypeLocaleUtils.getSubtypes("uk", mIme.getResources()).get(0));
        imm.setCurrentSubtype(new java.util.Locale("uk"));
        assertEquals(full, imm.getCurrentSubtype());
        imm.removeSubtype(full);
    }

    @Test
    public void polish() {
        switchTo("pl");
        type("wiem, ze to ");
        slot("ze → że").performClick();
        assertEquals("wiem, że to ", text());
        type("dobry pomysl ");
        assertEquals("wiem, że to dobry pomysł ", text());
    }

    private void load(final String locale, final String field) {
        assertNotNull(DictionaryManager.getInstance(RuntimeEnvironment.getApplication()).loadBlocking(Languages.of(locale)));
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        imm.addSubtype(SubtypeLocaleUtils.getSubtypes(locale, mIme.getResources()).get(0));
        switchTo(locale);
        mText.getEditable().clear();
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type(field);
    }

    /** A lone i is "I" in English, but "and" in Polish, whatever the layout. */
    @Test
    public void loneI() {
        type("the best ideas i had ");
        assertEquals("the best ideas I had ", text());
        mText.getEditable().clear();
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type("to jest kawa i herbata ");
        assertEquals("to jest kawa i herbata ", text());
        send();
        type("Not the end of the world works. Yay i guess, but it proposed to rename Yay to may xDddd ");
        assertEquals("Not the end of the world works. Yay I guess, but it proposed to rename Yay to may xDddd ", text());
        send();
        type("Yay i guess And xDddd ");
        assertEquals("Yay I guess And xDddd ", text());
        switchTo("pl");
        mText.getEditable().clear();
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type("kawa i herbata ");
        assertEquals("kawa i herbata ", text());
    }

    /** One typical sentence per language, typed the lazy way. */
    @Test
    public void manyLanguages() {
        final String[][] samples = { // layout, typed, what it should become
                {"de", "wir haben ein haus gekauft und die kindergartentasche vergessen ",
                        "wir haben ein Haus gekauft und die Kindergartentasche vergessen "},
                {"fr", "cest une journee tranquille avec l'hmme ", "c'est une journée tranquille avec l'homme "},
                {"es", "manana hablamos por telefono ", "mañana hablamos por teléfono "},
                {"it", "la citta dell'acqua ", "la città dell'acqua "},
                {"pt_PT", "nao tenho informacao ", "não tenho informação "},
                {"cs", "prilis jsem se nudil v praci ", "příliš jsem se nudil v práci "},
                {"tr", "tesekkur ederim ", "teşekkür ederim "},
                {"sv", "jag alskar kaffe ", "jag älskar kaffe "},
        };
        for (String[] s : samples) {
            load(s[0], s[1]);
            assertEquals(s[0], s[2], text());
        }
    }

    @Test
    public void switchingLanguagesWhileTyping() {
        type("one of teh ");
        switchTo("uk");
        type("я дякцю ");
        switchTo("en_US");
        type("this is the end if the ");
        assertNotNull(slot("if → of"));
        assertEquals("one of the я дякую this is the end if the ", text());
    }

    @Test
    public void offersToSwitchTheLanguage() {
        switchTo("pl");
        type("hi can you send ");
        assertEquals("hi can you send ", text()); // no "pan", no "yo"
        assertEquals("pl", layout());
        assertNotNull(slot("✓ Polski"));
        slot("→ English").performClick();
        assertEquals("en_US", layout());
        type("me teh report ");
        assertEquals("hi can you send me the report ", text());
        assertNull(slot("→ English"));
        assertNull(slot("→ Polski"));
    }

    @Test
    public void theOfferCanBeRefused() {
        switchTo("pl");
        type("hi can you send ");
        slot("✓ Polski").performClick();
        type("me the report ");
        assertNull(slot("→ English"));
        assertEquals("pl", layout());
    }

    @Test
    public void switchesByItselfAndBack() {
        detection("auto");
        switchTo("pl");
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type("dziękuję bardzo ");
        assertEquals("pl", layout());
        type("hi can you send me ");
        assertEquals("en_US", layout());
        slot("↩ Polski").performClick();
        assertEquals("pl", layout());
        type("the report before the meeting ");
        assertEquals("pl", layout()); // you know better
    }

    @Test
    public void detectionCanBeOff() {
        detection("off");
        switchTo("pl");
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        type("hi send me the report before the meeting ");
        assertNull(slot("→ English"));
        assertEquals("pl", layout());
    }

    @Test
    public void ukrainianIsNeverOfferedForLatinLetters() {
        switchTo("uk");
        type("я задеплоїв новий білд на прод ");
        assertEquals("я задеплоїв новий білд на прод ", text());
        assertEquals("uk", layout());
        assertNull(slot("→ English"));
    }

    @Test
    public void countsWhatYouType() {
        type("my keyboard is the best keyboard of teh world ");
        assertEquals(2, count("en", "keyboard"));
        assertEquals(0, count("en", "world")); // might still change
        send();
        assertEquals("", text());
        assertEquals(1, count("en", "world"));
        assertEquals("autocorrect wrote it, not you", 1, count("en", "the"));
        assertEquals(0, count("en", "teh"));
    }

    @Test
    public void deletedWordsDontCount() {
        type("my keyboard ");
        for (int i = 0; i < "keyboard ".length(); i++) mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
        type("phone is the best one ");
        assertEquals("my phone is the best one ", text());
        mIme.onFinishInput();
        ShadowLooper.idleMainLooper();
        assertEquals(0, count("en", "keyboard"));
        assertEquals(1, count("en", "phone"));
    }

    @Test
    public void privateFieldsDontCount() {
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        type("my keyboard is the best of the world ");
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        type("my keyboard is the best of the world ");
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        type("my keyboard is the best of the world ");
        mIme.onFinishInput();
        ShadowLooper.idleMainLooper();
        assertEquals(0, DictionaryManager.getInstance(RuntimeEnvironment.getApplication()).countedWords());
    }

    @Test
    public void passwordsAreNotLookedAt() {
        open(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        type("this is the end if the ");
        assertEquals(View.GONE, mBar.getVisibility());
        assertNull(slot("if → of"));
    }
}
