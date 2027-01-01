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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns a typed word into suggestions and, when it's confident, an autocorrection.
 * One instance per language. Pure Java so it can be tested off-device.
 */
public final class Suggester {

    public static final class Result {
        public static final Result EMPTY = new Result("", false, Collections.<String>emptyList(), null);

        /** The word as typed. */
        public final String typed;
        /** In the dictionary or in your personal words. */
        public final boolean typedKnown;
        /** Best alternatives first, already capitalised like the typed word; never the typed word itself. */
        public final List<String> suggestions;
        /** What pressing space would turn the word into, or null to leave it alone. */
        public final String autoCorrection;
        /** Those of the suggestions that are science words: the bar shows them in another colour. */
        Set<String> science = Collections.emptySet();

        Result(final String typed, final boolean typedKnown, final List<String> suggestions,
                final String autoCorrection) {
            this.typed = typed;
            this.typedKnown = typedKnown;
            this.suggestions = suggestions;
            this.autoCorrection = autoCorrection;
        }
    }

    // Scores are frequency buckets (1..127) minus penalties.
    private static final float COST_PENALTY = 35f;
    private static final float COMPLETION_PENALTY = 15f;
    private static final float COMPLETION_LENGTH_PENALTY = 1f;
    private static final int PERSONAL_FREQ = 100;
    // which letter was meant (see tools/context/TouchBench.java): how far fingers miss the middle of a key, in
    // key sizes, and natural logarithms of how likely things are
    private static final double INACCURACY = 0.22;
    private static final double PER_POINT = Math.log(10) / 18; // a frequency bucket
    private static final double UNKNOWN = -6;
    private static final double SURE_ENOUGH = 2;
    private static final int OTHER_LANGUAGE = 10;
    // Autocorrect only to reasonably common words (short words need even more common ones)...
    private static final int MIN_AUTOCORRECT_FREQ = 30;
    private static final int MIN_AUTOCORRECT_FREQ_SHORT = 55;
    // ...and change a word that IS in the dictionary only if it's uncommon and the fix is tiny
    // and lands on a much more common word ("im" → "I'm", "cant" → "can't"; "ill" stays).
    private static final int RARE_FREQ = 20;
    // Correct, but in none of the texts the dictionary was made from: a rare form of a word, a village.
    private static final int OBSCURE_FREQ = 1;
    private static final int KNOWN_WORD_MAX_FREQ = 70;
    // With context, the best word must beat the second best by this much (17 points = 10 times
    // likelier). Ukrainian has more look-alike endings, so be a bit more careful there.
    private static final float CONTEXT_MARGIN = 12f;
    private static final float CONTEXT_MARGIN_UK = 15f;
    private static final int KNOWN_WORD_MARGIN = 30;
    // Ukrainian words have so many real neighbours (сіни/сини, дише/лише) that silently turning one
    // into another takes overwhelming evidence. Anything less is left to ContextChecker's hint.
    private static final float REAL_WORD_MARGIN_UK = 70f;
    private static final float REAL_WORD_SCORE_UK = 60f;
    /**
     * Real words that are mostly something else without its apostrophe: id (I'd), ill (I'll). How far ahead the other
     * one has to be after the words before it: "Id " is I'd, but "my id", "the shell" and "user id" stay. Measured with
     * real sentences: at most 1 in 70 of the right ones is changed. Well, hell and were are too common for that.
     */
    private static final Map<String, Object[]> WITHOUT_APOSTROPHE = new HashMap<>();
    static {
        WITHOUT_APOSTROPHE.put("id", new Object[] {"i'd", 34f});
        WITHOUT_APOSTROPHE.put("ill", new Object[] {"i'll", 45f});
        WITHOUT_APOSTROPHE.put("wed", new Object[] {"we'd", 34f});
        WITHOUT_APOSTROPHE.put("shed", new Object[] {"she'd", 34f});
        WITHOUT_APOSTROPHE.put("shell", new Object[] {"she'll", 45f});
    }
    private static final int MIN_USES = 2;
    // from this length on a slip in a science word is corrected, however rare the word is
    private static final int LONG_SCIENCE = 7;
    private static final int LONG_SCIENCE_FREQ = 40;
    // of two words somebody may have stretched, this one isn't worth offering
    private static final int MUCH_RARER = 25;
    private static final int SLIP_MARGIN = 10;
    private static final float WITHOUT_ACCENTS = 25f;
    private static final float EVEN_ODDS = 0f;
    // a real word only gives way to two if it's uncommon and they're nearly 1000 times likelier
    private static final int SPLIT_MAX_FREQ = 60;
    private static final float SPLIT_MARGIN = 50f;
    // more than fit on the bar, because some may be left out
    private static final int COMPLETIONS = 16;
    // compounds: how many parts, how long and how common they have to be
    private static final int MAX_PARTS = 3;
    private static final int MIN_PART = 4;
    private static final int MIN_PART_FREQ = 30;
    private static final int MAX_PART_FREQ = 100;

    /** How much better (or worse) a word fits after the words already typed, in score points. */
    interface Context {
        float boost(String lowerWord);

        /** The same for the word after this one, or null if there's nothing to say about it. */
        default Context then(String lowerWord) {
            return null;
        }
    }

    private final String mLang;
    private final Locale mLocale;
    private final TrieDictionary mDict;
    private final CostModel mCosts;
    private final UserDictionary mUser;
    private final SpaceFinder mSpaces;
    private volatile WordCounts mCounts;
    // HE, SHE or NOBODY if you said so in the settings; -1 to learn it from what you write
    private volatile int mYou = -1;
    private volatile boolean mSwear;
    private volatile Science mScience; // null if you don't want any

    public Suggester(final String lang, final TrieDictionary dict, final UserDictionary user) {
        mLang = lang;
        mLocale = new Locale(lang);
        mDict = dict;
        mCosts = CostModel.forLanguage(lang, dict.mAlphabet);
        mUser = user;
        mSpaces = new SpaceFinder(this, dict, user);
    }

    public String getLanguage() {
        return mLang;
    }

