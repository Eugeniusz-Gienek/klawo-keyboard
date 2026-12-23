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

/**
 * Notices when you type in another of your languages than the active one, like English on the
 * Polish layout. Every finished word is a vote: how likely is it, after the words before it, in
 * the one language and in the other? A few clear votes in a row are enough; as soon as words fit
 * the active language again, the count starts over, so a borrowed word or two change nothing.
 * Pure Java, unit tested; tuned with tools/context/LanguageBench.java.
 */
public final class LanguageDetector {
    // All in log10: 3 means "1000 times likelier in the other language".
    private static final float SURE = 3f;
    private static final int MIN_WORDS = 2;
    // Switching without asking takes a bit more, so "good bye" in a Polish sentence isn't enough.
    private static final float VERY_SURE = 4f;
    private static final int MIN_WORDS_VERY_SURE = 3;
    // one word can't decide it alone, however exotic it is
    private static final float MAX_VOTE = 3f;
    // How likely an unknown word is just borrowed from the other language: "deploy" or "package" in
    // a Polish sentence says little, while "the" and "you" are so common in English that they say a lot.
    private static final float BORROWED = -5f;
    private static final float NOT_BORROWED = -7f;
    // What it takes to believe in a foreign word rather than in a typo that looks like one.
    private static final float FOREIGN_WORD = 1f;
    private static final float TYPO_COST = 2.5f;

    private LanguageDetector() {
    }

    /** Has the text (up to the last finished word) turned into {@code other}? */
    public static boolean isSure(final ContextChecker active, final ContextChecker other, final String text) {
        final float[] e = evidence(active, other, text);
        return e[0] >= SURE && e[1] >= MIN_WORDS;
    }

    /** Sure enough to switch without asking? */
    public static boolean isVerySure(final ContextChecker active, final ContextChecker other, final String text) {
        final float[] e = evidence(active, other, text);
        return e[0] >= VERY_SURE && e[1] >= MIN_WORDS_VERY_SURE;
    }

    /** {evidence for the other language, in how many words}; both 0 while the active one fits. */
    static float[] evidence(final ContextChecker active, final ContextChecker other, final String text) {
        // English doesn't borrow from the others
        final float borrowed = "en".equals(active.suggester().getLanguage()) ? NOT_BORROWED : BORROWED;
        final float[] a = active.likelihoods(text);
        final float[] b = other.likelihoods(text);
        float sum = 0;
        int words = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            if (Float.isNaN(a[i]) || Float.isNaN(b[i])) continue;
            sum += Math.max(-MAX_VOTE, Math.min(MAX_VOTE, b[i] - Math.max(a[i], borrowed)));
            words++;
            if (sum <= 0) {
                sum = 0;
                words = 0;
            }
        }
        return new float[] {sum, words};
    }

    /**
     * Autocorrect wants to turn {@code typed} into {@code fix}. Is it rather a word of the
     * {@code other} language that should stay ("this" on the Polish layout, not "his")?
     */
    static boolean isForeignWord(final ContextChecker active, final ContextChecker other, final String textBefore,
            final String typed, final String fix) {
        if (!other.knows(typed)) return false;
        final float foreign = evidence(active, other, textBefore)[0] + other.likelihood(textBefore, typed);
        final float typo = active.likelihood(textBefore, fix) - TYPO_COST * active.slipCost(typed, fix);
        return foreign > typo + FOREIGN_WORD;
    }
}
