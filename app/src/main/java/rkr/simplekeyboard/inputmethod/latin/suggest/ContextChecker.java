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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds words that are spelled correctly but don't fit their neighbours ("one if the" → "one of
 * the"). For every word it tries the real words that are one small slip away (a neighbouring key,
 * a missing diacritic or apostrophe, one letter too many or too few) and asks the
 * {@link ContextModel} whether one of them fits this spot MUCH better than what was typed.
 *
 * It only ever suggests: most words are typed right, so changing them silently would do more
 * harm than good. Pure Java, unit tested.
 */
public final class ContextChecker {

    /** "typed", found at start..end of the checked text, was probably meant to be "suggestion". */
    public static final class Hint {
        public final String typed;
        public final String suggestion;
        public final int start;
        public final int end;
        /** How far over the threshold it is (log10 of how many times likelier than what was typed). */
        public final float score;

        Hint(final String typed, final String suggestion, final int start, final int end, final float score) {
            this.typed = typed;
            this.suggestion = suggestion;
            this.start = start;
            this.end = end;
            this.score = score;
        }
    }

    // The other word has to be this much likelier (log10) than the typed one: 100 times with a
    // neighbour on both sides, 300 times while the next word isn't there yet. Bigger slips
    // (a wrong letter that isn't even near the right key) have to earn more. Tuned with
    // tools/context/ContextBench.java; the README says what that means in practice.
    static float THRESHOLD = 2f;
    static float THRESHOLD_EARLY = 2.5f;
    // With the endings model more words look a bit odd, so a hint needs a bit more.
    private static final float THRESHOLD_GRAMMAR = 0.4f;
    // A real word is changed by itself only if the other one is this much over the threshold, once the next word
    // is there too: 10 000 times likelier. Measured with tools/context/SureBench.java on everyday sentences: a right
    // word gets changed less than once in 10 000 words, and every fifth slip like "that us the" is put right.
    static final float SURE = 2f;
    private static final float SLIP_COST = 2.5f;
    private static final float MAX_COST = 1f;
    // Skipping a long-press (ze → że, і → ї) is easy and common, so it needs less proof. A skipped
    // apostrophe just isn't held against the word: its/it's and were/we're are both too common.
    private static final float FORGOTTEN_COST = -1f;
    private static final float FORGOTTEN_APOSTROPHE_COST = 0f;
    private static final float MAX_COST_ONE_LETTER = 0.6f;
    // mixing up your/you're is far more common than any slip of the finger
    private static final float CONFUSED_COST = 0.4f;
    // One log10 step in the dictionary's 1..127 frequency buckets, see tools/build_dict.py.
    private static final float POINTS_PER_LOG10 = 17f;
    private static final float MAX_BOOST = 40f;
    private static final float MAX_BOOST_AROUND = 60f;
    // the endings come on top: a word that fits perfectly shouldn't lose its lead to one that only fits a bit
    private static final float MAX_GRAMMAR_BOOST = 15f;
    // How much the endings count next to the words (GrammarModel), while typing and for hints. Tuned with
    // tools/context/ContextBench.java, SureBench.java and SecondLookBench.java.
    static float sGrammarTyping = 0.3f;
    static float sGrammarHints = 0.3f;
    // він ... зробив, вона ... зробила: who the past tense is about, if a word not long before says so. And in Polish
    // zrobiłem or zrobiłam, depending on who you are. Tuned with tools/context/PastBench.java.
    static float sSubjectPoints = 20f;
    static float sYouPoints = 20f;
    private static final int SUBJECT_REACH = 5;
    private static final Map<String, Map<String, Integer>> SUBJECTS = new HashMap<>();
    static {
        final Map<String, Integer> uk = new HashMap<>();
        uk.put("він", Suggester.HE);
        uk.put("вона", Suggester.SHE);
        uk.put("воно", Suggester.IT);
        uk.put("вони", Suggester.THEY);
        uk.put("ми", Suggester.THEY);
        uk.put("ви", Suggester.THEY);
        uk.put("я", Suggester.NOBODY); // you: see Suggester.you()
        uk.put("ти", Suggester.NOBODY); // somebody, but who?
        SUBJECTS.put("uk", uk);
        final Map<String, Integer> pl = new HashMap<>();
        pl.put("on", Suggester.HE);
        pl.put("ona", Suggester.SHE);
        pl.put("ono", Suggester.IT);
        pl.put("oni", Suggester.THEY);
        pl.put("one", Suggester.THEY);
        SUBJECTS.put("pl", pl);
    }
    // ...unless there's another one, or more than one: вона і мама прийшли
    private static final List<String> AND = Arrays.asList("і", "й", "та", "або", "чи", "i", "oraz", "albo", "lub");