    public UserDictionary getUserDictionary() {
        return mUser;
    }

    /** Your favourite words get a small head start; null for none. */
    void setWordCounts(final WordCounts counts) {
        mCounts = counts;
    }

    /** May the keyboard offer swear words? Typing them is always fine. */
    void setSwear(final boolean swear) {
        mSwear = swear;
    }

    /** Chemistry, physics and so on, on top of the ordinary words; null for none. */
    void setScience(final TrieDictionary words) {
        mScience = words == null ? null : new Science(mLang, words, mDict);
    }

    /** A word from chemistry, physics..., if you turned them on. */
    boolean isScience(final String lower) {
        final Science science = mScience;
        return science != null && science.isSpecial(lower);
    }

    /** 2,4,6- and the like: the word after it is part of a compound's name. */
    boolean isLocant(final String before) {
        final Science science = mScience;
        return science != null && science.isLocant(lower(before));
    }

    /** How much these words, lowercase, sound like science: 0 if not at all. See suggest(). */
    float scienceIn(final List<String> words) {
        final Science science = mScience;
        return science == null ? 0f : science.mood(words);
    }

    /** A word that's never offered, unless you added it yourself. */
    private boolean isUnwelcome(final String lower) {
        return ((!mSwear && Rude.isRude(lower, mLang)) || Rude.isHateful(lower, mLang)) && !mUser.containsLower(lower);
    }

    public static String normalizeApostrophes(final String s) {
        return s.replace('’', '\'').replace('ʼ', '\'');
    }

    private String lower(final String word) {
        return normalizeApostrophes(word).toLowerCase(mLocale);
    }

    /** Can this language's alphabet write the word at all? (Cyrillic words aren't Polish...) */
    public boolean canSpell(final String word) {
        return mDict.canSpell(lower(word));
    }

    /** Is this word spelled correctly (dictionary or personal words)? Case doesn't matter. */
    public boolean isKnown(final String word) {
        final String lower = lower(word);
        if (mUser.containsLower(lower) || frequency(word, lower) > 0) return true;
        final Science science = mScience;
        if (science != null && science.frequency(lower) > 0) return true;
        final int cut = Languages.elision(mLang, lower);
        return cut > 0 && isKnown(word.substring(cut));
    }

    /** aaaah, sooooo, ахахаха: written like that on purpose, so there's nothing to correct. */
    boolean isExpressive(final String word) {
        return isExpressiveLower(lower(word));
    }

    private boolean isExpressiveLower(final String lower) {
        return Expressive.isRepeated(lower) || Expressive.stretched(lower, mDict::frequency) != Expressive.NO;
    }

    /** Three in a row, but there's a much more common word with a neighbouring key instead: робиии → робити. */
    private boolean isSlipInRow(final String lower, final CostModel costs) {
        if (Expressive.stretched(lower, mDict::frequency) != Expressive.PROBABLY || !mDict.canSpell(lower)) return false;
        final String base = unstretched(lower);
        final int[] best = {0};
        mDict.fuzzy(lower, 1f, costs, (w, f, cost) -> {
            if (f > best[0] && Expressive.isSlipInRow(lower, w)) best[0] = f;
        });
        return best[0] >= MIN_AUTOCORRECT_FREQ && best[0] >= (base == null ? 0 : commonness(base)) + SLIP_MARGIN;
    }

    /** The word somebody stretched: soooo → so, cooool → cool; null if there's none. */
    String unstretched(final String lower) {
        final List<String> words = shorter(lower);
        return words.isEmpty() ? null : words.get(0);
    }

    /** All words it could be without the stretching, the most common one first. */
    private List<String> shorter(final String lower) {
        final List<String> out = new ArrayList<>();
        for (String w : Expressive.shorter(lower)) {
            if (!w.equals(lower) && (mUser.containsLower(w) || mDict.frequency(w) > OBSCURE_FREQ)) out.add(w);
        }
        Collections.sort(out, (a, b) -> commonness(b) - commonness(a));
        // cool, but not col
        out.removeIf(w -> commonness(w) < commonness(out.get(0)) - MUCH_RARER);
        return out;
    }

    private int commonness(final String lower) {
        return mUser.containsLower(lower) ? PERSONAL_FREQ : mDict.frequency(lower);
    }

    /** ахах: ахахах and ахахахах; таааак: так. Never corrects anything. */
    private Result expressive(final String typed, final String lower, final boolean known, final int maxSuggestions) {
        final List<String> words = new ArrayList<>();
        if (Expressive.isRepeated(lower)) {
            final String more = Expressive.longer(lower);
            if (more != null) words.add(more);
            if (more != null && Expressive.longer(more) != null) words.add(Expressive.longer(more));
        } else {
            words.addAll(shorter(lower));
        }
        for (String u : mUser.lowercaseWords()) {
            if (u.startsWith(lower) && !u.equals(lower) && !words.contains(u)) words.add(u);
        }
        final List<String> out = new ArrayList<>();
        for (String w : words) {
            if (out.size() < maxSuggestions && !isUnwelcome(w)) out.add(display(typed, w));
        }
        return new Result(typed, known, out, null);
    }

    /** The word list has no English possessives ("user's"): they're as good as the word itself. */
    private int frequency(final String typed, final String lower) {
        final int f = mDict.frequency(lower);
        // a village or a surname nobody writes about, and not even a capital letter: a typo
        if (f == OBSCURE_FREQ && mDict.isCapitalized(lower) && typed.equals(lower)) return 0;
        if (f == 0 && "en".equals(mLang) && lower.endsWith("'s")
                && mDict.frequency(lower.substring(0, lower.length() - 2)) > 0) {
            return KNOWN_WORD_MAX_FREQ;
        }
        return f == 0 && lastPart(lower, MAX_PARTS) > 0 ? OBSCURE_FREQ : f;
    }

