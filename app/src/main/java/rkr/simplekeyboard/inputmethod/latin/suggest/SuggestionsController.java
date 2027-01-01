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

import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;
import rkr.simplekeyboard.inputmethod.keyboard.PointerTracker;
import rkr.simplekeyboard.inputmethod.keyboard.SplitKeyboard;
import rkr.simplekeyboard.inputmethod.latin.InputAttributes;
import rkr.simplekeyboard.inputmethod.latin.LatinIME;
import rkr.simplekeyboard.inputmethod.latin.PowerSource;
import rkr.simplekeyboard.inputmethod.latin.RichInputConnection;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;
import rkr.simplekeyboard.inputmethod.latin.utils.InputTypeUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.ResourceUtils;

/**
 * Glue between the keyboard and the suggestion engine: works out the word being typed,
 * fills the strip, applies autocorrect on separators and undoes it on backspace. After every
 * finished word it also looks back a little for words that don't fit the sentence and offers
 * to change them ("if → of"). Only the word before the last one gets a second look, and is changed if
 * the next word makes it clear what was meant. When the last words are in another of your languages
 * it offers to switch, or switches, if you want that.
 *
 * Privacy: what you type is never stored. New words reach the personal dictionary only when you
 * tap "Add". Words the keyboard knows are counted (see {@link WordCounts}), unless you turn that
 * off. In password, e-mail, URL and "no suggestions" fields the strip is hidden and nothing is
 * looked at; where an app asks keyboards not to learn (private tabs), nothing is counted.
 *
 * In terminals (or where you ask for it) the bar suggests commands instead, see {@link Commands}, and everything else is
 * off: nothing is changed there, and only commands from that list are counted, because a password looks like anything else.
 */
public final class SuggestionsController implements SuggestionStripView.Listener, PointerTracker.KeyChooser {
    private static final String CLOSING_PUNCTUATION = ".,!?:;)";
    // what makes a face of a colon or a semicolon: :) ;) :-) :D :P :/ :* :3
    private static final String FACES = ")(]['-DPpOo/\\|*3";
    private static final String POSTSCRIPT = "p.s";
    // https://
    private static final List<String> ADDRESSES = Arrays.asList("http", "https", "ftp", "sftp", "ssh", "file", "smb");
    private static final String NOT_A_WORD_START = "@/\\._-#:";
    // a hint stays on the bar while its word is one of the last few, then it goes away by itself
    private static final int HINT_WORDS = 5;
    private static final int HINT_TEXT = 240;
    private static final float SURELY_SCIENCE = 28f;
    private static final int WIDE_ENOUGH = 700; // dp, for two suggestions more
    // the last word of a sentence can get changed by its full stop: time enough to see that, and to take it back
    private static final long BACK_AT_LEAST = 4000;
    // longer hints don't fit in a third of the bar: show only what the word would become
    private static final int MAX_FULL_HINT = 14;
    // after switching the language by itself the keyboard offers the way back for this many words
    private static final int WAY_BACK_WORDS = 4;
    // a word counts once this many more followed: by then it's not going to be corrected
    private static final int WORDS_BEFORE_COUNTING = 3;
    // that's how many fit on the bar
    private static final int COMMANDS = 3;
    // what the backspace key sends to a shell
    private static final char BACKSPACE = 0x7f;

    private final LatinIME mIme;
    private final RichInputConnection mConnection;
    private SuggestionStripView mStrip;

    private boolean mFieldAllowsSuggestions;
    private boolean mFieldAllowsAutoCorrect;
    private String mLang;
    private Locale mLocale = Locale.ROOT;
    private Locale mLayoutLocale = Locale.ROOT;

    // last autocorrection, so the next backspace can undo it
    private String mUndoOriginal;
    private String mUndoCorrected;
    private String mUndoSeparator;
    // words kept "as typed" in this field: never autocorrect them again
    private final Set<String> mKeptAsTyped = new HashSet<>();
    // we added a space after a picked suggestion; punctuation typed next replaces it
    private boolean mSpaceFromPick;
    // a colon or semicolon just did that, and the cursor is here now; -1 if not
    private int mFaceAt = -1;
    // word currently offered for "Add to dictionary"
    private String mOfferedWord;
    // the hint on the bar and the finished text it was found in (its positions refer to that)
    private boolean mHintsOn;
    private ContextChecker.Hint mHint;
    private String mHintText;
    // "if→of" pairs you said no to in this field
    private final Set<String> mDismissedHints = new HashSet<>();
    // the last finished word, for a second look once the next one is finished: what you typed and what it became
    private String mLookTyped;
    private String mLookNow;
    // what that second look changed, where (counted from the start of the text), and what a tap brings back
    private String mBackTyped;
    private String mBackFix;
    private int mBackAt = -1;
    // when that was, and where you were in the text: once that sentence is over, so is the offer
    private long mBackSince;
    private int mBackFrom;
    private final Runnable mBackIsOver = () -> {
        if (mBackFix != null && secondLookStart() < 0) update();
    };

    // the language you seem to be typing in, if it's not the active one
    private String mDetection = Settings.LANGUAGE_DETECTION_OFF;
    private String mOtherLang;
    private String mLanguageText;
    // only what's typed since the last switch says something about the language (cursor position)
    private int mLanguageSince;
    private boolean mStayWithLanguage;
    // we switched by ourselves: from which language, and for how many words to offer the way back
    private boolean mSwitching;
    private String mWayBack;
    private int mWayBackWords;

    /** A finished word that will be counted unless it changes soon. */
    private static final class FinishedWord {
        String text;
        final String lang;
        boolean yours; // typed or picked by you, and in the dictionary
        double[] taps; // meant, touched, meant, touched… or null

        FinishedWord(final String text, final String lang, final boolean yours, final double[] taps) {
            this.text = text;
            this.lang = lang;
            this.yours = yours;
            this.taps = taps;
        }
    }

    private final TouchTrace mTouches = new TouchTrace();

    private boolean mChoosesKeys;
    // the start of this word, up to each letter where another key than the touched one was chosen
    private final Set<String> mChosen = new HashSet<>();
    private Keyboard mKeyboard; // the one the last key was on
    private boolean mLearning;
    private boolean mCounting;
    // private mode: on until you switch it off; or an app asked for it (a private tab)
    private boolean mPrivate;
    private boolean mFieldIsPrivate;
    private boolean mWordCountsOn;
    // learn who you are from what you write about yourself (я зробив), unless you said so in the settings
    private boolean mLearnYou;
    // the two words counted last, for я ... зробив
    private String mCounted1;
    private String mCounted2;
    private final Deque<FinishedWord> mFinishedWords = new ArrayDeque<>();

    // commands on the bar instead of words
    private boolean mCommandMode;
    private boolean mCommandButton;
    private boolean mCommandsInText;
    private boolean mTerminal; // doesn't tell what's on the screen, so only what's typed is known
    private final TypedLine mLine = new TypedLine();
    private String mApp = "";
    private boolean mKnownTerminal;
    private final Set<String> mPaused = new HashSet<>(); // terminals you've switched them off in, until the keyboard restarts
    private String mCommandsHere; // the app you've switched them on in, until you go to another one
    private boolean mMessageStays; // until the next key
    private int mTypedCommand; // how long the word is that a picked command replaces

    public SuggestionsController(final LatinIME ime, final RichInputConnection connection) {
        mIme = ime;
        mConnection = connection;
    }

    private DictionaryManager dictionaries() {
        return DictionaryManager.getInstance(mIme);
    }