    // Not slips of the finger but easy to mix up, and too far apart for the slip search.
    private static final String[][] CONFUSED_EN = {
        {"your", "you're"}, {"their", "there"}, {"their", "they're"}, {"there", "they're"},
        {"whose", "who's"}, {"to", "too"}, {"then", "than"},
    };
    // Keys next to each other that make another word everybody uses. They happen all the time, and the sentence
    // nearly always tells, so they need less proof than other slips (0.6). See the README for what that means.
    private static final Map<String, Float> CLOSE_EN = new HashMap<>();
    static {
        CLOSE_EN.put("if of", 0.2f);
        CLOSE_EN.put("of if", -0.2f);
        CLOSE_EN.put("is us", -0.2f);
        CLOSE_EN.put("us is", 0f);
        CLOSE_EN.put("in on", 0f);
        CLOSE_EN.put("on in", 0.2f);
    }
    private static final String[][] CONFUSED_FR = {
        {"ces", "c'est"}, {"ses", "c'est"}, {"ces", "s'est"}, {"ses", "s'est"},
    };
    // Same word, chosen by sound or by feel: never worth a question.
    private static final Map<String, String[][]> EQUAL = new HashMap<>();
    static {
        EQUAL.put("uk", new String[][] {
            {"у", "в"}, {"і", "й"}, {"з", "із"}, {"з", "зі"}, {"із", "зі"}, {"зі", "зо"},
            {"же", "ж"}, {"би", "б"}, {"те", "це"}, {"варт", "варто"}, {"ввесь", "весь"}, {"раніш", "раніше"},
            {"шо", "що"}, {"шось", "щось"},
        });
        EQUAL.put("de", new String[][] {
            {"gern", "gerne"}, {"tür", "türe"}, {"benutzen", "benützen"}, {"benutzt", "benützt"}, {"benutze", "benütze"},
        });
        EQUAL.put("es", new String[][] {
            {"solo", "sólo"}, {"este", "éste"}, {"ese", "ése"}, {"esa", "ésa"}, {"estas", "éstas"}, {"estos", "éstos"},
            {"esos", "ésos"}, {"esas", "ésas"}, {"aquel", "aquél"}, {"aquella", "aquélla"}, {"aquellos", "aquéllos"},
        });
        EQUAL.put("fr", new String[][] {
            {"paye", "paie"}, {"payent", "paient"}, {"payes", "paies"},
        });
        EQUAL.put("fi", new String[][] {
            {"paljoa", "paljon"}, {"kauankaan", "kauaakaan"},
        });
    }

    /** Hardly ever in the texts the statistics are from, and nobody types them by mistake: never questioned. */
    private static final Map<String, List<String>> EXCLAMATIONS = new HashMap<>();
    static {
        EXCLAMATIONS.put("en", Arrays.asList("yay", "wow", "whoa", "nope", "yep", "yup", "hi", "hey", "pls", "thx", "gee", "ha",
                "meh", "huh", "oops", "ouch", "phew", "jeez", "yikes", "duh", "boo", "ugh", "ooh", "aww", "eww", "lol"));
        EXCLAMATIONS.put("pl", Arrays.asList("wow", "oj", "ojej", "hej", "ej", "ups", "ech", "och", "ach", "fuj", "uff", "aha"));
        EXCLAMATIONS.put("uk", Arrays.asList("вау", "ура", "упс", "ого", "ага", "угу", "ой", "йой", "ех", "ух", "ох", "ах", "тьфу"));
    }

    private static final class Token {
        String text; // lowercase, or one of the markers
        long hash;
        long gram; // what the GrammarModel sees of it; 0 if it doesn't know
        int start;
        int end;
        boolean known; // a word this language knows (or a marker, a comma, a number)
        boolean checkable;
        boolean glued; // part of an address, a path, a hashtag
        boolean name; // probably
        boolean little; // the l' of l'homme...
        boolean leaning; // ...and the homme
    }

    private final Suggester mSuggester;
    private final ContextModel mModel;
    private final GrammarModel mGrammar;
    private final Locale mLocale;
    private final Map<String, String[]> mConfused = new HashMap<>();

    public ContextChecker(final Suggester suggester, final ContextModel model) {
        this(suggester, model, null);
    }

    /** @param grammar which endings go together, or null if there's no such model for the language */
    public ContextChecker(final Suggester suggester, final ContextModel model, final GrammarModel grammar) {
        mSuggester = suggester;
        mModel = model;
        mGrammar = grammar;
        mLocale = new Locale(suggester.getLanguage());
        final String[][] confused = "en".equals(suggester.getLanguage()) ? CONFUSED_EN
                : "fr".equals(suggester.getLanguage()) ? CONFUSED_FR : new String[0][];
        for (String[] pair : confused) {
            addConfused(pair[0], pair[1]);
            addConfused(pair[1], pair[0]);
        }
    }

    Suggester suggester() {
        return mSuggester;
    }

    private void addConfused(final String a, final String b) {
        final String[] old = mConfused.get(a);
        final String[] now = new String[old == null ? 1 : old.length + 1];
        if (old != null) System.arraycopy(old, 0, now, 0, old.length);
        now[now.length - 1] = b;
        mConfused.put(a, now);
    }

    // ------------------------------------------------------------------ public checks