    /**
     * Where the last part of a compound begins (Kinder|garten|tasche → 12), or 0 if it isn't one:
     * all parts have to be words, but not the little ones every sentence is full of.
     */
    private int lastPart(final String lower, final int parts) {
        final String[] links = Languages.linksOf(mLang);
        if (links == null || parts < 2) return 0;
        for (int i = MIN_PART; i <= lower.length() - MIN_PART; i++) {
            boolean head = false;
            for (String link : links) {
                final int end = i - link.length();
                if (end >= MIN_PART && lower.startsWith(link, end) && isPart(lower.substring(0, end))) {
                    head = true;
                    break;
                }
            }
            if (!head) continue;
            final String rest = lower.substring(i);
            if (isPart(rest)) return i;
            final int last = lastPart(rest, parts - 1);
            if (last > 0) return i + last;
        }
        return 0;
    }

    private boolean isPart(final String lower) {
        final int f = mDict.frequency(lower);
        return f >= MIN_PART_FREQ && f <= MAX_PART_FREQ;
    }

    /** Written with a capital letter: London, and in German Haus and Kindergartentasche. */
    private boolean isCapitalised(final String lower) {
        if (mDict.frequency(lower) > 0) return mDict.isCapitalized(lower);
        final int last = lastPart(lower, MAX_PARTS);
        return last > 0 && mDict.isCapitalized(lower.substring(last));
    }

    // ------------------------------------------------------------------ Ukrainian keys

    private static final String VOWELS_UK = "аеєиіїоуюя";
    // of two words, one has to be about 4 times as likely
    private static final float APOSTROPHE_LEAD = 10f;
    // what there was to learn from жо: the д is closer than the щ
    private static final float CLOSER = 20f;

    /**
     * The apostrophe has its own key, right next to є and ї. It only ever stands between a consonant and a vowel
     * (м'ясо), so in працю' and зна'ш it must have been one of those. And жо is до or що, the words before it tell.
     * @return the word that was meant, both if it could be either, null if it's nothing of this kind
     */
    private String[] ukrainianSlip(final String lower, final Context context) {
        if (mUser.containsLower(lower)) return null;
        if (lower.equals("жо")) {
            return mDict.frequency("до") + boost(context, "до") + CLOSER >= mDict.frequency("що") + boost(context, "що")
                    ? new String[] {"до"} : new String[] {"що"};
        }
        final int at = lower.indexOf('\'');
        final int n = lower.length();
        if (at < 1 || lower.indexOf('\'', at + 1) >= 0 || mDict.frequency(lower) > 0) return null;
        if (at < n - 1 && VOWELS_UK.indexOf(lower.charAt(at - 1)) < 0 && VOWELS_UK.indexOf(lower.charAt(at + 1)) >= 0) return null;
        final String e = lower.substring(0, at) + 'є' + lower.substring(at + 1);
        final String yi = lower.substring(0, at) + 'ї' + lower.substring(at + 1);
        final boolean hasE = mDict.frequency(e) > OBSCURE_FREQ, hasYi = mDict.frequency(yi) > OBSCURE_FREQ;
        if (!hasE || !hasYi) return hasE ? new String[] {e} : hasYi ? new String[] {yi} : null;
        final float ahead = mDict.frequency(e) + boost(context, e) - mDict.frequency(yi) - boost(context, yi);
        return ahead >= APOSTROPHE_LEAD ? new String[] {e} : ahead <= -APOSTROPHE_LEAD ? new String[] {yi}
                : ahead >= 0 ? new String[] {e, yi} : new String[] {yi, e};
    }

    // ------------------------------------------------------------------ he, she, it, they

    /** Who did it, as the past tense tells: він зробив, вона зробила, воно зробило, вони зробили. */
    static final int NOBODY = 0;
    static final int HE = 1;
    static final int SHE = 2;
    static final int IT = 3;
    static final int THEY = 4;
    // what's counted in the word counts: which of them you are when you write about yourself
    public static final String COUNTED_HE = "#he";
    public static final String COUNTED_SHE = "#she";
    private static final int YOU_AT_LEAST = 3;
    private static final int YOU_TIMES = 3;

    /**
     * Whose past tense this is: HE for зробив, SHE for зробила, IT for зробило, THEY for зробили. NOBODY if it's no
     * past tense, or if the other forms aren't words (сила isn't one). In Ukrainian it's the same for я, ти and він;
     * in Polish only for on, ona, ono, oni and one.
     */
    int pastOf(final String lower) {
        if ("pl".equals(mLang)) {
            final String[] endings = {"ła", "ło", "li", "ły", "ł"};
            final int[] who = {SHE, IT, THEY, THEY, HE};
            for (int i = 0; i < endings.length; i++) {
                if (!lower.endsWith(endings[i]) || lower.length() < endings[i].length() + 2) continue;
                String stem = lower.substring(0, lower.length() - endings[i].length());
                // miał, but mieli
                if (i == 2 && stem.endsWith("e") && !isInUse(stem + "ł")) stem = stem.substring(0, stem.length() - 1) + "a";
                final String they = stem.endsWith("a") && !isInUse(stem + "li") ? stem.substring(0, stem.length() - 1) + "eli"
                        : stem + "li";
                // siła, siły and sił are words too, but there's no sili
                return isInUse(stem + "ł") && isInUse(stem + "ła") && isInUse(they) && isInUse(stem + "ły") ? who[i] : NOBODY;
            }
            return NOBODY;
        }
        if (!"uk".equals(mLang)) return NOBODY;
        final boolean reflexive = lower.length() > 5 && (lower.endsWith("ся") || lower.endsWith("сь"));
        final String w = reflexive ? lower.substring(0, lower.length() - 2) : lower;
        final String[] stems;
        final int who;
        if (w.endsWith("в")) {
            who = HE;
            // зробив, зробила; пішов, пішла
            stems = w.endsWith("ов") ? new String[] {w.substring(0, w.length() - 1), w.substring(0, w.length() - 2)}
                    : new String[] {w.substring(0, w.length() - 1)};
        } else if (w.endsWith("ла") || w.endsWith("ло") || w.endsWith("ли")) {
            who = w.endsWith("ла") ? SHE : w.endsWith("ло") ? IT : THEY;
            stems = new String[] {w.substring(0, w.length() - 2)};
        } else {
            return NOBODY;
        }
        for (String stem : stems) {
            if (stem.length() < 2) continue;
            final boolean he = inUse(stem + "в", reflexive) || inUse(stem + "ов", reflexive);
            if (he && inUse(stem + "ла", reflexive) && inUse(stem + "ли", reflexive)) return who;
        }
        return NOBODY;
    }

