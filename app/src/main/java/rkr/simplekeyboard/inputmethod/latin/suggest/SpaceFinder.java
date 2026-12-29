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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Two words typed as one, because the thumb missed the space bar ("inthe") or hit a key right above
 * it ("inbthe"). Tries every place where the space may have been. Both words may have typos of their
 * own: whoever misses the space bar was in a hurry.
 */
final class SpaceFinder {

    /** The two words it probably was. */
    static final class Split {
        final String left;
        final String right;
        /** Where they are in what was typed: 0..leftEnd and rightStart..end. */
        final int leftEnd;
        final int rightStart;
        /** How well they fit, on the Suggester's scale, as if they were one word. */
        final float score;
        /** How many of the two are misspelt. */
        final int typos;
        /** How much likelier the first word makes the second one. */
        final float bond;
        /** Is it really two words? 0 is even odds, 1 is about 3 in 4, 2 is 9 in 10. */
        float sureness;

        Split(final String left, final String right, final int leftEnd, final int rightStart, final float score,
                final int typos, final float bond) {
            this.left = left;
            this.right = right;
            this.leftEnd = leftEnd;
            this.rightStart = rightStart;
            this.score = score;
            this.typos = typos;
            this.bond = bond;
        }

        private boolean sameWords(final Split other) {
            return left.equals(other.left) && right.equals(other.right);
        }
    }

    private static final class Part {
        final String word;
        final float score; // without context
        final boolean typo;

        Part(final String word, final float score, final boolean typo) {
            this.word = word;
            this.score = score;
            this.typo = typo;
        }
    }

    /** From here on it's worth acting on. */
    static final float SURE = 0.85f;
    static final float WORTH_OFFERING = -1.5f;
    /** From here on one-word guesses aren't trusted any more. */
    static final float POSSIBLE = -3f;

    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 26;
    private static final int MIN_FREQ = 30;
    private static final int PERSONAL_FREQ = 75;
    private static final int CANDIDATES = 12;
    // All in frequency points, 17 are a factor of 10. A word that makes up all of a text would have
    // CERTAIN points, so that's what has to go when the likelihoods of two words are multiplied.
    private static final float CERTAIN = 150f;
    private static final float NO_SPACE = 12f;
    private static final float WRONG_KEY = 20f;
    private static final float COST_PENALTY = 35f;
    private static final float TYPO_PENALTY = 12f;
    private static final int PREFIXED = 5;
    // what's left of I've and didn't in the subtitles: never one of two words
    private static final List<String> LEFTOVERS = Arrays.asList("ve", "ll", "re", "isn", "didn", "doesn", "wasn", "couldn",
            "wouldn", "shouldn", "hasn", "hadn", "aren", "weren", "ain");
    private static final float MIN_BOND = 10f;

    private final Suggester mSuggester;
    private final TrieDictionary mDict;
    private final UserDictionary mUser;
    private final String mAboveSpace;
    private final String mOneLetterWords;
    private final boolean mGluesWords;
    private final boolean mEnglish;

    SpaceFinder(final Suggester suggester, final TrieDictionary dict, final UserDictionary user) {
        final String lang = suggester.getLanguage();
        mSuggester = suggester;
        mDict = dict;
        mUser = user;
        mAboveSpace = Languages.aboveSpace(lang);
        mOneLetterWords = Languages.oneLetterWords(lang);
        mGluesWords = Languages.linksOf(lang) != null;
        mEnglish = "en".equals(lang);
    }

    /**
     * The best way to make two words of this one, or null.
     *
     * @param oneWord the score of the best single word it could be, or -Float.MAX_VALUE
     */
    Split find(final String lower, final Suggester.Context context, final float oneWord, final CostModel costs) {
        final int n = lower.length();
        if (n < MIN_LENGTH || n > MAX_LENGTH) return null;
        final Split[] best = new Split[2]; // and the second best
        final List<List<Part>> rights = new ArrayList<>(); // by where they start
        for (int i = 0; i < n; i++) rights.add(null);
        for (int i = 1; i < n; i++) {
            final List<Part> lefts = parts(lower.substring(0, i), costs.part(0, i));
            if (lefts.isEmpty()) continue;
            combine(lefts, rights, lower, i, i, NO_SPACE, context, best, costs);
            if (i + 1 < n && mAboveSpace.indexOf(lower.charAt(i)) >= 0) {
                combine(lefts, rights, lower, i, i + 1, WRONG_KEY, context, best, costs);
            }
        }
        if (best[0] != null) {
            best[0].sureness = sureness(best[0], best[1], oneWord, n, context != null);
        }
        return best[0];
    }