    /** Checks every finished word. For the spell checker, which sees whole sentences. */
    public List<Hint> checkAll(final String text) {
        return check(text, Integer.MAX_VALUE);
    }

    /**
     * Checks the last {@code words} finished words before the end of the text. Call it after a
     * space or punctuation: only then is the last word done, and only then does the one before
     * it have its right-hand neighbour.
     */
    public List<Hint> checkLast(final String text, final int words) {
        return check(text, words);
    }

    /** How many words of this text the language knows, minus those it doesn't. */
    public int fit(final String text) {
        int n = 0;
        for (Token t : tokenize(text)) {
            if (t.end > t.start && t.text.length() > 0 && Character.isLetter(text.charAt(t.start))) n += t.known ? 1 : -1;
        }
        return n;
    }

    /** The hint for the word starting at {@code start}, or null. For tests and measurements. */
    Hint checkAt(final String text, final int start) {
        final List<Token> tokens = tokenize(text);
        for (int i = 1; i < tokens.size(); i++) {
            final Token t = tokens.get(i);
            if (t.start == start && t.end > start) return t.checkable ? checkWord(text, tokens, i) : null;
        }
        return null;
    }

    /**
     * Lets the {@link Suggester} prefer words that fit after {@code textBeforeWord} (which ends
     * where the word being typed starts). After a word it doesn't know (a surname, another
     * language) all words are equal, but the Suggester still only acts when one clearly wins.
     */
    Suggester.Context contextAfter(final String textBeforeWord) {
        final List<Token> tokens = tokenize(textBeforeWord);
        final Token before = tokens.get(tokens.size() - 1);
        final long l1 = before.known ? before.hash : 0;
        final long l2 = tokens.size() >= 2 && !ContextModel.START.equals(before.text)
                ? tokens.get(tokens.size() - 2).hash : 0;
        return new After(l2, l1, grammarBefore(tokens, tokens.size()), subjectBefore(tokens), 0);
    }

    /** Who the past tense would be about, from the last few words of this part of the sentence; NOBODY if not clear. */
    private int subjectBefore(final List<Token> tokens) {
        final Map<String, Integer> subjects = SUBJECTS.get(mSuggester.getLanguage());
        if (subjects == null) return Suggester.NOBODY;
        for (int i = tokens.size() - 1; i > 0 && i >= tokens.size() - SUBJECT_REACH; i--) {
            final Token t = tokens.get(i);
            if (t.name || ",".equals(t.text) || !t.known || t.text.startsWith("<")) return Suggester.NOBODY;
            final Integer who = subjects.get(t.text);
            if (who != null) return who == Suggester.NOBODY && "я".equals(t.text) ? mSuggester.you() : who;
            if (AND.contains(t.text)) return Suggester.NOBODY;
        }
        return Suggester.NOBODY;
    }

    /** After this word, who is the past tense about? */
    private int subjectAfter(final int subject, final int distance, final String w) {
        final Map<String, Integer> subjects = SUBJECTS.get(mSuggester.getLanguage());
        if (subjects == null) return Suggester.NOBODY;
        final Integer who = subjects.get(w);
        if (who != null) return who == Suggester.NOBODY && "я".equals(w) ? mSuggester.you() : who;
        return AND.contains(w) || distance + 1 >= SUBJECT_REACH ? Suggester.NOBODY : subject;
    }

    /** Points for the past tense of the right person (він зробив), and for your own (zrobiłem, if you're a he). */
    private float personal(final int subject, final String w) {
        float points = 0f;
        if (subject != Suggester.NOBODY && sSubjectPoints != 0f) {
            final int past = mSuggester.pastOf(w);
            if (past != Suggester.NOBODY) points += past == subject ? sSubjectPoints : -sSubjectPoints;
        }
        final int you = sYouPoints == 0f ? Suggester.NOBODY : mSuggester.you();
        final int own = you == Suggester.NOBODY ? Suggester.NOBODY : mSuggester.ownPastOf(w);
        if (own != Suggester.NOBODY) points += own == you ? sYouPoints : -sYouPoints;
        return points;
    }

    /**
     * A second look at a word, now that the next one is there (an adjective's ending often only shows with the noun
     * after it). Typos get autocorrected once more, with the words on both sides, and a real word that clearly
     * doesn't fit is put right if that's {@link #SURE}.
     *
     * @param before the text before the word
     * @param typed  what was typed
     * @param now    what's there now: the same, or what autocorrect made of it
     * @param after  what follows the word: the next word, finished
     * @return what it should be instead, or null to leave it as it is
     */
    String secondLook(final String before, final String typed, final String now, final String after) {
        if (!mSuggester.isKnown(typed)) {
            final String fix = mSuggester.suggest(typed, 3, contextAround(before, after)).autoCorrection;
            return fix == null || fix.equals(now) ? null : fix;
        }
        if (!typed.equals(now)) return null;
        final Hint h = checkAt(before + now + after, before.length());
        return h != null && h.score >= SURE ? h.suggestion : null;
    }