    private boolean inUse(final String w, final boolean reflexive) {
        return reflexive ? isInUse(w + "ся") || isInUse(w + "сь") : isInUse(w);
    }

    // я не зробив, я вже зробила: still about yourself
    private static final List<String> BETWEEN_I = Arrays.asList("не", "вже", "теж", "також", "ще", "щойно", "тільки",
            "лише", "просто", "справді", "нарешті", "навіть", "завжди", "ніколи", "тоді", "вчора", "сьогодні", "сам", "сама");

    /** You told the settings: HE, SHE, or NOBODY (they); -1 to learn it from what you write. */
    void setYou(final int who) {
        mYou = who;
    }

    /**
     * Is this somebody writing about themselves, after these two words (null if there are none)? Polish: zrobiłem,
     * zrobiłam; Ukrainian: я зробив, я вже зробила. HE, SHE, or NOBODY if it doesn't say.
     */
    int selfOf(final String before, final String last, final String lower) {
        return selfOf(lower, "я".equals(last) || ("я".equals(before) && BETWEEN_I.contains(last)));
    }

    int selfOf(final String lower, final boolean afterI) {
        if ("pl".equals(mLang)) {
            for (String[] p : new String[][] {{"łem", "łam"}, {"łbym", "łabym"}}) {
                for (int g = 0; g < 2; g++) {
                    if (!lower.endsWith(p[g]) || lower.length() < p[g].length() + 2) continue;
                    final String stem = lower.substring(0, lower.length() - p[g].length());
                    if (isInUse(stem + p[1 - g]) && isInUse(lower)) return g == 0 ? HE : SHE;
                }
            }
            return NOBODY;
        }
        if (!"uk".equals(mLang) || !afterI) return NOBODY;
        final int past = pastOf(lower);
        if (past == HE || past == SHE) return past;
        // я радий, я рада; я сам, я сама
        if (lower.length() > 3 && lower.endsWith("ий") && isInUse(lower.substring(0, lower.length() - 2) + "а")) return HE;
        if (lower.length() > 3 && lower.endsWith("а") && isInUse(lower.substring(0, lower.length() - 1) + "ий")) return SHE;
        if (lower.equals("сам")) return HE;
        if (lower.equals("сама")) return SHE;
        return NOBODY;
    }

    /** HE or SHE, once it's clear from what you wrote about yourself; NOBODY until then. */
    int you() {
        if (mYou >= 0) return mYou;
        final WordCounts counts = mCounts;
        if (counts == null) return NOBODY;
        final int he = counts.count(COUNTED_HE);
        final int she = counts.count(COUNTED_SHE);
        if (he >= YOU_AT_LEAST && he >= YOU_TIMES * she) return HE;
        if (she >= YOU_AT_LEAST && she >= YOU_TIMES * he) return SHE;
        return NOBODY;
    }

    /** Your own form of the past (zrobiłem for him, zrobiłam for her): HE or SHE, NOBODY if it's not one. */
    int ownPastOf(final String lower) {
        return "pl".equals(mLang) ? selfOf(lower, true) : NOBODY;
    }

    // ------------------------------------------------------------------ between two keys

    /**
     * Which letter was meant with this touch, after these ones? The one that was hit, unless it was close to
     * the border and only the other one makes sense: "wr" and "we" are both possible, but "we" is a lot more
     * likely, so the r has to be hit properly.
     *
     * @param others your other languages with the same letters: what's fine there isn't touched either
     */
    char meant(final String prefix, final Touch touch, final List<Suggester> others) {
        final char[] letters = new char[touch.near.length + 1];
        letters[0] = touch.typed;
        System.arraycopy(touch.near, 0, letters, 1, touch.near.length);
        final int[] most = next(prefix, letters);
        for (Suggester other : others) {
            final int[] there = other.next(prefix, letters);
            for (int i = 0; i < most.length; i++) most[i] = Math.max(most[i], there[i] - OTHER_LANGUAGE);
        }
        int top = 0;
        for (int f : most) top = Math.max(top, f);
        if (top == 0) return touch.typed; // no word starts like that: a name, or something new
        char best = touch.typed;
        double score = likely(most[0], top, touch.own) + SURE_ENOUGH;
        for (int i = 1; i < letters.length; i++) {
            final double s = likely(most[i], top, touch.distances[i - 1]);
            if (s <= score) continue;
            score = s;
            best = letters[i];
        }
        return best;
    }

    private static double likely(final int frequency, final int top, final float distance) {
        final double word = frequency == 0 ? UNKNOWN : Math.max(UNKNOWN, (frequency - top) * PER_POINT);
        return word - distance / (2 * INACCURACY * INACCURACY);
    }

