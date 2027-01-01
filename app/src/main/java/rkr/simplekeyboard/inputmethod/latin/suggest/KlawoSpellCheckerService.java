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
import android.os.Build;
import android.service.textservice.SpellCheckerService;
import android.view.textservice.SentenceSuggestionsInfo;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;

import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;

/**
 * System spell checker (red underlines in any app), using the same dictionaries and personal
 * words as the keyboard. Enable it in Android settings → System → Languages → Spell checker.
 * Runs fully offline, like everything else here. Checks the languages of all your layouts at once, see
 * {@link MultiLanguageSpellCheck}. On Android 12+ real words that don't fit the sentence get
 * the separate grammar underline, see {@link ContextChecker}.
 */
public final class KlawoSpellCheckerService extends SpellCheckerService {

    @Override
    public Session createSession() {
        return new KlawoSession();
    }

    private final class KlawoSession extends Session {
        private final List<Suggester> mSuggesters = new ArrayList<>();
        private final List<String> mLanguages = new ArrayList<>();

        @Override
        public void onCreate() {
            // the session's language first, then the others (Android mostly asks in the
            // system language, but people write in several)
            final String primary = Languages.of(getLocale());
            final DictionaryManager dm = DictionaryManager.getInstance(KlawoSpellCheckerService.this);
            final List<String> order = new ArrayList<>();
            if (primary != null) order.add(primary);
            for (String lang : dm.languagesInUse()) {
                if (!order.contains(lang)) order.add(lang);
            }
            // sessions run on binder threads, so loading synchronously is fine here
            for (String lang : order) {
                final Suggester s = dm.loadBlocking(lang);
                if (s != null) {
                    mSuggesters.add(s);
                    mLanguages.add(lang);
                }
            }
        }

        @Override
        public SuggestionsInfo onGetSuggestions(final TextInfo textInfo, final int suggestionsLimit) {
            return check(textInfo.getText(), suggestionsLimit, textInfo.getCookie(), textInfo.getSequence());
        }

        @Override
        public SuggestionsInfo[] onGetSuggestionsMultiple(final TextInfo[] textInfos,
                final int suggestionsLimit, final boolean sequentialWords) {
            final SuggestionsInfo[] out = new SuggestionsInfo[textInfos.length];
            for (int i = 0; i < textInfos.length; i++) {
                out[i] = onGetSuggestions(textInfos[i], suggestionsLimit);
            }
            return out;
        }

        @Override
        public SentenceSuggestionsInfo[] onGetSentenceSuggestionsMultiple(final TextInfo[] textInfos,
                final int suggestionsLimit) {
            final SentenceSuggestionsInfo[] out = new SentenceSuggestionsInfo[textInfos.length];
            for (int i = 0; i < textInfos.length; i++) {
                out[i] = checkSentence(textInfos[i], suggestionsLimit);
            }
            return out;
        }

        private SentenceSuggestionsInfo checkSentence(final TextInfo ti, final int limit) {
            final String text = ti.getText();
            final List<SuggestionsInfo> infos = new ArrayList<>();
            final List<Integer> offsets = new ArrayList<>();
            final List<Integer> lengths = new ArrayList<>();
            int i = 0;
            while (i < text.length()) {
                while (i < text.length() && !isWordChar(text.charAt(i))) i++;
                final int start = i;
                while (i < text.length() && (isWordChar(text.charAt(i))
                        || (isApostrophe(text.charAt(i)) && i + 1 < text.length() && isWordChar(text.charAt(i + 1))))) {
                    i++;
                }
                if (i > start) {
                    infos.add(check(text.substring(start, i), limit, ti.getCookie(), ti.getSequence()));
                    offsets.add(start);
                    lengths.add(i - start);
                }
            }
            markWordsThatDontFit(text, limit, ti, infos, offsets, lengths);
            final int[] off = new int[offsets.size()];
            final int[] len = new int[lengths.size()];
            for (int k = 0; k < off.length; k++) {
                off[k] = offsets.get(k);
                len[k] = lengths.get(k);
            }
            return new SentenceSuggestionsInfo(infos.toArray(new SuggestionsInfo[0]), off, len);
        }