    /**
     * Like {@link #contextAfter}, but the words after it are already there, too: {@code textAfter} begins right
     * after the word and holds the next words, each finished. Then even the ending of an adjective can be told
     * (нову машину), so a choice made too early can be put right.
     */
    Suggester.Context contextAround(final String textBefore, final String textAfter) {
        final After left = (After) contextAfter(textBefore);
        final List<Token> right = tokenize(textAfter);
        if (right.size() < 2 || !right.get(1).known || left.mLast == 0) return left;
        final Token r1 = right.get(1);
        final Token r2 = right.size() > 2 && right.get(2).known && !ContextModel.END.equals(r1.text) ? right.get(2) : null;
        return new Around(left, r1, r2);
    }

    /** The endings of the words before position {@code i}, the oldest first, as far back as they count. */
    private long[] grammarBefore(final List<Token> tokens, final int i) {
        if (mGrammar == null) return null;
        int from = i;
        while (from > 0 && i - from < mGrammar.lookBack()) {
            final Token before = tokens.get(from - 1);
            if (before.gram == 0) break;
            from--;
            if (ContextModel.START.equals(before.text)) break; // nothing before a sentence says anything about it
        }
        final long[] out = new long[i - from];
        for (int k = from; k < i; k++) out[k - from] = tokens.get(k).gram;
        return out;
    }

    private static float clamp(final float points, final float most) {
        return Math.max(-most, Math.min(most, points));
    }

    /** Between the words before and the next one or two. */
    private final class Around implements Suggester.Context {
        private final After mLeft;
        private final Token mRight1;
        private final Token mRight2;
        private final float mBaseline;

        Around(final After left, final Token r1, final Token r2) {
            mLeft = left;
            mRight1 = r1;
            mRight2 = r2;
            mBaseline = mModel.unigram(r1.hash) + (r2 == null ? 0f : mModel.probability(0, r1.hash, r2.hash));
        }

        @Override
        public float boost(final String w) {
            if (mLeft.mLast == 0) return 0f;
            final long h = ContextModel.hash(w);
            float points = clamp(POINTS_PER_LOG10 * (mModel.probability(mLeft.mBefore, mLeft.mLast, h) - mModel.unigram(h)
                    + mModel.probability(mLeft.mLast, h, mRight1.hash)
                    + (mRight2 == null ? 0f : mModel.probability(h, mRight1.hash, mRight2.hash)) - mBaseline), MAX_BOOST_AROUND);
            if (mLeft.mGram != null && mRight1.gram != 0) {
                final long[] g = new long[mLeft.mGram.length + 1 + (mRight2 != null && mRight2.gram != 0 ? 2 : 1)];
                System.arraycopy(mLeft.mGram, 0, g, 0, mLeft.mGram.length);
                final int at = mLeft.mGram.length;
                g[at + 1] = mRight1.gram;
                if (g.length > at + 2) g[at + 2] = mRight2.gram;
                final long t = mGrammar.token(w);
                g[at] = t;
                float sum = -mGrammar.unigram(t) - mGrammar.unigram(mRight1.gram)
                        - (g.length > at + 2 ? mGrammar.unigram(mRight2.gram) : 0f);
                for (int e = at; e < g.length; e++) {
                    int from = e;
                    while (from > 0 && e - from < mGrammar.lookBack()) from--;
                    sum += mGrammar.probability(g, from, e, g[e]);
                }
                points += clamp(sGrammarTyping * POINTS_PER_LOG10 * sum, MAX_GRAMMAR_BOOST);
            }
            return points + personal(mLeft.mSubject, w);
        }
    }

    /** After these two words; 0 for one that isn't there or isn't known. */
    private final class After implements Suggester.Context {
        private final long mBefore;
        private final long mLast;
        private final long[] mGram;
        private final int mSubject;
        private final int mDistance;

        After(final long before, final long last, final long[] gram, final int subject, final int distance) {
            mBefore = before;
            mLast = last;
            mGram = gram;
            mSubject = subject;
            mDistance = distance;
        }

        @Override
        public float boost(final String w) {
            if (mLast == 0) return 0f;
            final long h = ContextModel.hash(w);
            float points = clamp(POINTS_PER_LOG10 * (mModel.probability(mBefore, mLast, h) - mModel.unigram(h)), MAX_BOOST);
            if (mGram != null && mGram.length > 0) {
                final long g = mGrammar.token(w);
                points += clamp(sGrammarTyping * POINTS_PER_LOG10
                        * (mGrammar.probability(mGram, 0, mGram.length, g) - mGrammar.unigram(g)), MAX_GRAMMAR_BOOST);
            }
            return points + personal(mSubject, w);
        }

        @Override
        public Suggester.Context then(final String w) {
            long[] gram = null;
            if (mGram != null) {
                final int keep = Math.min(mGram.length, mGrammar.lookBack() - 1);
                gram = new long[keep + 1];
                System.arraycopy(mGram, mGram.length - keep, gram, 0, keep);
                gram[keep] = mGrammar.token(w);
            }
            final int subject = subjectAfter(mSubject, mDistance, w);
            return new After(mLast, ContextModel.hash(w), gram, subject, subject == mSubject ? mDistance + 1 : 0);
        }
    }