    public void setStrip(final SuggestionStripView strip) {
        mStrip = strip;
        if (strip == null) return;
        strip.setListener(this);
        applyColors();
        strip.setPrivate(mPrivate || mFieldIsPrivate);
        strip.setCommands(mCommandMode);
        updateSplit();
        refreshVisibility();
    }

    public View getStripView() {
        return mStrip;
    }

    public void applyColors() {
        if (mStrip == null) return;
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mIme);
        int background = Settings.readKeyboardColor(prefs, mIme);
        if (Color.alpha(background) == 0) background = Color.BLACK;
        final int text = ResourceUtils.isBrightColor(background) ? 0xFF202124 : 0xFFE8EAED;
        mStrip.setColors(background, text);
    }

    // ------------------------------------------------------------------ lifecycle

    public void onStartInput(final SettingsValues settings, final Locale layoutLocale) {
        final InputAttributes attrs = settings.mInputAttributes;
        mFieldAllowsSuggestions = settings.mShowSuggestions && attrs != null && attrs.mShouldShowSuggestions;
        mFieldAllowsAutoCorrect = mFieldAllowsSuggestions && settings.mAutoCorrect
                && !attrs.mInputTypeNoAutoCorrect;
        mHintsOn = mFieldAllowsSuggestions && settings.mContextHints;
        mKeptAsTyped.clear();
        mDismissedHints.clear();
        clearHint();
        clearSecondLook();
        mOfferedWord = null;
        mSpaceFromPick = false;
        mFaceAt = -1;
        mTouches.clear();
        clearUndo();
        applyColors();
        countFinishedWords(0);
        mDetection = mFieldAllowsSuggestions ? settings.mLanguageDetection : Settings.LANGUAGE_DETECTION_OFF;
        mStayWithLanguage = false;
        mChoosesKeys = mFieldAllowsSuggestions && settings.mSmartKeys;
        mChosen.clear();
        mFieldIsPrivate = !mayLearn();
        mPrivate = settings.mPrivate;
        mWordCountsOn = settings.mWordCounts;
        mLearnYou = Settings.YOU_UNSAID.equals(settings.mYou);
        dictionaries().setYou(settings.mYou);
        mCounted1 = mCounted2 = null;
        mMessageStays = false;
        updateLearning();
        dictionaries().setUseWordCounts(settings.mWordCounts);
        dictionaries().setSwear(settings.mSwearWords);
        dictionaries().setScience(settings.mScience, this::update);
        startCommands(settings, attrs);
        updateSplit();
        setLanguage(layoutLocale);
    }

    /** The keyboard was split or joined, or the device is held another way: the bar does the same as the keys. */
    public void updateSplit() {
        final SettingsValues settings = Settings.getInstance().getCurrent();
        if (mStrip != null) {
            mStrip.setRoomForMore(settings != null && settings.mScience
                    && mIme.getResources().getConfiguration().screenWidthDp >= WIDE_ENOUGH);
        }
        final int half = settings == null ? 0 : SplitKeyboard.half(mIme.getResources(), settings, mIme.getMaxWidth());
        Aims.setSplit(mIme, half > 0);
        if (mStrip != null) mStrip.setSplit(half);
    }

    @Override
    public void onSplitToggled() {
        mTouches.clear();
        mIme.toggleSplit();
    }

    private void updateLearning() {
        mLearning = mFieldAllowsSuggestions && !mFieldIsPrivate && !mPrivate;
        mCounting = mLearning && mWordCountsOn;
        if (mStrip != null) mStrip.setPrivate(mPrivate || mFieldIsPrivate);
    }

    @Override
    public void onPrivateToggled() {
        if (mStrip == null) return;
        if (mFieldIsPrivate) { // a private tab: nothing to switch, nothing is learned here anyway
            mStrip.showMessage(mIme.getString(R.string.klawo_private_app));
            return;
        }
        mPrivate = !mPrivate;
        PreferenceManagerCompat.getDeviceSharedPreferences(mIme).edit().putBoolean(Settings.PREF_PRIVATE, mPrivate).apply();
        // what was typed just before isn't learned either
        if (mPrivate) mFinishedWords.clear();
        mCounted1 = mCounted2 = null;
        updateLearning();
        mStrip.showMessage(mIme.getString(mPrivate ? R.string.klawo_private_on : R.string.klawo_private_off));
    }

    /** Private tabs and the like ask keyboards not to learn from what's typed there. */
    private boolean mayLearn() {
        final EditorInfo field = mIme.getCurrentInputEditorInfo();
        return field != null && (field.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0;
    }

    public void onFinishInput() {
        countFinishedWords(0);
        clearUndo();
        clearHint();
        clearSecondLook();
        mOtherLang = null;
        mWayBack = null;
        mOfferedWord = null;
        mSpaceFromPick = false;
        if (mTerminal) dictionaries().saveWordCounts(DictionaryManager.COMMANDS);
        if (mStrip != null) mStrip.clear();
    }

    /** The active layout changed: suggestions follow its language only. */
    public void setLanguage(final Locale locale) {
        clearHint();
        mLayoutLocale = locale;
        mLang = mFieldAllowsSuggestions && !mCommandMode ? Languages.of(locale.toString()) : null;
        mLocale = mLang != null ? new Locale(mLang) : Locale.ROOT;
        if (mLang != null && dictionaries().getIfLoaded(mLang) == null) {
            dictionaries().load(mLang, this::update);
        }
        mOtherLang = null;
        mLanguageText = null;
        mLanguageSince = Math.max(0, mConnection.getExpectedSelectionStart());
        if (!mSwitching) mWayBack = null;
        for (String lang : otherLanguages()) {
            if (dictionaries().getIfLoaded(lang) == null) dictionaries().load(lang, this::update);
        }
        refreshVisibility();
        update();
    }

    private void refreshVisibility() {
        if (mStrip == null) return;
        mStrip.showButtons(mLang != null || mCommandMode, mCommandButton,
                SplitKeyboard.isPossible(mIme.getResources().getConfiguration()));
        mStrip.setVisibility(mLang != null || mCommandButton ? View.VISIBLE : View.GONE);
    }

    private Suggester suggester() {
        return mLang == null ? null : dictionaries().getIfLoaded(mLang);
    }

    private ContextChecker checker() {
        return mLang == null ? null : dictionaries().getContextIfLoaded(mLang);
    }

    /** Suggestions for the word before the cursor, preferring those that fit what's before it. */
    private Suggester.Result suggest(final Suggester s, final String word) {
        final ContextChecker c = checker();
        final Touch[] touches = mTouches.of(lower(word));
        final int many = mStrip == null ? 3 : mStrip.room() + 1;
        final String all = mConnection.getTextBeforeCursor();
        final int end = all.length() - word.length();
        final String before = all.substring(Math.max(0, end - HINT_TEXT), end);
        // a name that began with 2,4- is about nothing else
        final float mood = isPartOfCompound(s, word) ? SURELY_SCIENCE : s.scienceIn(words(before));
        return s.suggest(word, many, c == null ? null : c.contextAfter(before), touches, mood);
    }

    /** The words in this text, lowercase. */
    private List<String> words(final String text) {
        final List<String> out = new ArrayList<>();
        for (int i = 0; i < text.length(); i++) {
            final int start = i;
            while (i < text.length() && isWordChar(text.charAt(i))) i++;
            // the first one may be cut off
            if (i > start && (start > 0 || text.length() < HINT_TEXT)) out.add(lower(text.substring(start, i)));
        }
        return out;
    }

    /** trinitrotoluene after 2,4,6-: ordinary words with a dash are left alone, but these can be completed. */
    private boolean isPartOfCompound(final Suggester s, final String word) {
        final String before = mConnection.getTextBeforeCursor();
        final int dash = before.length() - word.length() - 1;
        if (s == null || dash < 1 || before.charAt(dash) != '-') return false;
        int start = dash;
        while (start > 0 && !Character.isWhitespace(before.charAt(start - 1)) && "([{/".indexOf(before.charAt(start - 1)) < 0) start--;
        return s.isLocant(before.substring(start, dash));
    }

    private String lower(final String s) {
        return Suggester.normalizeApostrophes(s).toLowerCase(mLocale);
    }

    private void clearUndo() {
        mUndoOriginal = null;
        mUndoCorrected = null;
        mUndoSeparator = null;
    }

    // ------------------------------------------------------------------ the word being typed

    private static boolean isApostrophe(final char c) {
        return c == '\'' || c == '’' || c == 'ʼ';
    }

    private static boolean isWordChar(final char c) {
        return Character.isLetter(c) || isApostrophe(c) || Character.getType(c) == Character.NON_SPACING_MARK;
    }

    /** The word right before the cursor, or "" if the cursor isn't at the end of a word. */
    private String currentWord() {
        if (mConnection.hasSelection()) return "";
        final String before = mConnection.getTextBeforeCursor();
        final String after = mConnection.getTextAfterCursor();
        if (after != null && !after.isEmpty() && isWordChar(after.charAt(0))) return "";
        if (before == null || before.isEmpty()) return "";
        int start = before.length();
        while (start > 0 && isWordChar(before.charAt(start - 1))) start--;
        while (start < before.length() && isApostrophe(before.charAt(start))) start++;
        if (start > 0) {
            final char prev = before.charAt(start - 1);
            // part of an address, a number, a path or a hashtag: leave it alone
            if (Character.isDigit(prev) || (NOT_A_WORD_START.indexOf(prev) >= 0
                    && !(prev == '-' && isPartOfCompound(suggester(), before.substring(start))))) return "";
        }
        return before.substring(start);
    }

    /** The word at the end of this text, whatever it's part of; "" if it doesn't end with one. */
    private static String lastWord(final String text) {
        if (text == null) return "";
        int start = text.length();
        while (start > 0 && isWordChar(text.charAt(start - 1))) start--;
        while (start < text.length() && isApostrophe(text.charAt(start))) start++;
        return text.substring(start);
    }

    /** Capitalised in the middle of a sentence: probably a name, so don't autocorrect it. */
    private boolean looksLikeName(final String word) {
        if (!Character.isUpperCase(word.charAt(0))) return false;
        final String before = mConnection.getTextBeforeCursor();
        int i = before.length() - word.length() - 1;
        while (i >= 0 && Character.isWhitespace(before.charAt(i))) i--;
        if (i < 0) return false; // start of the text
        final char c = before.charAt(i);
        return c != '.' && c != '!' && c != '?' && c != '\n';
    }

    /** WHO, but not the Я at the start of a sentence. */
    private static boolean isShouted(final String word) {
        return word.length() > 1 && isAllUpper(word);
    }

    /** 5 л, 20 ч: a single letter after a number. */
    private boolean isUnit(final String word) {
        if (word.length() != 1) return false;
        final String before = mConnection.getTextBeforeCursor();
        int i = before.length() - 2;
        while (i >= 0 && Character.isWhitespace(before.charAt(i))) i--;
        return i >= 0 && Character.isDigit(before.charAt(i));
    }

    private static boolean isAllUpper(final String s) {
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isLetter(c) && !Character.isUpperCase(c)) return false;
        }
        return true;
    }

    /** iPhone, GitHub, LaTeX: capitals inside a word are there on purpose ("THe" is a slip). */
    private static boolean hasInnerCapital(final String s) {
        for (int i = 1; i < s.length(); i++) {
            if (Character.isUpperCase(s.charAt(i)) && (i > 1 || !Character.isUpperCase(s.charAt(0)))) return true;
        }
        return false;
    }

    /** Recomputes the strip for the word before the cursor. */
    public void update() {
        if (mMessageStays) return;
        if (mStrip == null) return;
        if (mCommandMode) {
            updateCommands();
            return;
        }
        if (mLang == null) {
            mStrip.clear();
            return;
        }
        final Suggester s = suggester();
        final String word = s == null ? "" : currentWord();
        checkFinishedWords();
        findHint();
        findLanguage();
        final SuggestionStripView.Offer offer = offer();
        if (word.isEmpty()) {
            if (mOfferedWord != null) return;
            if (offer != null) {
                mStrip.showOffer(offer);
            } else {
                mStrip.clear();
            }
            return;
        }
        mOfferedWord = null;
        final Suggester.Result r = suggest(s, word);
        final boolean autoAllowed = mFieldAllowsAutoCorrect && !mKeptAsTyped.contains(lower(word)) && !isCommand(word)
                && !isShouted(word) && !hasInnerCapital(word) && (word.equals("Ps") || !looksLikeName(word)) && !isUnit(word)
                && !isPartOfCompound(s, word);
        mStrip.showSuggestions(word, r.suggestions, r.science,
                autoAllowed && !isForeignWord(word, r.autoCorrection) && !isQuoted(word, r.autoCorrection)
                        ? r.autoCorrection : null, offer);
    }

    /** What the bar should offer right now, the most useful thing first; null for nothing. */
    private SuggestionStripView.Offer offer() {
        if (secondLookStart() >= 0) {
            final String back = "↩ " + mBackTyped;
            return new SuggestionStripView.Offer(back, back, this::onSecondLookUndone, null, null);
        }
        if (mOtherLang != null) {
            final String to = "→ " + Languages.nameOf(mOtherLang);
            return new SuggestionStripView.Offer(to, to, () -> switchLanguage(mOtherLang, false),
                    "✓ " + Languages.nameOf(mLang), this::stayWithLanguage);
        }
        if (mWayBack != null) {
            final String back = "↩ " + Languages.nameOf(mWayBack);
            return new SuggestionStripView.Offer(back, back, () -> {
                mStayWithLanguage = true;
                switchLanguage(mWayBack, false);
            }, null, null);
        }
        if (mHint != null) {
            final String full = mHint.typed + " → " + mHint.suggestion;
            return new SuggestionStripView.Offer(full,
                    full.length() <= MAX_FULL_HINT ? full : "→ " + mHint.suggestion, this::onHintAccepted,
                    "✓ " + mHint.typed, this::onHintDismissed);
        }
        return null;
    }

    // ------------------------------------------------------------------ commands

    private void startCommands(final SettingsValues settings, final InputAttributes attrs) {
        final EditorInfo field = mIme.getCurrentInputEditorInfo();
        final String app = field == null || field.packageName == null ? "" : field.packageName;
        final boolean on = settings.mShowSuggestions && attrs != null && !app.isEmpty()
                && !Settings.COMMANDS_OFF.equals(settings.mCommands);
        final boolean terminal = on && (attrs.mIsRaw || isDrawn(field, Terminals.isOne(app) || ownTerminals().contains(app)));
        if (!app.equals(mApp)) {
            mCommandsHere = null;
            mLine.clear();
        }
        mApp = app;
        mCommandsInText = on && settings.mCommandsInText;
        mKnownTerminal = terminal && (Terminals.isOne(app) || ownTerminals().contains(app));
        mCommandButton = mKnownTerminal || (mCommandsInText && (terminal || attrs.mShouldShowSuggestions || attrs.mIsPlain));
        mTerminal = terminal && mCommandButton;
        if (!mTerminal) mLine.clear();
        mCommandMode = mKnownTerminal ? !mPaused.contains(app) : mCommandButton && app.equals(mCommandsHere);
        dictionaries().setCommands(mKnownTerminal || mCommandsInText ? settings.mCommands : Settings.COMMANDS_OFF, this::update);
        if (mStrip != null) mStrip.setCommands(mCommandMode);
    }

    /**
     * Some terminals say they are a text field, a visible password for example, so that keyboards leave them alone. But
     * they draw what's in them by themselves: real text fields can say where their cursor is, and what they contain.
     *
     * @param ask in an app with a terminal it's worth asking, that takes a moment
     */
    private boolean isDrawn(final EditorInfo field, final boolean ask) {
        if ((field.inputType & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT
                || InputTypeUtils.isPasswordInputType(field.inputType)) return false;
        if (field.initialSelStart < 0) {
            return ask || (field.inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
                    || InputTypeUtils.isVisiblePasswordInputType(field.inputType);
        }
        final InputConnection connection = ask ? mIme.getCurrentInputConnection() : null;
        return connection != null && connection.getExtractedText(new ExtractedTextRequest(), 0) == null;
    }

    /** Apps with a terminal that only you know of. */
    private Set<String> ownTerminals() {
        return PreferenceManagerCompat.getDeviceSharedPreferences(mIme).getStringSet(Settings.PREF_TERMINAL_APPS, new HashSet<>());
    }

    /** No capital letters by themselves, then. */
    public boolean suggestsCommands() {
        return mCommandMode;
    }

    @Override
    public void onCommandsToggled() {
        if (mStrip == null || !mCommandButton) return;
        mMessageStays = false;
        mCommandMode = !mCommandMode;
        if (mCommandMode) {
            mPaused.remove(mApp);
            mCommandsHere = mApp;
        } else {
            mPaused.add(mApp);
            mCommandsHere = null;
        }
        if (mTerminal && !Terminals.isOne(mApp)) { // remember this app
            final Set<String> own = new HashSet<>(ownTerminals());
            if (mCommandMode ? own.add(mApp) : own.remove(mApp)) {
                PreferenceManagerCompat.getDeviceSharedPreferences(mIme).edit().putStringSet(Settings.PREF_TERMINAL_APPS, own).apply();
            }
        }
        countFinishedWords(0);
        clearUndo();
        clearSecondLook();
        mOfferedWord = null;
        mSpaceFromPick = false;
        mStrip.setCommands(mCommandMode);
        setLanguage(mLayoutLocale);
        mMessageStays = true;
        mStrip.showMessage(mCommandMode ? mIme.getString(R.string.klawo_commands_on, nameOfSystem())
                : mIme.getString(R.string.klawo_commands_off));
        mIme.mHandler.postUpdateShiftState();
    }

    private String nameOfSystem() {
        final String system = PreferenceManagerCompat.getDeviceSharedPreferences(mIme).getString(Settings.PREF_COMMANDS, Commands.LINUX);
        final String[] values = mIme.getResources().getStringArray(R.array.klawo_commands_values);
        final int i = Arrays.asList(values).indexOf(system);
        return i < 0 ? system : mIme.getResources().getStringArray(R.array.klawo_commands_entries)[i];
    }

    /** wget isn't a slip of "get" if you write about commands. */
    private boolean isCommand(final String word) {
        final Commands c = mCommandsInText ? dictionaries().getCommands() : null;
        return c != null && c.isMeant(word);
    }

    private void updateCommands() {
        final Commands c = dictionaries().getCommands();
        mTypedCommand = 0;
        if (mTerminal && mLine.maybePassword()) {
            mStrip.showMessage(mIme.getString(R.string.klawo_commands_password));
            return;
        }
        final String line = mTerminal ? mLine.get() : lineBeforeCursor();
        final Commands.Result r = c == null || line == null ? Commands.Result.NOTHING
                : mTerminal ? c.suggest(line, COMMANDS) : c.suggestInText(line, COMMANDS);
        mTypedCommand = r.typed;
        mStrip.showCommands(r.words);
    }

    /** What's on this line up to the cursor; null if that's in the middle of a word. */
    private String lineBeforeCursor() {
        final String before = mConnection.getTextBeforeCursor();
        final String after = mConnection.getTextAfterCursor();
        if (before == null || mConnection.hasSelection()
                || (after != null && !after.isEmpty() && !Character.isWhitespace(after.charAt(0)))) return null;
        final String line = before.substring(before.lastIndexOf('\n') + 1);
        return line.substring(Math.max(0, line.length() - HINT_TEXT));
    }

    @Override
    public void onCommandPicked(final String command) {
        final int typed = mTypedCommand;
        mTypedCommand = 0;
        // --file= goes on right there
        final String space = command.endsWith("=") ? "" : " ";
        if (mTerminal) {
            final String line = mLine.get();
            if (line == null || line.length() < typed) return;
            final String word = line.substring(line.length() - typed);
            // in a terminal every letter counts as a key press, so only what's missing
            final boolean goesOn = command.startsWith(word);
            final String rest = (goesOn ? command.substring(typed) : command) + space;
            final StringBuilder keys = new StringBuilder();
            // backspaces as a part of the text: real ones take another way, and arrive after it
            for (int i = 0; !goesOn && i < typed; i++) keys.append(BACKSPACE);
            mConnection.commitText(keys.append(rest), 1);
            if (!goesOn) mLine.delete(typed);
            typedInTerminal(rest);
        } else {
            mConnection.beginBatchEdit();
            if (typed > 0) mConnection.deleteTextBeforeCursor(typed);
            mConnection.commitText(command + space, 1);
            mConnection.endBatchEdit();
            mSpaceFromPick = !space.isEmpty();
        }
        update();
        mIme.mHandler.postUpdateShiftState();
    }

    private void onTerminalKey(final int code) {
        if (code == Constants.CODE_DELETE) {
            mLine.delete(1);
        } else if (code > 0) {
            countCommands(mLine.type(code, SystemClock.elapsedRealtime()));
        }
    }

    private void typedInTerminal(final String text) {
        final long now = SystemClock.elapsedRealtime();
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            countCommands(mLine.type(text.codePointAt(i), now));
        }
    }

    /** Only what's in the list of commands, and nothing else of that line. */
    private void countCommands(final String line) {
        final Commands c = line == null || !mCommandMode || !mWordCountsOn || mPrivate || mFieldIsPrivate ? null
                : dictionaries().getCommands();
        final WordCounts counts = c == null ? null : dictionaries().getWordCounts(DictionaryManager.COMMANDS);
        if (counts == null) return;
        for (String used : c.usedIn(line)) counts.add(used);
    }

    /** Several letters at once: pasted, or from a key that has them. */
    public void onText(final String text) {
        mMessageStays = false;
        if (mTerminal) typedInTerminal(text);
    }

    /** The cursor was moved by swiping over the space bar. */
    public void onCursorMoved() {
        if (mTerminal) mLine.cursorMoved();
    }

    /** That many letters were deleted by swiping over the delete key. */
    public void onDeleted(final int howMany) {
        if (mTerminal) mLine.delete(howMany);
        if (mCommandMode) update();
    }

    // ------------------------------------------------------------------ which language is this?

    /** Your other languages that are typed with the same letters. */
    private List<String> otherLanguages() {
        final List<String> out = new ArrayList<>();
        if (mLang == null || Settings.LANGUAGE_DETECTION_OFF.equals(mDetection)) return out;
        for (Subtype s : RichInputMethodManager.getInstance().getEnabledSubtypes(true)) {
            final String lang = Languages.of(s.getLocale());
            if (lang != null && !lang.equals(mLang) && !out.contains(lang)
                    && Languages.shareAlphabet(lang, mLang)) {
                out.add(lang);
            }
        }
        return out;
    }

    /** The part of the text before the cursor that was typed since the language last changed. */
    private String sinceSwitch(final String before) {
        final int cursor = mConnection.getExpectedSelectionStart();
        if (cursor < mLanguageSince) mLanguageSince = Math.max(0, cursor); // sent or deleted: start afresh
        final int from = !mConnection.hasCursorPosition() ? 0
                : Math.max(0, mLanguageSince - (cursor - mConnection.getTextBeforeCursor().length()));
        return before.substring(Math.min(before.length(), Math.max(from, before.length() - HINT_TEXT)));
    }

    /** Looks whether the last words were in another of your languages. */
    private void findLanguage() {
        final ContextChecker active = checker();
        final String after = mConnection.getTextAfterCursor();
        if (active == null || Settings.LANGUAGE_DETECTION_OFF.equals(mDetection) || mConnection.hasSelection()
                || (after != null && !after.isEmpty() && after.charAt(0) != '\n')) {
            mOtherLang = null;
            mLanguageText = null;
            return;
        }
        final String finished = finishedText();
        if (finished.trim().isEmpty()) mStayWithLanguage = false; // a new message
        final String text = sinceSwitch(finished);
        if (text.equals(mLanguageText)) return;
        if (mWayBack != null && mLanguageText != null && --mWayBackWords <= 0) mWayBack = null;
        mLanguageText = text;
        mOtherLang = null;
        if (mStayWithLanguage) return;
        final List<ContextChecker> others = new ArrayList<>();
        for (String lang : otherLanguages()) {
            final ContextChecker other = dictionaries().getContextIfLoaded(lang);
            if (other != null) others.add(other);
        }
        final boolean auto = Settings.LANGUAGE_DETECTION_AUTO.equals(mDetection);
        final ContextChecker found = LanguageDetector.find(active, others, text, auto);
        if (found == null) return;
        final String lang = found.suggester().getLanguage();
        if (auto) {
            // not in the middle of handling a key press
            final String from = mLang;
            mIme.mHandler.post(() -> {
                if (from.equals(mLang)) switchLanguage(lang, true);
            });
        } else {
            mOtherLang = lang;
        }
    }

    private void switchLanguage(final String lang, final boolean byItself) {
        final String from = mLang;
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        for (Subtype s : imm.getEnabledSubtypes(true)) {
            if (!lang.equals(Languages.of(s.getLocale()))) continue;
            mSwitching = byItself;
            mWayBack = byItself ? from : null;
            mWayBackWords = WAY_BACK_WORDS;
            imm.setCurrentSubtype(s.getLocaleObject()); // calls setLanguage()
            mSwitching = false;
            break;
        }
        update();
    }

    private void stayWithLanguage() {
        mStayWithLanguage = true;
        mOtherLang = null;
        update();
    }

    /** "this" typed on the Polish layout isn't a typo of "his". */
    private boolean isForeignWord(final String word, final String fix) {
        final ContextChecker active = checker();
        if (fix == null || active == null) return false;
        if (Languages.withFullStops(mLang, lower(word)) != null || word.equals("Ps")) return false; // i.e. isn't the Polish ie
        String before = null;
        for (String lang : otherLanguages()) {
            final ContextChecker other = dictionaries().getContextIfLoaded(lang);
            if (other == null) continue;
            if (before == null) {
                final String text = mConnection.getTextBeforeCursor();
                before = sinceSwitch(text.substring(0, text.length() - word.length()));
            }
            if (LanguageDetector.isForeignWord(active, other, before, word, fix)) return true;
        }
        return false;
    }

    /** 'він любить працю': this apostrophe ends what another one has begun, so it's no missed є. */
    private boolean isQuoted(final String word, final String fix) {
        if (fix == null || !isApostrophe(word.charAt(word.length() - 1)) || fix.length() != word.length()) return false;
        final String before = mConnection.getTextBeforeCursor();
        for (int i = before.length() - 3; i >= 0 && before.charAt(i) != '\n'; i--) {
            if (isApostrophe(before.charAt(i)) && Character.isLetter(before.charAt(i + 1))
                    && (i == 0 || !Character.isLetter(before.charAt(i - 1)))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ counting your words

    private void finished(final String word, final boolean yours, final double[] taps) {
        if (!mLearning || word.isEmpty() || mLang == null) return;
        final int space = word.indexOf(' ');
        if (space > 0) { // two words, the space between them was lost
            finished(word.substring(0, space), yours, null);
            finished(word.substring(space + 1), yours, null);
            return;
        }
        final Suggester s = suggester();
        final boolean known = word.length() > 1 && s != null && s.isKnown(word);
        mFinishedWords.addLast(new FinishedWord(word, mLang, yours && known && mCounting, known ? taps : null));
        countFinishedWords(WORDS_BEFORE_COUNTING);
        if (known && taps != null && Aims.typed(taps)) PowerSource.update(mIme);
    }

    /** Counts all but the last {@code keep} finished words. */
    private void countFinishedWords(final int keep) {
        String changed = null;
        while (mFinishedWords.size() > keep) {
            final FinishedWord w = mFinishedWords.removeFirst();
            for (int i = 0; w.taps != null && i < w.taps.length; i += 2) Aims.learn(w.taps[i], w.taps[i + 1]);
            final String lower = Suggester.normalizeApostrophes(w.text).toLowerCase(new Locale(w.lang));
            final String before = mCounted1;
            final String beforeThat = mCounted2;
            mCounted2 = before;
            mCounted1 = lower;
            if (!w.yours) continue;
            final WordCounts counts = dictionaries().getWordCounts(w.lang);
            if (counts == null) continue;
            counts.add(lower);
            final Suggester s = mLearnYou ? dictionaries().getIfLoaded(w.lang) : null;
            final int self = s == null ? Suggester.NOBODY : s.selfOf(beforeThat, before, lower);
            if (self != Suggester.NOBODY) counts.add(self == Suggester.HE ? Suggester.COUNTED_HE : Suggester.COUNTED_SHE);
            changed = w.lang;
        }
        if (keep == 0) Aims.save(mIme);
        if (keep == 0 && changed != null) dictionaries().saveWordCounts(changed);
    }

    /** Words that got deleted or changed again don't count; a text that's suddenly gone was sent. */
    private void checkFinishedWords() {
        if (mFinishedWords.isEmpty()) return;
        final String text = finishedText();
        if (text.trim().isEmpty()) {
            countFinishedWords(0);
            return;
        }
        int end = text.length();
        while (end > 0 && !isWordChar(text.charAt(end - 1))) end--;
        final String last = lastWord(text.substring(0, end));
        while (!mFinishedWords.isEmpty() && !mFinishedWords.getLast().text.equals(last)) mFinishedWords.removeLast();
    }

    // ------------------------------------------------------------------ words that don't fit

    private void clearHint() {
        mHint = null;
        mHintText = null;
    }

    /** The text before the cursor up to the end of the last finished word and what follows it. */
    private String finishedText() {
        final String before = mConnection.getTextBeforeCursor();
        if (before == null) return "";
        int end = before.length();
        while (end > 0 && isWordChar(before.charAt(end - 1))) end--;
        return before.substring(0, end);
    }

    /** Looks at the last few finished words, but only when they changed since the last time. */
    private void findHint() {
        final ContextChecker c = mHintsOn && !mConnection.hasSelection() ? checker() : null;
        final String after = mConnection.getTextAfterCursor();
        // in the middle of a text the right-hand neighbour is on the other side of the cursor
        if (c == null || (after != null && !after.isEmpty() && after.charAt(0) != '\n')) {
            clearHint();
            return;
        }
        final String finished = finishedText();
        final String text = finished.substring(Math.max(0, finished.length() - HINT_TEXT));
        if (text.equals(mHintText)) return;
        mHintText = text;
        mHint = null;
        for (ContextChecker.Hint h : c.checkLast(text, HINT_WORDS)) {
            if (mDismissedHints.contains(hintKey(h)) || mKeptAsTyped.contains(lower(h.typed)) || isCommand(h.typed)) continue;
            if (mHint == null || h.score > mHint.score) mHint = h;
        }
    }

    private String hintKey(final ContextChecker.Hint h) {
        return lower(h.typed) + '→' + lower(h.suggestion);
    }

    private void onHintAccepted() {
        final ContextChecker.Hint h = mHint;
        final String text = mHintText;
        clearHint();
        final String before = mConnection.getTextBeforeCursor();
        final String finished = finishedText();
        // only if everything is still where it was when the hint came up
        if (h != null && !mConnection.hasSelection() && finished.endsWith(text)) {
            final int start = finished.length() - text.length() + h.start;
            final int end = start + h.typed.length();
            final String rest = before.substring(end);
            mConnection.beginBatchEdit();
            mConnection.deleteTextBeforeCursor(before.length() - start);
            mConnection.commitText(h.suggestion + rest, 1);
            mConnection.endBatchEdit();
            for (FinishedWord w : mFinishedWords) {
                if (w.text.equals(h.typed)) {
                    w.text = h.suggestion;
                    w.yours = true;
                }
            }
            clearUndo();
        }
        update();
    }

    private void onHintDismissed() {
        if (mHint != null) mDismissedHints.add(hintKey(mHint));
        clearHint();
        update();
    }

    // ------------------------------------------------------------------ where the keys were touched

    /**
     * Close to the border of two letters: the key that was probably meant. If that was wrong and you delete it,
     * you get exactly the key you touch.
     */
    @Override
    public Key choose(final Key key, final int x, final int y, final Keyboard keyboard) {
        final Suggester s = mChoosesKeys && x >= 0 && y >= 0 ? suggester() : null;
        final char letter = s == null ? 0 : letter(key.getCode());
        if (letter == 0) return key;
        final String before = mConnection.getTextBeforeCursor();
        final String word = currentWord();
        if (word.isEmpty() ? !isWordStart(before) : word.length() > 1 && isAllUpper(word)) return key;
        final String prefix = lower(word);
        if (mChosen.contains(prefix)) return key; // it was deleted
        final Touch touch = touch(letter, x, y, keyboard);
        if (touch == null) return key;
        final List<Suggester> others = new ArrayList<>();
        for (String lang : otherLanguages()) {
            final Suggester other = dictionaries().getIfLoaded(lang);
            if (other != null) others.add(other);
        }
        final char meant = s.meant(prefix, touch, others);
        if (meant == letter) return key;
        for (Key other : keyboard.getNearestKeys(x, y)) {
            if (letter(other.getCode()) == meant) return other;
        }
        return key;
    }

    /** Not in the middle of an address, a number, or something else that's no word. */
    private boolean isWordStart(final String before) {
        if (before == null || mConnection.hasSelection()) return false;
        if (before.isEmpty()) return true;
        final char last = before.charAt(before.length() - 1);
        return !Character.isLetterOrDigit(last) && !isApostrophe(last) && NOT_A_WORD_START.indexOf(last) < 0;
    }

    @Override
    public void onKeyChosen(final Key chosen, final Key hit) {
        if (chosen != hit) mChosen.add(lower(currentWord()));
    }

    /** A key was pressed, there; called before anything happens to the text. */
    public void onKey(final int code, final int x, final int y, final Keyboard keyboard) {
        mMessageStays = false;
        if (mTerminal) onTerminalKey(code);
        if (mLang == null) return;
        if (code == Constants.CODE_DELETE) {
            mTouches.removeLast();
            return;
        }
        mKeyboard = keyboard;
        final char letter = letter(code);
        if (letter != 0) mTouches.add(letter, x < 0 || y < 0 || keyboard == null ? null : touch(letter, x, y, keyboard));
    }

    /** The letter of a key in lower case, or 0 if it isn't one. */
    private char letter(final int code) {
        if (code <= Constants.CODE_SPACE || code > Character.MAX_VALUE || !isWordChar((char) code)) return 0;
        final String lower = lower(String.valueOf((char) code));
        return lower.length() == 1 ? lower.charAt(0) : (char) code;
    }

    private Touch touch(final char letter, final int x, final int y, final Keyboard keyboard) {
        final float width = keyboard.mMostCommonKeyWidth + keyboard.mHorizontalGap;
        final float height = keyboard.mMostCommonKeyHeight + keyboard.mVerticalGap;
        final StringBuilder near = new StringBuilder();
        final List<Float> distances = new ArrayList<>();
        float own = -1f;
        for (Key key : keyboard.getNearestKeys(x, y)) {
            final char other = letter(key.getCode());
            if (other == 0) continue;
            final float dx = (x - key.getX() - key.getWidth() / 2f) / width;
            final float dy = (y - key.getY() - key.getHeight() / 2f) / height;
            if (other == letter) {
                own = dx * dx + dy * dy;
            } else {
                near.append(other);
                distances.add(dx * dx + dy * dy);
            }
        }
        if (own < 0f) return null;
        final float[] d = new float[distances.size()];
        for (int i = 0; i < d.length; i++) d[i] = distances.get(i);
        final Touch touch = new Touch(letter, near.toString().toCharArray(), d, own);
        if (Aims.wantsTaps()) {
            final Aim aim = Aims.now();
            final double where = x / (keyboard.mOccupiedWidth / 2.) - 1;
            touch.where = aim == null ? where : aim.undo(where);
        }
        return touch;
    }

    /** Which keys were meant with this word, and where the finger was for each of them; null if nobody knows. */
    private double[] taps(final String typed, final String word) {
        final Touch[] touches = !Aims.wantsTaps() || !mLearning || mKeyboard == null
                || typed.length() != word.length() ? null : mTouches.of(lower(typed));
        final String meant = lower(word);
        if (touches == null || meant.length() != touches.length) return null;
        final double half = mKeyboard.mOccupiedWidth / 2.;
        final double[] out = new double[2 * touches.length];
        int n = 0;
        for (int i = 0; i < touches.length; i++) {
            if (touches[i] == null || Double.isNaN(touches[i].where)) continue;
            for (Key key : mKeyboard.getSortedKeys()) {
                if (letter(key.getCode()) != meant.charAt(i)) continue;
                final double middle = (key.getX() + key.getWidth() / 2.) / half - 1;
                // two keys away is another kind of mistake
                if (Math.abs(touches[i].where - middle) * half > 1.6 * mKeyboard.mMostCommonKeyWidth) break;
                out[n++] = middle;
                out[n++] = touches[i].where;
                break;
            }
        }
        return Arrays.copyOf(out, n);
    }

    // ------------------------------------------------------------------ hooks from InputLogic

    /** A letter or other non-separator was typed. */
    public void onCharacterTyped(final int codePoint) {
        makeRoomForFace(codePoint);
        clearUndo();
        mSpaceFromPick = false;
    }

    /** Called before a separator (space, punctuation, enter) is inserted. */
    public void onBeforeSeparator(final int codePoint) {
        makeRoomForFace(codePoint);
        beforeSeparator(codePoint);
        if (codePoint >= Character.MAX_VALUE || !isWordChar((char) codePoint)) {
            mTouches.clear();
            mChosen.clear();
        }
    }

    /** "nice:" may be the start of a list, but "nice:)" was meant to be "nice :)": the space comes back. */
    private void makeRoomForFace(final int codePoint) {
        final int at = mFaceAt;
        mFaceAt = -1;
        if (at < 0 || FACES.indexOf(codePoint) < 0 || mConnection.hasSelection()
                || at != mConnection.getExpectedSelectionStart()) return;
        final String before = mConnection.getTextBeforeCursor();
        if (before == null || !(before.endsWith(":") || before.endsWith(";"))) return;
        final String eyes = before.substring(before.length() - 1);
        final String word = lastWord(before.substring(0, before.length() - 1)).toLowerCase(Locale.ROOT);
        if (word.isEmpty() || (codePoint == '/' && ADDRESSES.contains(word))) return;
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(1);
        mConnection.commitText(" " + eyes, 1);
        mConnection.endBatchEdit();
    }

    /**
     * No word ends with a dash, so "word- " was meant to be "word - ". But Vor- und Nachteile: languages that glue
     * words together write that all the time.
     */
    private boolean makeRoomForDash(final int codePoint) {
        if (codePoint != ' ' || !mFieldAllowsAutoCorrect || mConnection.hasSelection() || Languages.linksOf(mLang) != null) return false;
        final Suggester s = suggester();
        final String before = mConnection.getTextBeforeCursor();
        if (s == null || before == null || !before.endsWith("-")) return false;
        final String text = before.substring(0, before.length() - 1);
        final String word = lastWord(text);
        if (word.length() < 2 || !s.isKnown(word) || mKeptAsTyped.contains(lower(word) + "-")) return false;
        final int start = text.length() - word.length();
        if (start > 0 && (Character.isDigit(text.charAt(start - 1)) || NOT_A_WORD_START.indexOf(text.charAt(start - 1)) >= 0)) return false;
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(1);
        mConnection.commitText(" -", 1);
        mConnection.endBatchEdit();
        mUndoOriginal = word + "-";
        mUndoCorrected = word + " -";
        mUndoSeparator = " ";
        return true;
    }

    /** At the start of a line the P gets its capital letter by itself, and then it's P.s. */
    private boolean finishPostscript(final int codePoint) {
        if (!mFieldAllowsAutoCorrect || " .,:".indexOf(codePoint) < 0 || mConnection.hasSelection()
                || mKeptAsTyped.contains(POSTSCRIPT)) return false;
        final String before = mConnection.getTextBeforeCursor();
        if (before == null || !before.endsWith("P.s")) return false;
        final int start = before.length() - 3;
        if (start > 0 && !Character.isWhitespace(before.charAt(start - 1)) && before.charAt(start - 1) != '(') return false;
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(1);
        mConnection.commitText("S", 1);
        mConnection.endBatchEdit();
        mUndoOriginal = "P.s";
        mUndoCorrected = "P.S";
        mUndoSeparator = new String(Character.toChars(codePoint));
        return true;
    }

    /**
     * Is there a space before the cursor that's in the way of this bracket? Only if there's one to close: without
     * that it's a smile, and then the space was typed on purpose.
     */
    static boolean closesBracket(final int codePoint, final String before) {
        final int kind = ")]}".indexOf(codePoint);
        if (kind < 0 || before == null) return false;
        final int n = before.length();
        if (n < 3 || before.charAt(n - 1) != ' ' || Character.isWhitespace(before.charAt(n - 2))) return false;
        final char open = "([{".charAt(kind), close = (char) codePoint;
        if (before.charAt(n - 2) == open || isSmile(before, n - 2)) return false; // (nice :) )
        int depth = 0;
        for (int i = n - 2; i >= 0 && before.charAt(i) != '\n'; i--) {
            final char c = before.charAt(i);
            if ((c != open && c != close) || isSmile(before, i)) continue;
            if (c == close) {
                depth++;
            } else if (depth-- == 0) {
                return true;
            }
        }
        return false;
    }

    /** Is this bracket the mouth of a face? */
    private static boolean isSmile(final String text, final int at) {
        return "()[]".indexOf(text.charAt(at)) >= 0 && Expressive.isFace(text, at);
    }

    private void beforeSeparator(final int codePoint) {
        clearUndo();
        if (mSpaceFromPick) {
            mSpaceFromPick = false;
            final String before = mConnection.getTextBeforeCursor();
            // "word ." → "word.", and no second space if you type one anyway
            if ((codePoint == ' ' || CLOSING_PUNCTUATION.indexOf(codePoint) >= 0 || closesBracket(codePoint, before))
                    && before != null && before.endsWith(" ")) {
                mConnection.deleteTextBeforeCursor(1);
                if (codePoint == ':' || codePoint == ';') mFaceAt = mConnection.getExpectedSelectionStart() + 1;
            }
            return; // a picked word is never autocorrected
        }
        if (mLang != null && !mConnection.hasSelection()
                && closesBracket(codePoint, mConnection.getTextBeforeCursor())) {
            mConnection.deleteTextBeforeCursor(1); // (the last word )
            return;
        }
        if (codePoint < Character.MAX_VALUE && isApostrophe((char) codePoint)) return; // still the same word
        final String typed = lastWord(mConnection.getTextBeforeCursor());
        final boolean plain = !typed.isEmpty() && typed.equals(currentWord()); // not a piece of an address
        if (finishPostscript(codePoint) || makeRoomForDash(codePoint)) {
            mLookTyped = null;
            return;
        }
        final boolean later = plain && codePoint != '-' && mayChange(typed);
        final String fix = autoCorrect(codePoint);
        final String word = fix == null ? typed : fix;
        finished(word, fix == null && plain, plain ? taps(typed, word) : null);
        if (typed.isEmpty()) return;
        secondLook(codePoint);
        mLookTyped = later ? typed : null;
        mLookNow = word;
    }

    /** May the keyboard change this word, the one before the cursor? Not a name, not a word you insisted on... */
    private boolean mayChange(final String word) {
        return mFieldAllowsAutoCorrect && !mKeptAsTyped.contains(lower(word)) && !isCommand(word) && !isShouted(word)
                && !hasInnerCapital(word) && !looksLikeName(word) && !isUnit(word) && !isQuoted(word, word)
                && !isPartOfCompound(suggester(), word);
    }

    // ------------------------------------------------------------------ a second look

    private void clearSecondLook() {
        mLookTyped = null;
        mLookNow = null;
        mBackTyped = null;
        mBackFix = null;
        mBackAt = -1;
        mIme.mHandler.removeCallbacks(mBackIsOver);
    }

    /**
     * The word before the one just finished, looked at again: the next word often shows what was meant (that us the
     * → that is the, нову машину). Changes it only if there's nothing but a separator between the two.
     */
    private void secondLook(final int codePoint) {
        final String typed = mLookTyped;
        final String now = mLookNow;
        mLookTyped = null;
        final ContextChecker c = typed == null || mConnection.hasSelection() ? null : checker();
        final String after = mConnection.getTextAfterCursor();
        if (c == null || (after != null && !after.isEmpty() && after.charAt(0) != '\n')) return;
        final String before = mConnection.getTextBeforeCursor();
        final String last = lastWord(before);
        final int end = before.length() - last.length();
        int mid = end;
        while (mid > 0 && !isWordChar(before.charAt(mid - 1)) && !Character.isLetterOrDigit(before.charAt(mid - 1))
                && before.charAt(mid - 1) != '\n' && end - mid < 3) {
            mid--;
        }
        final int start = mid - now.length();
        if (last.isEmpty() || mid == end || start < 0 || !before.startsWith(now, start)
                || (start > 0 && isWordChar(before.charAt(start - 1)))) {
            return;
        }
        final Suggester active = suggester();
        for (String lang : active == null || active.isKnown(typed) ? new ArrayList<String>() : otherLanguages()) {
            // not a word here, but in another language of yours: it stays as it is
            final Suggester other = dictionaries().getIfLoaded(lang);
            if (other != null && other.isKnown(typed)) return;
        }
        final String middle = before.substring(mid, end);
        final String fix = c.secondLook(before.substring(Math.max(0, start - HINT_TEXT), start), typed, now,
                middle + last + new String(Character.toChars(codePoint)));
        if (fix == null || mDismissedHints.contains(lower(typed) + '→' + lower(fix))) return;
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(before.length() - start);
        mConnection.commitText(fix + middle + last, 1);
        mConnection.endBatchEdit();
        final Iterator<FinishedWord> words = mFinishedWords.descendingIterator();
        if (words.hasNext()) words.next(); // the last one
        if (words.hasNext()) {
            final FinishedWord w = words.next();
            if (w.text.equals(now)) {
                w.text = fix;
                w.yours = false;
                w.taps = null; // the keys meant were others
            }
        }
        mBackTyped = typed;
        mBackFix = fix;
        mBackFrom = mConnection.getExpectedSelectionStart();
        mBackAt = mBackFrom - (fix + middle + last).length();
        mBackSince = SystemClock.uptimeMillis();
        mIme.mHandler.removeCallbacks(mBackIsOver);
        mIme.mHandler.postDelayed(mBackIsOver, BACK_AT_LEAST);
    }

    /**
     * Where the word changed by the second look begins in the text before the cursor; -1 if it's not there any more,
     * or if its sentence is over: then you've seen it and left it as it is.
     */
    private int secondLookStart() {
        if (mBackFix == null) return -1;
        final String before = mConnection.getTextBeforeCursor();
        final int start = before == null || !mConnection.hasCursorPosition() || mConnection.hasSelection() ? -1
                : mBackAt - (mConnection.getExpectedSelectionStart() - before.length());
        int words = 0;
        for (int i = start + mBackFix.length(); start >= 0 && i < before.length(); i++) {
            if (isWordChar(before.charAt(i)) && !isWordChar(before.charAt(i - 1))) words++;
        }
        // only while it's one of the last few words
        if (start < 0 || !before.startsWith(mBackFix, start) || words > HINT_WORDS - 2
                || (start + mBackFix.length() < before.length() && isWordChar(before.charAt(start + mBackFix.length())))) {
            mBackFix = null;
            return -1;
        }
        // only hidden, not forgotten: after "np." or "example." the sentence may still go on
        final boolean over = SystemClock.uptimeMillis() - mBackSince >= BACK_AT_LEAST
                && ContextChecker.sentenceEnded(before, mBackFrom - mBackAt + start);
        return over ? -1 : start;
    }

    private void onSecondLookUndone() {
        final int start = secondLookStart();
        if (start >= 0) {
            final String before = mConnection.getTextBeforeCursor();
            mConnection.beginBatchEdit();
            mConnection.deleteTextBeforeCursor(before.length() - start);
            mConnection.commitText(mBackTyped + before.substring(start + mBackFix.length()), 1);
            mConnection.endBatchEdit();
            mKeptAsTyped.add(lower(mBackTyped));
            mDismissedHints.add(lower(mBackTyped) + '→' + lower(mBackFix));
        }
        mBackFix = null;
        update();
    }

    /** Autocorrects the word before the cursor if it needs it; returns what it became, or null. */
    private String autoCorrect(final int codePoint) {
        if (!mFieldAllowsAutoCorrect || codePoint == '-') return null;
        final Suggester s = suggester();
        if (s == null) return null;
        final String word = currentWord();
        if (word.isEmpty() || mKeptAsTyped.contains(lower(word)) || isCommand(word) || isShouted(word) || hasInnerCapital(word)
                || (looksLikeName(word) && !word.equals("Ps")) || isUnit(word) || isPartOfCompound(s, word)) {
            return null;
        }
        // ч. 2 is a part of something, and ч) is an item of a list
        if (codePoint != ' ' && codePoint != ',' && codePoint != '!' && codePoint != '?' && codePoint != Constants.CODE_ENTER
                && Languages.lonelyNeighbour(mLang, lower(word)) != null) return null;
        final Suggester.Result r = suggest(s, word);
        if (r.autoCorrection == null || r.autoCorrection.equals(word) || isForeignWord(word, r.autoCorrection)
                || isQuoted(word, r.autoCorrection)) return null;
        String fix = r.autoCorrection;
        // "eg." → "e.g.", there's one full stop already
        if (codePoint == '.' && fix.endsWith(".")) fix = fix.substring(0, fix.length() - 1);
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(word.length());
        mConnection.commitText(fix, 1);
        mConnection.endBatchEdit();
        mUndoOriginal = word;
        mUndoCorrected = fix;
        mUndoSeparator = new String(Character.toChars(codePoint));
        return fix;
    }

    /** Called on backspace (no selection, not a key repeat). True if it undid an autocorrection. */
    public boolean onBackspace() {
        mSpaceFromPick = false;
        mFaceAt = -1;
        if (mUndoCorrected == null) return false;
        final String original = mUndoOriginal;
        final String separator = mUndoSeparator;
        final String corrected = mUndoCorrected;
        final String expected = corrected + separator;
        clearUndo();
        final String before = mConnection.getTextBeforeCursor();
        if (before == null || !before.endsWith(expected)) return false;
        mConnection.beginBatchEdit();
        mConnection.deleteTextBeforeCursor(expected.length());
        mConnection.commitText(original + separator, 1);
        mConnection.endBatchEdit();
        mKeptAsTyped.add(lower(original));
        mLookTyped = null;
        if (!lastWord(original).equals(original)) return true; // P.s, or a dash: that's no word
        // the way you want it after all
        for (int i = corrected.indexOf(' ') > 0 ? 2 : 1; i > 0 && !mFinishedWords.isEmpty(); i--) mFinishedWords.removeLast();
        finished(original, true, null);
        offerToAdd(original);
        return true;
    }

    private void offerToAdd(final String word) {
        final Suggester s = suggester();
        if (mStrip == null || s == null || s.isKnown(word) || s.isExpressive(word)) return;
        mOfferedWord = word;
        mStrip.showAddPrompt(word);
    }

    // ------------------------------------------------------------------ strip callbacks

    @Override
    public void onSuggestionPicked(final String word, final boolean isTypedWord) {
        final String current = currentWord();
        final String after = mConnection.getTextAfterCursor();
        final boolean addSpace = after == null || after.isEmpty() || !Character.isWhitespace(after.charAt(0));
        mConnection.beginBatchEdit();
        if (!current.isEmpty()) mConnection.deleteTextBeforeCursor(current.length());
        mConnection.commitText(addSpace ? word + " " : word, 1);
        mConnection.endBatchEdit();
        mSpaceFromPick = addSpace;
        mChosen.clear();
        clearUndo();
        mLookTyped = null;
        if (addSpace) finished(word, true, null);
        if (isTypedWord) {
            mKeptAsTyped.add(lower(word));
            offerToAdd(word);
            if (mOfferedWord == null && mStrip != null) mStrip.clear();
        } else if (mStrip != null) {
            mOfferedWord = null;
            mStrip.clear();
        }
        mIme.mHandler.postUpdateShiftState();
    }

    @Override
    public void onAddWordRequested(final String word) {
        final Suggester s = suggester();
        if (s != null) s.getUserDictionary().add(word);
        mOfferedWord = null;
        if (mStrip != null) mStrip.showMessage(mIme.getString(R.string.klawo_word_added, word));
    }
}