        /** Replaces "this word is fine" with a grammar mark where another word fits much better. */
        private void markWordsThatDontFit(final String text, final int limit, final TextInfo ti,
                final List<SuggestionsInfo> infos, final List<Integer> offsets, final List<Integer> lengths) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || limit < 1
                    || (getSupportedAttributes() & SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR) == 0
                    || !PreferenceManagerCompat.getDeviceSharedPreferences(KlawoSpellCheckerService.this)
                            .getBoolean(Settings.PREF_CONTEXT_HINTS, true)) {
                return;
            }
            // judge the sentence in the language that knows most of its words
            ContextChecker best = null;
            int bestFit = 0;
            final DictionaryManager dm = DictionaryManager.getInstance(KlawoSpellCheckerService.this);
            for (String lang : mLanguages) {
                final ContextChecker c = dm.getContextIfLoaded(lang);
                final int fit = c == null ? 0 : c.fit(text);
                if (fit > bestFit) {
                    best = c;
                    bestFit = fit;
                }
            }
            if (best == null) return;
            for (ContextChecker.Hint h : best.checkAll(text)) {
                final int k = offsets.indexOf(h.start);
                // Android may hand over a text from the middle of a sentence: skip its first word
                if (k < 0 || lengths.get(k) != h.end - h.start || (k == 0 && Character.isLowerCase(h.typed.charAt(0)))
                        || infos.get(k).getSuggestionsAttributes() != SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY) {
                    continue;
                }
                infos.set(k, new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR
                        | SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS,
                        new String[] {h.suggestion}, ti.getCookie(), ti.getSequence()));
            }
        }

        private SuggestionsInfo check(final String word, final int limit, final int cookie, final int sequence) {
            if (word == null || !shouldCheck(word)) {
                return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, new String[0], cookie, sequence);
            }
            final MultiLanguageSpellCheck.Verdict v =
                    MultiLanguageSpellCheck.check(word, mSuggesters, Math.min(Math.max(limit, 1), 5));
            if (v.known || isCommand(word)) {
                return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, new String[0], cookie, sequence);
            }
            final int attrs = SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
                    | (v.suggestions.isEmpty() ? 0 : SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS);
            return new SuggestionsInfo(attrs, v.suggestions.toArray(new String[0]), cookie, sequence);
        }
    }

    /** wget and the like, if you write about commands. */
    private boolean isCommand(final String word) {
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(this);
        final String system = prefs.getString(Settings.PREF_COMMANDS, Commands.LINUX);
        if (!prefs.getBoolean(Settings.PREF_COMMANDS_IN_TEXT, false) || Settings.COMMANDS_OFF.equals(system)) return false;
        final DictionaryManager dm = DictionaryManager.getInstance(this);
        final Commands c = dm.getCommands();
        if (c == null) dm.setCommands(system, null); // there for the next word
        return c != null && c.isMeant(word);
    }

    private static boolean isApostrophe(final char c) {
        return c == '\'' || c == '’' || c == 'ʼ';
    }

    private static boolean isWordChar(final char c) {
        return Character.isLetter(c) || Character.getType(c) == Character.NON_SPACING_MARK;
    }

    /** Don't flag single letters, acronyms, or anything with digits. */
    private static boolean shouldCheck(final String word) {
        if (word.length() < 2) return false;
        boolean allUpper = true;
        for (int i = 0; i < word.length(); i++) {
            final char c = word.charAt(i);
            if (Character.isDigit(c)) return false;
            if (Character.isLetter(c) && !Character.isUpperCase(c)) allUpper = false;
        }
        return !allUpper;
    }
}