    // ------------------------------------------------------------------ for LanguageDetector

    // log10 likelihood of a word this language doesn't have
    private static final float NOT_A_WORD = -7f;
    // how likely it is that a sentence starts without a full stop before it
    private static final float NO_FULL_STOP = -1.5f;

    /**
     * How likely each finished word of the text is in this language (log10), after the words
     * before it. NaN for names and numbers, which say nothing about the language. Every language
     * splits a text the same way (what French sees as two words, l'homme, counts as one here), so
     * the numbers of two languages can be compared one by one.
     */
    float[] likelihoods(final String text) {
        final List<Token> tokens = tokenize(text);
        final float[] out = new float[tokens.size()];
        int n = 0;
        for (int i = 0; i < tokens.size(); i++) {
            final Token t = tokens.get(i);
            final float p = i == 0 || t.end == t.start || t.glued || t.name || !Character.isLetter(text.charAt(t.start))
                    ? Float.NaN : likelihood(tokens, i, t.known, t.hash, t.text);
            if (t.leaning) {
                out[n - 1] += p;
            } else {
                out[n++] = p;
            }
        }
        return Arrays.copyOf(out, n);
    }

    /** How likely {@code word} is right after this text. */
    float likelihood(final String textBefore, final String word) {
        final int space = word.indexOf(' '); // autocorrect found a lost space
        if (space > 0) {
            return likelihood(textBefore, word.substring(0, space))
                    + likelihood(textBefore + word.substring(0, space + 1), word.substring(space + 1));
        }
        final List<Token> tokens = tokenize(textBefore);
        String lower = Suggester.normalizeApostrophes(word).toLowerCase(mLocale);
        final int cut = mSuggester.elision(lower);
        float little = 0f;
        if (cut > 0) {
            final Token t = little(lower.substring(0, cut), textBefore.length());
            little = likelihood(tokens, tokens.size(), true, t.hash, t.text);
            tokens.add(t);
            lower = lower.substring(cut);
        }
        final boolean known = mSuggester.isInUse(lower);
        final long hash = ContextModel.hash(lower);
        final float p = likelihood(tokens, tokens.size(), known, hash, lower);
        if (cut > 0) return little + p;
        // Yay i guess: maybe something new begins here, and nobody bothered with a full stop
        final List<Token> start = new ArrayList<>();
        start.add(marker(ContextModel.START, 0));
        return Math.max(p, likelihood(start, 1, known, hash, lower) + NO_FULL_STOP);
    }

    private float likelihood(final List<Token> tokens, final int i, final boolean known, final long hash,
            final String lower) {
        if (!known && !mSuggester.isKnown(lower)) return NOT_A_WORD;
        final Token before = tokens.get(i - 1);
        final long l2 = i >= 2 && !ContextModel.START.equals(before.text) ? tokens.get(i - 2).hash : 0;
        // your own words aren't in the model
        return known ? mModel.probability(l2, before.hash, hash) : NOT_A_WORD + 2;
    }

    boolean knows(final String word) {
        return mSuggester.isKnown(word);
    }

    /** How big a slip it is to type one instead of the other; next to nothing for a skipped long-press. */
    float slipCost(final String typed, final String word) {
        final String t = Suggester.normalizeApostrophes(typed).toLowerCase(mLocale);
        final String w = Suggester.normalizeApostrophes(word).toLowerCase(mLocale);
        return isForgotten(mSuggester.getLanguage(), t, w) ? 0f : mSuggester.slipCost(t, w);
    }

    private List<Hint> check(final String text, final int words) {
        final List<Token> tokens = tokenize(text);
        List<Hint> out = null;
        int left = words;
        for (int i = tokens.size() - 1; i > 0 && left > 0; i--) {
            final Token t = tokens.get(i);
            if (t.end == t.start || t.little || !Character.isLetter(text.charAt(t.start))) continue;
            left--;
            if (!t.checkable) continue;
            final Hint h = checkWord(text, tokens, i);
            if (h != null) {
                if (out == null) out = new ArrayList<>();
                out.add(h);
            }
        }
        if (out == null) return Collections.emptyList();
        Collections.reverse(out);
        return out;
    }

    // ------------------------------------------------------------------ one word