    /** For each letter, how frequent the words are that go on with it; 0 if there are none. */
    private int[] next(final String prefix, final char[] letters) {
        final int[] out = mDict.next(prefix, letters);
        final Science science = mScience;
        if (science != null) {
            final int[] there = science.words().next(prefix, letters);
            for (int i = 0; i < out.length; i++) out[i] = Math.max(out[i], there[i]);
        }
        final char more = Expressive.next(prefix);
        for (int i = 0; i < letters.length; i++) {
            if (letters[i] == more) out[i] = Math.max(out[i], PERSONAL_FREQ);
        }
        for (String w : mUser.lowercaseWords()) {
            if (w.length() <= prefix.length() || !w.startsWith(prefix)) continue;
            for (int i = 0; i < letters.length; i++) {
                if (letters[i] == w.charAt(prefix.length())) out[i] = Math.max(out[i], PERSONAL_FREQ);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ for ContextChecker

    /** How common the word is in the texts: the dictionary's frequency bucket, 0 if it isn't there. */
    int bucket(final String lower) {
        return mDict.frequency(lower);
    }

    /** Is it a word the texts had, too, so that there are statistics about it? */
    boolean isInUse(final String lower) {
        return mDict.frequency(lower) > OBSCURE_FREQ;
    }

    boolean isPersonal(final String lower) {
        return mUser.containsLower(lower);
    }

    /** Words in use within {@code maxCost} of this one, itself included. */
    void slips(final String lower, final float maxCost, final TrieDictionary.Collector out) {
        if (!mDict.canSpell(lower)) return;
        mDict.fuzzy(lower, maxCost, mCosts, (w, f, cost) -> {
            if (f > OBSCURE_FREQ) out.add(w, f, cost);
        });
    }

    float slipCost(final String typed, final String word) {
        return mCosts.distance(word, typed, 3f);
    }

    /** How much of the word is a little one that leans on the rest: 2 for l'homme, mostly 0. */
    int elision(final String word) {
        final String lower = lower(word);
        return mUser.containsLower(lower) || mDict.frequency(lower) > 0 ? 0 : Languages.elision(mLang, lower);
    }

    /** London, but not I'm, and nothing in German, where every noun has a capital letter. */
    boolean isName(final String lower) {
        return mDict.isCapitalized(lower) && !lower.startsWith("i'") && !lower.equals("i") && !"de".equals(mLang);
    }

    /** Hints never propose names (all nouns look like one in German), and don't put a swear word in your mouth. */
    boolean canBeHinted(final String lower) {
        if (isName(lower)) return false;
        return !isUnwelcome(lower);
    }

    private static float maxCostFor(final int length) {
        if (length <= 1) return 0f;
        if (length <= 3) return 1f;
        if (length <= 6) return 1.5f;
        return 2f;
    }

    private float autoCorrectMaxCost(final int length) {
        if ("uk".equals(mLang)) {
            // The Ukrainian word list is thinner, so only fix obvious slips there.
            return length <= 6 ? 0.6f : 1f;
        }
        // short words: a neighbouring key, swapped letters (teh → the), a doubled letter
        if (length <= 5) return 0.75f;
        // longer words: one real mistake plus a small one
        return 1.3f;
    }

    public Result suggest(final String typed, final int maxSuggestions) {
        return suggest(typed, maxSuggestions, null);
    }

    /** @param context prefers words that fit what's already written, or null to judge the word alone */
    Result suggest(final String typed, final int maxSuggestions, final Context context) {
        return suggest(typed, maxSuggestions, context, null);
    }

    /** @param touches where each letter was touched, or null; single ones may be null, too */
    Result suggest(final String typed, final int maxSuggestions, final Context context, final Touch[] touches) {
        return suggest(typed, maxSuggestions, context, touches, 0f);
    }

    /** @param mood how much the text so far is about science, from scienceIn() */
    Result suggest(final String typed, final int maxSuggestions, final Context context, final Touch[] touches, final float mood) {
        final Result r = suggestAny(typed, maxSuggestions, context, touches, mood);
        final Science science = mScience;
        if (science != null) {
            final Set<String> special = new HashSet<>();
            for (String s : r.suggestions) if (science.isSpecial(lower(s))) special.add(s);
            r.science = special;
        }
        return r;
    }

    private Result suggestAny(final String typed, final int maxSuggestions, final Context context, final Touch[] touches,
            final float mood) {
        final CostModel costs = mCosts.touched(touches);
        final Result r = suggest(typed, maxSuggestions, context, false, costs, mood);
        final String stops = typed == null ? null : Languages.withFullStops(mLang, lower(typed));
        if (stops != null && !mUser.containsLower(lower(typed))) {
            final List<String> out = new ArrayList<>(r.suggestions);
            out.add(0, display(typed, stops));
            if (out.size() > maxSuggestions) out.remove(out.size() - 1);
            return new Result(typed, false, out, display(typed, stops));
        }
        final String lonely = typed == null || typed.length() != 1 ? null : Languages.lonelyNeighbour(mLang, lower(typed));
        if (lonely != null && !mUser.containsLower(lower(typed))) {
            final List<String> out = new ArrayList<>(r.suggestions);
            out.remove(display(typed, lonely));
            out.add(0, display(typed, lonely));
            if (out.size() > maxSuggestions) out.remove(out.size() - 1);
            return new Result(typed, false, out, display(typed, lonely));
        }
        final String[] slip = typed == null || !"uk".equals(mLang) ? null : ukrainianSlip(lower(typed), context);
        if (slip != null) {
            final List<String> out = new ArrayList<>(r.suggestions);
            for (int i = slip.length - 1; i >= 0; i--) {
                out.remove(display(typed, slip[i]));
                out.add(0, display(typed, slip[i]));
            }
            while (out.size() > maxSuggestions) out.remove(out.size() - 1);
            // моє or мої? if the words before don't tell, both are there to choose from
            return new Result(typed, false, out, slip.length == 1 ? display(typed, slip[0]) : null);
        }
        if (typed != null && lower(typed).equals("ps") && !mUser.containsLower("ps")) {
            final List<String> out = new ArrayList<>(r.suggestions);
            out.add(0, "P.S.");
            if (out.size() > maxSuggestions) out.remove(out.size() - 1);
            // with small letters it could be a command, with capitals a console: there it's only offered
            return new Result(typed, r.typedKnown, out, typed.equals("Ps") ? "P.S." : null);
        }
        final int end = typed == null ? 0 : typed.length() - 1;
        if (r.autoCorrection == null || end < 1 || lower(typed).charAt(end) != '\'') return r;
        // the end of a 'quotation', or an apostrophe in the wrong place (dont' → don't)?
        final String bare = typed.substring(0, end);
        if (r.autoCorrection.indexOf('\'') >= 0 && lower(bare).indexOf('\'') < 0) return r;
        String fix = null;
        if (!isKnown(bare)) {
            if (r.autoCorrection.startsWith(bare)) return r; // ' is next to є: сво' → своє
            fix = suggest(bare, maxSuggestions, context, false, costs.part(0, end), mood).autoCorrection;
            if (fix != null) fix += typed.charAt(end);
        }
        return new Result(typed, r.typedKnown, r.suggestions, fix);
    }

    /** @param leaning there's a l' or d' before it, so it can only start with a vowel or an h */
    private Result suggest(final String typed, final int maxSuggestions, final Context context, final boolean leaning,
            final CostModel costs, final float mood) {
        if (typed == null || typed.isEmpty() || typed.length() > TrieDictionary.MAX_WORD) return Result.EMPTY;
        final String lower = lower(typed);
        final boolean personal = mUser.containsLower(lower);
        final int cut = elision(typed);
        if (cut > 0) { // l'hmme: the l' is fine, look at the rest
            final String little = typed.substring(0, cut);
            final Context after = context == null ? null : context.then(lower.substring(0, cut));
            final Result r = suggest(typed.substring(cut), maxSuggestions, after, true, costs.part(cut, typed.length()), mood);
            final List<String> whole = new ArrayList<>();
            for (String s : r.suggestions) whole.add(little + s);
            return new Result(typed, r.typedKnown, whole, r.autoCorrection == null ? null : little + r.autoCorrection);
        }
        final WordCounts counts = mCounts;
        int freq = personal ? PERSONAL_FREQ : frequency(typed, lower);
        // a word you've used before isn't a typo, however rare it is
        if (freq > 0 && counts != null && counts.count(lower) >= MIN_USES) freq = Math.max(freq, KNOWN_WORD_MAX_FREQ);
        // n'avais, l'a: rare as a whole, but made of two fine words
        if (freq > 0 && Languages.elision(mLang, lower) > 0) freq = Math.max(freq, KNOWN_WORD_MAX_FREQ);
        // and nobody swears by accident
        if (freq > 0 && Rude.isRude(lower, mLang)) freq = Math.max(freq, KNOWN_WORD_MAX_FREQ);
        final Science science = mScience;
        // enthalpy isn't a typo either, and mole isn't more
        if (science != null && (freq == 0 ? science.frequency(lower) > 0 : science.isSpecial(lower))) {
            freq = Math.max(freq, KNOWN_WORD_MAX_FREQ);
        }
        final int typedFreq = freq;
        // but a Kukuck is a Kukuck
        if (!(typedFreq > 0 && isCapitalised(lower)) && isExpressiveLower(lower)
                && !isSlipInRow(lower, costs)) {
            return expressive(typed, lower, typedFreq > 0, maxSuggestions);
        }

        final Map<String, Float> scores = new HashMap<>();
        final Map<String, Float> correctionCost = new HashMap<>();
        final Map<String, Integer> correctionFreq = new HashMap<>();
        final float maxCost = maxCostFor(lower.length());

        if (mDict.canSpell(lower)) {
            if (maxCost > 0f) {
                mDict.fuzzy(lower, maxCost, costs, (w, f, cost) -> {
                    if (w.equals(lower)) return;
                    offer(scores, w, f - COST_PENALTY * cost + boost(context, w) + favour(counts, w, f));
                    final Float old = correctionCost.get(w);
                    if (old == null || cost < old) {
                        correctionCost.put(w, cost);
                        correctionFreq.put(w, f);
                    }
                });
            }
            mDict.completions(lower, COMPLETIONS, (w, f, cost) -> {
                if (w.equals(lower)) return;
                offer(scores, w, f - COMPLETION_PENALTY - COMPLETION_LENGTH_PENALTY * (w.length() - lower.length())
                        + boost(context, w) + favour(counts, w, f));
            });
            if (counts != null) {
                for (String w : counts.startingWith(lower)) {
                    final int f = Math.max(mDict.frequency(w), science == null ? 0 : science.frequency(w));
                    if (f > 0) {
                        offer(scores, w, f - COMPLETION_PENALTY - COMPLETION_LENGTH_PENALTY * (w.length() - lower.length())
                                + boost(context, w) + favour(counts, w, f));
                    }
                }
            }
        }

        if (science != null && mDict.canSpell(lower)) {
            final TrieDictionary.Collector more = (w, f, cost) -> {
                if (w.equals(lower)) return;
                offer(scores, w, f - COMPLETION_PENALTY - COMPLETION_LENGTH_PENALTY * (w.length() - lower.length())
                        + mood + favour(counts, w, f));
            };
            science.completions(lower, COMPLETIONS, more);
            if (maxCost > 0f) {
                science.words().fuzzy(lower, maxCost, costs, (w, f, cost) -> {
                    if (w.equals(lower)) return;
                    // long words don't look alike by chance, so rare ones are fine, too
                    final int common = lower.length() >= LONG_SCIENCE ? Math.max(f, LONG_SCIENCE_FREQ) : f;
                    offer(scores, w, common - COST_PENALTY * cost + mood + favour(counts, w, f));
                    final Float old = correctionCost.get(w);
                    if (old == null || cost < old) correctionCost.put(w, cost);
                    final Integer before = correctionFreq.get(w);
                    if (before == null || common > before) correctionFreq.put(w, common);
                });
            }
        }

        if (typedFreq == 0) {
            for (String w : Languages.notSpelledOut(mLang, lower)) {
                final int f = mDict.frequency(w);
                if (f == 0) continue;
                offer(scores, w, f + WITHOUT_ACCENTS + boost(context, w) + favour(counts, w, f));
                correctionCost.put(w, 0f);
                correctionFreq.put(w, f);
            }
        }

        for (String u : mUser.lowercaseWords()) {
            if (u.equals(lower)) continue;
            if (u.startsWith(lower)) {
                offer(scores, u, PERSONAL_FREQ - COMPLETION_PENALTY);
            } else if (maxCost > 0f) {
                final float c = costs.distance(u, lower, maxCost);
                if (c <= maxCost) {
                    offer(scores, u, PERSONAL_FREQ - COST_PENALTY * c);
                    correctionCost.put(u, c);
                    correctionFreq.put(u, PERSONAL_FREQ);
                }
            }
        }

        if (leaning) {
            scores.keySet().removeIf(w -> !Languages.canLean(w));
            correctionCost.keySet().retainAll(scores.keySet());
        }

        final SpaceFinder.Split split = leaning ? null : typedFreq == 0
                ? mSpaces.find(lower, context, bestCorrection(lower, scores, correctionCost, correctionFreq), costs)
                : splitRealWord(typed, lower, typedFreq, context, costs);
        final String twoWords = split == null || split.sureness < SpaceFinder.WORTH_OFFERING || isUnwelcome(split, lower)
                ? null : display(typed, split);

        final List<Map.Entry<String, Float>> ranked = new ArrayList<>(scores.entrySet());
        Collections.sort(ranked, (a, b) -> {
            final int byScore = Float.compare(b.getValue(), a.getValue());
            return byScore != 0 ? byScore : a.getKey().compareTo(b.getKey());
        });
        final List<String> out = new ArrayList<>();
        for (int i = 0; i < ranked.size() && out.size() < maxSuggestions; i++) {
            if (!isUnwelcome(ranked.get(i).getKey())) out.add(display(typed, ranked.get(i).getKey()));
        }
        if (mood > 0f && !out.isEmpty() && out.size() == maxSuggestions) keepOneForScience(typed, lower, ranked, out);
        if (twoWords != null && maxSuggestions > 0) {
            // there's room for two on the bar
            out.add(split.sureness >= EVEN_ODDS || out.isEmpty() ? 0 : 1, twoWords);
            if (out.size() > maxSuggestions) out.remove(out.size() - 1);
        }

        String auto = null;
        if (!personal && lower.length() >= 2) {
            final String best;
            if (split != null && split.sureness >= SpaceFinder.POSSIBLE) {
                // one word would only be the second best guess
                best = null;
                if (twoWords != null && split.sureness >= SpaceFinder.SURE) auto = twoWords;
            } else if (typedFreq == 0) {
                final String winner = pickClearWinner(lower, 0f, scores, correctionCost, correctionFreq);
                // blabla isn't Balboa, but anfanf is Anfang
                best = winner != null && Expressive.isTwice(lower) && (isInUse(lower.substring(lower.length() / 2))
                        || Expressive.onlyDifference(lower, winner) < 0) ? null : winner;
            } else if (typedFreq > 0 && context != null && "uk".equals(mLang)) {
                best = typedFreq >= KNOWN_WORD_MAX_FREQ ? null : pickClearWinner(lower,
                        Math.max(REAL_WORD_SCORE_UK, typedFreq + context.boost(lower) + REAL_WORD_MARGIN_UK),
                        scores, correctionCost, correctionFreq);
            } else {
                best = typedFreq == OBSCURE_FREQ ? null
                        : pickForKnownWord(lower, typedFreq, scores, correctionCost, correctionFreq);
            }
            // If it was meant to be a swear word, leave it as it is: any other word would be wrong.
            if (best != null && !isUnwelcome(best)) auto = display(typed, best);
        }
        final Object[] other = auto != null || personal || context == null || !"en".equals(mLang) || typed.equals("Wed") ? null
                : WITHOUT_APOSTROPHE.get(lower);
        if (other != null) {
            final String w = (String) other[0];
            if (mDict.frequency(w) + context.boost(w) - mDict.frequency(lower) - context.boost(lower) >= (Float) other[1]) {
                auto = display(typed, w);
                out.remove(auto);
                out.add(0, auto);
                if (out.size() > maxSuggestions) out.remove(out.size() - 1);
            }
        }
        if (auto == null && typedFreq > 0 && typed.equals(lower) && isCapitalised(lower)
                && (lower.length() >= ("de".equals(mLang) ? 3 : 4) || ("en".equals(mLang) && (lower.equals("i") || lower.startsWith("i'"))))) {
            // a name typed in lowercase: london → London
            auto = display(typed, lower);
            out.remove(auto);
            out.add(0, auto);
            if (out.size() > maxSuggestions) out.remove(out.size() - 1);
        }
        return new Result(typed, typedFreq > 0, out, auto);
    }

    /** In a text about science one of the suggestions is a science word, if there's one that begins like that. */
    private void keepOneForScience(final String typed, final String lower, final List<Map.Entry<String, Float>> ranked,
            final List<String> out) {
        for (String s : out.subList(0, Math.max(1, out.size() - 1))) {
            if (isScience(lower(s)) && lower(s).startsWith(lower)) return;
        }
        for (Map.Entry<String, Float> e : ranked) {
            final String w = e.getKey();
            // after three letters almost anything could follow
            if (w.startsWith(lower) && isScience(w) && !isUnwelcome(w)
                    && (lower.length() > 3 || mScience.frequency(w) >= MIN_AUTOCORRECT_FREQ)) {
                // the last one that's visible: callers ask for one more than they show
                out.set(Math.max(0, out.size() - 2), display(typed, w));
                return;
            }
        }
    }

    /**
     * For a word that exists but is uncommon. Changing a right word silently is the worst thing to do, so
     * either a mark was forgotten (cant → can't), or it's a really rare one next to a really common one.
     * Accents and apostrophes were typed on purpose and stay (creó isn't creo).
     */
    private String pickForKnownWord(final String lower, final int typedFreq, final Map<String, Float> scores,
            final Map<String, Float> correctionCost, final Map<String, Integer> correctionFreq) {
        String best = null;
        float bestScore = -Float.MAX_VALUE;
        for (Map.Entry<String, Float> e : correctionCost.entrySet()) {
            final String w = e.getKey();
            final float cost = e.getValue();
            final int f = correctionFreq.get(w);
            final int minFreq = lower.length() <= 3 ? MIN_AUTOCORRECT_FREQ_SHORT : MIN_AUTOCORRECT_FREQ;
            if (ContextChecker.isForgotten(mLang, w, lower) || (lower.indexOf('\'') >= 0 && w.indexOf('\'') < 0)) continue;
            final boolean ok;
            if (typedFreq < RARE_FREQ) {
                ok = cost <= autoCorrectMaxCost(lower.length()) && f >= minFreq
                        && f >= typedFreq + KNOWN_WORD_MARGIN;
            } else if (typedFreq < KNOWN_WORD_MAX_FREQ) {
                ok = ContextChecker.isForgotten(mLang, lower, w) && f >= minFreq && f >= typedFreq + KNOWN_WORD_MARGIN;
            } else {
                ok = false;
            }
            final float s = scores.get(w);
            if (ok && s > bestScore) {
                best = w;
                bestScore = s;
            }
        }
        return best;
    }

    /**
     * For a typo: the word it's most likely meant to be, but only when that one clearly wins. In
     * doubt the typo stays: it's easier to notice than a wrong word that looks fine. The words
     * before it, if there's a context model, make for more and better fixes.
     */
    private String pickClearWinner(final String lower, final float minScore, final Map<String, Float> scores,
            final Map<String, Float> correctionCost, final Map<String, Integer> correctionFreq) {
        final float maxCost = maxAutoCorrectCost(lower);
        final Map<String, Float> able = new HashMap<>();
        String best = null;
        float bestScore = -Float.MAX_VALUE;
        for (Map.Entry<String, Float> e : correctionCost.entrySet()) {
            final String w = e.getKey();
            if (e.getValue() > maxCost || correctionFreq.get(w) < MIN_AUTOCORRECT_FREQ) continue;
            // just the accents are missing (prilis → příliš): that's no slip, that's how people type
            final float s = scores.get(w) + (isWithoutAccents(lower, w) ? WITHOUT_ACCENTS : 0f);
            able.put(w, s);
            if (s > bestScore) {
                bestScore = s;
                best = w;
            }
        }
        // entalpja: an a was typed, so it's entalpia, not entalpią. For ordinary words the ones before decide that
        final boolean exact = best != null && isScience(best);
        float secondScore = -Float.MAX_VALUE;
        for (Map.Entry<String, Float> e : able.entrySet()) {
            final String w = e.getKey();
            if (!w.equals(best) && !(exact && isWithoutAccents(best, w))) secondScore = Math.max(secondScore, e.getValue());
        }
        final float margin = "uk".equals(mLang) ? CONTEXT_MARGIN_UK : CONTEXT_MARGIN;
        return bestScore >= minScore && bestScore - secondScore >= margin ? best : null;
    }

    /**
     * "isa", "togo" and "żenie" are words, or names, but hardly ever the ones that were meant. Only
     * when both halves are typed right and the sentence speaks for them.
     */
    private SpaceFinder.Split splitRealWord(final String typed, final String lower, final int typedFreq, final Context context,
            final CostModel costs) {
        // with a capital letter it's probably a name: Mary isn't mar y
        if (context == null || typedFreq >= SPLIT_MAX_FREQ || !typed.equals(lower)) return null;
        final float own = typedFreq + context.boost(lower);
        final SpaceFinder.Split s = mSpaces.find(lower, context, own, costs);
        return s != null && s.typos == 0 && lower.startsWith(s.left) && lower.endsWith(s.right) && s.score - own >= SPLIT_MARGIN ? s : null;
    }

    /** The score of the best single word this could be, by the same rules as above. */
    private static float bestCorrection(final String lower, final Map<String, Float> scores,
            final Map<String, Float> correctionCost, final Map<String, Integer> correctionFreq) {
        final float maxCost = maxAutoCorrectCost(lower);
        float best = -Float.MAX_VALUE;
        for (Map.Entry<String, Float> e : correctionCost.entrySet()) {
            final String w = e.getKey();
            if (e.getValue() > maxCost || correctionFreq.get(w) < MIN_AUTOCORRECT_FREQ) continue;
            best = Math.max(best, scores.get(w) + (isWithoutAccents(lower, w) ? WITHOUT_ACCENTS : 0f));
        }
        return best;
    }

    private static float maxAutoCorrectCost(final String lower) {
        return lower.length() <= 5 ? 1f : 1.3f;
    }

    /** The word without its accents and apostrophes? (prilis, cest, dont) */
    static boolean isWithoutAccents(final String typed, final String word) {
        int i = 0;
        for (int k = 0; k < word.length(); k++) {
            final char c = word.charAt(k);
            if (i < typed.length() && (typed.charAt(i) == c || typed.charAt(i) == CostModel.plain(c))) {
                i++;
            } else if (c != '\'') {
                return false;
            }
        }
        return i == typed.length();
    }

    private static float boost(final Context context, final String w) {
        return context == null ? 0f : context.boost(w);
    }

    private static float favour(final WordCounts counts, final String w, final int frequency) {
        return counts == null ? 0f : counts.boost(w, frequency);
    }

    private static void offer(final Map<String, Float> scores, final String w, final float score) {
        final Float old = scores.get(w);
        if (old == null || score > old) scores.put(w, score);
    }

    /** Lowercase dictionary word → what to show, following the typed word's capitalisation. */
    String display(final String typed, final String lowerWord) {
        final String original = mUser.originalOf(lowerWord);
        String base = original != null ? original : lowerWord;
        if (original == null && isCapitalised(lowerWord)) {
            base = base.substring(0, 1).toUpperCase(mLocale) + base.substring(1);
        }
        if (typed.length() > 1 && isAllUpper(typed)) return base.toUpperCase(mLocale);
        if (Character.isUpperCase(typed.codePointAt(0))) {
            return base.substring(0, 1).toUpperCase(mLocale) + base.substring(1);
        }
        return base;
    }

    private String display(final String typed, final SpaceFinder.Split s) {
        return display(typed.substring(0, s.leftEnd), s.left) + ' ' + display(typed.substring(s.rightStart), s.right);
    }

    /** Never put a swear word in your mouth, but if that's what you typed, it's fine. */
    private boolean isUnwelcome(final SpaceFinder.Split s, final String lower) {
        return (isUnwelcome(s.left) && !lower.startsWith(s.left)) || (isUnwelcome(s.right) && !lower.endsWith(s.right));
    }

    private static boolean isAllUpper(final String s) {
        boolean sawLetter = false;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isLetter(c)) {
                sawLetter = true;
                if (!Character.isUpperCase(c)) return false;
            }
        }
        return sawLetter;
    }
}