    private void combine(final List<Part> lefts, final List<List<Part>> allRights, final String lower, final int leftEnd,
            final int rightStart, final float penalty, final Suggester.Context context, final Split[] best,
            final CostModel costs) {
        List<Part> rights = allRights.get(rightStart);
        if (rights == null) {
            rights = parts(lower.substring(rightStart), costs.part(rightStart, lower.length()));
            allRights.set(rightStart, rights);
        }
        if (rights.isEmpty()) return;
        for (Part l : lefts) {
            final float left = l.score + (context == null ? 0f : context.boost(l.word)) - CERTAIN - penalty;
            final Suggester.Context next = context == null ? null : context.then(l.word);
            for (Part r : rights) {
                final float bond = next == null ? 0f : next.boost(r.word);
                final float score = left + r.score + bond;
                if (best[1] != null && score <= best[1].score) continue;
                final Split s = new Split(l.word, r.word, leftEnd, rightStart, score, (l.typo ? 1 : 0) + (r.typo ? 1 : 0), bond);
                if (best[0] == null) {
                    best[0] = s;
                } else if (score > best[0].score) {
                    if (!s.sameWords(best[0])) best[1] = best[0];
                    best[0] = s;
                } else if (!s.sameWords(best[0])) {
                    best[1] = s;
                }
            }
        }
    }

    /**
     * Fitted to real sentences with lost spaces, against right words the dictionary doesn't know and
     * words with ordinary typos (tools/context/SpaceBench.java): log odds, moved so that 0 is even.
     */
    private float sureness(final Split s, final Split second, final float oneWord, final int length, final boolean context) {
        final int left = s.leftEnd;
        final int right = length - s.rightStart;
        final int shorter = Math.min(left, right);
        float sure = -9f + 0.035f * s.score;
        sure += 0.06f * (second == null ? 40f : Math.min(40f, s.score - second.score));
        sure += 0.065f * Math.max(-200f, Math.min(60f, s.score - oneWord));
        // two long words don't happen by chance; a long one and a leftover letter do
        sure += 0.9f * Math.min(8, shorter) + 0.17f * Math.max(left, right);
        if (shorter == 1) sure += 1.5f; // one of the few real words of one letter, and typed right
        if (shorter == 2) sure += 0.6f;
        if (s.rightStart > s.leftEnd) sure += 0.6f;
        sure += 0.45f * s.typos;
        // "nie wiem" is a pair, "nie demokratyczny" was one word
        if (right >= PREFIXED && s.bond < MIN_BOND && Languages.isPrefix(mSuggester.getLanguage(), s.left)) sure -= 2.5f;
        if (!context) {
            if (s.typos > 0) sure -= 1.2f;
            // could just as well be a compound the dictionary doesn't know
            if (mGluesWords && shorter >= 4) sure -= 1.5f;
        }
        return sure;
    }

    private static float maxCost(final int length) {
        return length <= 1 ? 0f : length == 2 ? 0.6f : length == 3 ? 0.75f : length <= 5 ? 1f : 1.3f;
    }

    /** The words this half may be, best first. */
    private List<Part> parts(final String typed, final CostModel costs) {
        final int n = typed.length();
        final Map<String, Part> found = new HashMap<>();
        if (n == 1) {
            if (mOneLetterWords.contains(typed)) put(found, typed, typed, mDict.frequency(typed), 0f);
        } else if (mDict.canSpell(typed)) {
            mDict.fuzzy(typed, maxCost(n), costs, (w, f, cost) -> {
                if (w.length() > 1 && mSuggester.isInUse(w) && (cost == 0f || f >= MIN_FREQ)
                        && !(mEnglish && LEFTOVERS.contains(w))) put(found, typed, w, f, cost);
            });
        }
        for (String u : mUser.lowercaseWords()) {
            if (u.length() < 2 || Math.abs(u.length() - n) > 1) continue;
            final float cost = costs.distance(u, typed, maxCost(n));
            if (cost <= maxCost(n)) put(found, typed, u, PERSONAL_FREQ, cost);
        }
        final List<Part> out = new ArrayList<>(found.values());
        out.sort((a, b) -> a.score != b.score ? Float.compare(b.score, a.score) : a.word.compareTo(b.word));
        return out.size() > CANDIDATES ? out.subList(0, CANDIDATES) : out;
    }

    private static void put(final Map<String, Part> found, final String typed, final String word, final int frequency,
            final float cost) {
        // a missing accent isn't a slip, that's how many people type
        final boolean typo = cost > 0f && !Suggester.isWithoutAccents(typed, word);
        final float score = frequency - COST_PENALTY * cost - (typo ? TYPO_PENALTY : 0f);
        final Part old = found.get(word);
        if (old == null || score > old.score) found.put(word, new Part(word, score, typo));
    }
}