    private Hint checkWord(final String text, final List<Token> tokens, final int i) {
        final Token t = tokens.get(i);
        final Token before = tokens.get(i - 1);
        final Token after = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
        // foreign words around it: the statistics say nothing useful here
        if (!before.known || (after != null && !after.known)) return null;
        final long l1 = before.hash;
        final long l2 = i >= 2 && !ContextModel.START.equals(before.text) ? tokens.get(i - 2).hash : 0;
        final long r1 = after == null ? 0 : after.hash;
        final long r2 = after != null && i + 2 < tokens.size() && !ContextModel.END.equals(after.text)
                ? tokens.get(i + 2).hash : 0;

        // the endings around it, with room for the word itself at position at
        final long[] g;
        final int at;
        final int last;
        if (mGrammar != null) {
            final long[] left = grammarBefore(tokens, i);
            final int right = after == null ? 0 : r2 != 0 && tokens.get(i + 2).gram != 0 ? 2 : after.gram != 0 ? 1 : 0;
            g = new long[left.length + 1 + right];
            System.arraycopy(left, 0, g, 0, left.length);
            at = left.length;
            for (int k = 1; k <= right; k++) g[at + k] = tokens.get(i + k).gram;
            last = at + right;
            g[at] = t.gram;
        } else {
            g = null;
            at = last = 0;
        }
        final float typedScore = score(l2, l1, t.hash, r1, r2) + grammar(g, at, last, t.gram)
                + (after == null ? THRESHOLD_EARLY : THRESHOLD) + (mGrammar == null ? 0f : THRESHOLD_GRAMMAR);
        final String[] best = new String[1];
        final float[] bestScore = {0f};
        final String lang = mSuggester.getLanguage();
        final boolean accentsOnPurpose = !"pl".equals(lang) && !"uk".equals(lang);
        final TrieDictionary.Collector collect = (w, f, cost) -> {
            if (w.equals(t.text) || (t.leaning && !Languages.canLean(w))) return;
            // nobody long-presses a key by mistake: the accent is there on purpose (in Polish and
            // Ukrainian there are too many pairs like że/ze and їх/іх to be that sure)
            if (accentsOnPurpose && isForgotten(lang, w, t.text)) return;
            final float slip = !isForgotten(lang, t.text, w) ? SLIP_COST * cost
                    : w.indexOf('\'') >= 0 ? FORGOTTEN_APOSTROPHE_COST : FORGOTTEN_COST;
            final float s = score(l2, l1, ContextModel.hash(w), r1, r2) + grammar(g, at, last, g == null ? 0 : mGrammar.token(w))
                    - typedScore - slip;
            if (s > bestScore[0] && mSuggester.canBeHinted(w) && !sameWord(t.text, w)) {
                bestScore[0] = s;
                best[0] = w;
            }
        };
        // a one-letter word may only turn into a neighbouring letter
        mSuggester.slips(t.text, t.text.length() == 1 ? MAX_COST_ONE_LETTER : MAX_COST, collect);
        final String[] confused = mConfused.get(t.text);
        if (confused != null) {
            for (String w : confused) collect.add(w, 0, CONFUSED_COST);
        }
        if ("en".equals(lang)) {
            for (Map.Entry<String, Float> close : CLOSE_EN.entrySet()) {
                final String pair = close.getKey();
                if (pair.startsWith(t.text + " ")) collect.add(pair.substring(t.text.length() + 1), 0, close.getValue());
            }
        }
        if (best[0] == null) return null;
        final String typed = text.substring(t.start, t.end);
        return new Hint(typed, mSuggester.display(typed, best[0]), t.start, t.end, bestScore[0]);
    }

    /** Both are right, so it's not worth a question. */
    private boolean sameWord(final String a, final String b) {
        final String[][] equal = EQUAL.get(mSuggester.getLanguage());
        if (equal == null) return false;
        for (String[] pair : equal) {
            if ((a.equals(pair[0]) && b.equals(pair[1])) || (a.equals(pair[1]) && b.equals(pair[0]))) return true;
        }
        return "uk".equals(mSuggester.getLanguage()) ? sameUkrainian(a, b)
                : "fr".equals(mSuggester.getLanguage()) && sameFrench(a, b);
    }

    /** Je vous ai cherchées: only you know who it's about. And novels say il dirigea where subtitles say il dirige. */
    private static boolean sameFrench(final String a, final String b) {
        return a.replace("ée", "é").equals(b.replace("ée", "é"))
                || (a.length() > 3 && a.endsWith("a") && (a.substring(0, a.length() - 1) + "e").replace("ee", "e").equals(b));
    }

    /** Ukrainian picks усе/все and сміятись/сміятися by ear. */
    private static boolean sameUkrainian(final String a, final String b) {
        final int n = a.length();
        if (n > 3 && n == b.length() && a.regionMatches(0, b, 0, n - 1)
                && ((a.endsWith("сь") && b.endsWith("ся")) || (a.endsWith("ся") && b.endsWith("сь")))) {
            return true;
        }
        final char x = a.charAt(0);
        final char y = b.charAt(0);
        return a.length() > 2 && a.length() == b.length() && ((x == 'у' && y == 'в') || (x == 'в' && y == 'у'))
                && a.regionMatches(1, b, 1, a.length() - 1);
    }

    /** Is {@code typed} just {@code word} without (some of) the letters and marks that need a long-press? */
    static boolean isForgotten(final String lang, final String typed, final String word) {
        int i = 0;
        for (int k = 0; k < word.length(); k++) {
            final char c = word.charAt(k);
            if (i < typed.length() && typed.charAt(i) == c) {
                i++;
            } else if (c == '\'') {
                continue;
            } else {
                final char plain = Languages.withoutLongPress(lang, c);
                if (plain == c || i >= typed.length() || typed.charAt(i) != plain) return false;
                i++;
            }
        }
        return i == typed.length();
    }

    /** How well {@code token} fits at position {@code at} of these endings, up to {@code last}; 0 without a model. */
    private float grammar(final long[] g, final int at, final int last, final long token) {
        if (g == null) return 0f;
        g[at] = token;
        float s = 0f;
        for (int e = at; e <= last; e++) {
            int from = e;
            while (from > 0 && e - from < mGrammar.lookBack() && g[from - 1] != 0) from--;
            s += mGrammar.probability(g, from, e, g[e]);
        }
        return sGrammarHints * s;
    }

    private float score(final long l2, final long l1, final long w, final long r1, final long r2) {
        float s = mModel.probability(l2, l1, w);
        if (r1 != 0) s += mModel.probability(l1, w, r1);
        if (r2 != 0) s += mModel.probability(w, r1, r2);
        return s;
    }

    // ------------------------------------------------------------------ text → tokens

    private static boolean isApostrophe(final char c) {
        return c == '\'' || c == '’' || c == 'ʼ' || c == '`' || c == '‘' || c == '′';
    }

    private static boolean isSentenceMark(final char c) {
        return c == '.' || c == '!' || c == '?' || c == '…';
    }

    private static Token marker(final String text, final int at) {
        final Token t = new Token();
        t.text = text;
        t.hash = ContextModel.hash(text);
        t.gram = t.hash;
        t.start = at;
        t.end = at;
        t.known = true;
        return t;
    }

    private static boolean isLast(final List<Token> tokens, final String text) {
        return text.equals(tokens.get(tokens.size() - 1).text);
    }

    /** Same rules as tools/context/tokenize.cpp, which prepared the text the model was built from. */
    /**
     * Has a sentence ended in this text, from {@code from} on? By a full stop, ! or ?, a new line, a face or a laugh.
     * The dots of e.g., 3.5 and example.com don't end one; the last full stop does until a small letter follows it.
     */
    static boolean sentenceEnded(final String text, final int from) {
        final int n = text.length();
        int i = Math.max(0, from);
        while (i < n) {
            final char c = text.charAt(i);
            if (c == '\n' || Expressive.isFace(text, i)) return true;
            if (Character.isLetter(c)) {
                final int start = i;
                while (i < n && Character.isLetter(text.charAt(i))) i++;
                if (i < n && Expressive.isRepeated(text.substring(start, i).toLowerCase(Locale.ROOT))) return true;
            } else if (isSentenceMark(c)) {
                final int start = i;
                boolean strong = false;
                while (i < n && isSentenceMark(text.charAt(i))) {
                    strong |= text.charAt(i) == '!' || text.charAt(i) == '?';
                    i++;
                }
                if (i < n && Character.isLetterOrDigit(text.charAt(i))) continue; // 3.5, example.com
                if (strong) return true;
                if (start > 1 && Character.isLetter(text.charAt(start - 1)) && text.charAt(start - 2) == '.') continue; // e.g.
                int next = i;
                while (next < n && !Character.isLetterOrDigit(text.charAt(next))) next++;
                if (next >= n || Character.isUpperCase(text.charAt(next))) return true;
            } else {
                i++;
            }
        }
        return false;
    }

    private List<Token> tokenize(final String text) {
        final List<Token> out = new ArrayList<>();
        final int n = text.length();
        out.add(marker(ContextModel.START, 0));
        int i = 0;
        while (i < n) {
            final char c = text.charAt(i);
            if (Character.isLetter(c)) {
                final int start = i;
                boolean plain = true;
                while (i < n) {
                    final char d = text.charAt(i);
                    if (Character.isLetter(d)) {
                        i++;
                    } else if (Character.isDigit(d)) {
                        plain = false;
                        i++;
                    } else if (isApostrophe(d) && i + 1 < n && Character.isLetter(text.charAt(i + 1))) {
                        i++;
                    } else {
                        break;
                    }
                }
                if (i == n) break; // still being typed: neither checked nor used as a neighbour
                if (plain && Expressive.isRepeated(text.substring(start, i).toLowerCase(mLocale))) {
                    endSentence(out, i); // haha: something new begins, and it says nothing about the language
                    continue;
                }
                final boolean first = isLast(out, ContextModel.START);
                final int cut = plain ? mSuggester.elision(text.substring(start, i)) : 0;
                if (cut > 0) out.add(little(text.substring(start, start + cut), start));
                final Token t = word(text, start + cut, i, plain, first && cut == 0);
                t.leaning = cut > 0;
                out.add(t);
            } else if (Character.isDigit(c)) {
                final int start = i;
                boolean letters = false;
                while (i < n && (Character.isLetterOrDigit(text.charAt(i))
                        || ((text.charAt(i) == '.' || text.charAt(i) == ',' || text.charAt(i) == ':')
                                && i + 1 < n && Character.isDigit(text.charAt(i + 1))))) {
                    letters |= Character.isLetter(text.charAt(i));
                    i++;
                }
                if (i == n) break;
                final Token t = marker(letters ? ContextModel.UNKNOWN : "0", start);
                t.end = i;
                t.known = !letters;
                out.add(t);
            } else if (c == '\n') {
                endSentence(out, i);
                i++;
            } else if (c == ',' || c == ';' || c == ':' || c == '–' || c == '—'
                    || (c == '-' && (i == 0 || text.charAt(i - 1) == ' ') && i + 1 < n && text.charAt(i + 1) == ' ')) {
                if (!isLast(out, ContextModel.START) && !isLast(out, ",")) out.add(marker(",", i));
                i++;
            } else if (isSentenceMark(c)) {
                boolean strong = false;
                while (i < n && isSentenceMark(text.charAt(i))) {
                    strong |= text.charAt(i) == '!' || text.charAt(i) == '?';
                    i++;
                }
                int next = i;
                while (next < n && !Character.isLetterOrDigit(text.charAt(next))) next++;
                // "np. tak", "e.g. this": a full stop before a small letter doesn't end the sentence
                if (strong || next >= n || Character.isUpperCase(text.charAt(next))) endSentence(out, i);
            } else {
                i++;
            }
        }
        return out;
    }

    private static void endSentence(final List<Token> out, final int at) {
        if (isLast(out, ContextModel.START)) return;
        if (isLast(out, ",")) out.remove(out.size() - 1);
        out.add(marker(ContextModel.END, at));
        out.add(marker(ContextModel.START, at));
    }

    /** The l' of l'homme: known, never wrong, and what comes after it depends on it. */
    private Token little(final String typed, final int at) {
        final Token t = marker(Suggester.normalizeApostrophes(typed).toLowerCase(mLocale), at);
        t.end = at + typed.length();
        t.little = true;
        return t;
    }

    private Token word(final String text, final int start, final int end, final boolean plain, final boolean first) {
        final Token t = new Token();
        t.start = start;
        t.end = end;
        final String typed = text.substring(start, end);
        final StringBuilder sb = new StringBuilder(typed.length());
        for (int k = 0; k < typed.length(); k++) sb.append(isApostrophe(typed.charAt(k)) ? '\'' : typed.charAt(k));
        t.text = sb.toString().toLowerCase(mLocale);
        // part of an address, a path, a hashtag...
        final char prev = start > 0 ? text.charAt(start - 1) : ' ';
        final char next = text.charAt(end);
        final boolean glued = "@/\\_#&=".indexOf(prev) >= 0 || "@/\\_#&=".indexOf(next) >= 0
                || ((prev == '.' || prev == ':') && start > 1 && !Character.isWhitespace(text.charAt(start - 2)))
                || (next == '.' && end + 1 < text.length() && Character.isLetterOrDigit(text.charAt(end + 1)));
        t.glued = glued || !plain;
        final boolean inDictionary = plain && !glued && mSuggester.isInUse(t.text);
        // German nouns have a capital letter, too
        t.name = (typed.length() > 1 && isAllUpper(typed)) || (Character.isUpperCase(typed.charAt(0)) && !first
                && !(inDictionary && "de".equals(mSuggester.getLanguage())));
        final boolean personal = plain && (mSuggester.isPersonal(t.text) || mSuggester.isScience(t.text));
        final boolean stretched = plain && !glued && !personal && mSuggester.isExpressive(t.text);
        // soooo good is just so good
        String word = inDictionary ? t.text : stretched ? mSuggester.unstretched(t.text) : null;
        // the way people talk (c'mon, shoulda) isn't in the English texts, so there's nothing to say about it;
        // elsewhere a word that never came up is most likely a slip
        if (word != null && "en".equals(mSuggester.getLanguage()) && !mModel.has(ContextModel.hash(word))) word = null;
        t.known = word != null;
        t.hash = ContextModel.hash(word != null ? word : ContextModel.UNKNOWN);
        t.gram = mGrammar == null || word == null ? 0 : mGrammar.token(word);
        final boolean hyphenated = (prev == '-' && start > 1 && !Character.isWhitespace(text.charAt(start - 2)))
                || (next == '-' && end + 1 < text.length() && Character.isLetter(text.charAt(end + 1)));
        // a name in the dictionary, first in the sentence; German nouns look the same
        final boolean named = Character.isUpperCase(typed.charAt(0)) && mSuggester.isName(t.text);
        final List<String> exclamations = EXCLAMATIONS.get(mSuggester.getLanguage());
        t.checkable = t.known && inDictionary && !personal && !stretched
                && !(exclamations != null && exclamations.contains(t.text)) && !hyphenated && !t.name && !named;
        return t;
    }

    private static boolean isAllUpper(final String s) {
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isLetter(c) && !Character.isUpperCase(c)) return false;
        }
        return true;
    }
}
