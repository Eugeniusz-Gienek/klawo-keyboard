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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Words people stretch or repeat on purpose, as long as they feel like: aaaah, ooo, sooooo, hmmm, ахахаха,
 * ойойой, lalala. No dictionary has all of them, and none of them is a typo. The rules are about letters
 * only, they are the same in every language. Pure Java, unit tested; all words are in lower case.
 */
final class Expressive {
    private static final String VOWELS = "aeiouyаеєиіїоуюяъαεηιουω";
    /** What people laugh with: haha, хехе. */
    private static final String LAUGHS = "hх";
    /** What may be in between: muahaha, bwahaha, пхахаха, бугагага. */
    private static final String AROUND = "mwbpuyмвбпугґ";
    // that many letters in turns: ahah and ojoj, but dada could be anything, and jaja is a word in Polish
    private static final int LAUGH = 4;
    private static final int LAUGH_J = 5;
    private static final int IN_TURNS = 6;
    private static final int LONGEST_UNIT = 4;
    // a third of the bar is full then, and ahahahaha… looks like any other
    private static final int LONGEST_ON_THE_BAR = 14;
    // a word that's in every text, see Suggester; and one that's too long to shout
    private static final int COMMON = 30;
    private static final int LONG = 5;

    /** Little sounds that aren't typos either when just one letter is doubled: ohh, heyy, ойй, brr. */
    private static final Set<String> SOUNDS = new HashSet<>(Arrays.asList(
            "a", "o", "ah", "oh", "eh", "uh", "ach", "och", "ech", "ugh", "argh", "ew", "aw", "oj", "ej", "aj", "hej", "hey", "yay",
            "wow", "ups", "lol", "no", "yes", "yeah", "bye", "hi", "boah", "m", "hm", "br", "gr", "pf", "uf", "sh", "pst", "ps",
            "а", "о", "ах", "ох", "ех", "ух", "ой", "ай", "ей", "гей", "ага", "угу", "ого", "ура", "вау", "фу", "ну", "тю", "фух", "ні", "так",
            "м", "гм", "хм", "бр", "гр", "пф", "тс", "кх"));

    private Expressive() {
    }

    private static boolean isVowel(final char c) {
        return VOWELS.indexOf(c) >= 0 || VOWELS.indexOf(CostModel.plain(c)) >= 0;
    }

    private static boolean hasVowel(final String word) {
        for (int i = 0; i < word.length(); i++) {
            if (isVowel(word.charAt(i))) return true;
        }
        return false;
    }

    /** How often the letter at {@code i} is there in a row, from there on. */
    private static int run(final String word, final int i) {
        int k = i;
        while (k < word.length() && word.charAt(k) == word.charAt(i)) k++;
        return k - i;
    }

    // ------------------------------------------------------------------ ахахаха, lalala

    /** Laughter and other sounds that go round in circles, however long and however messy. */
    static boolean isRepeated(final String word) {
        final int n = word.length();
        // xd, xddd, хд: a laughing face
        if (n >= 2 && ((word.charAt(0) == 'x' && word.charAt(1) == 'd') || (word.charAt(0) == 'х' && word.charAt(1) == 'д'))
                && run(word, 1) == n - 1) return true;
        if (n < 3) return false;
        if (n == 3) { // hah, хех
            return word.charAt(0) == word.charAt(2) && (word.charAt(0) == 'h' || word.charAt(0) == 'х')
                    && "aeаеиі".indexOf(word.charAt(1)) >= 0;
        }
        // the longest part where two letters take turns
        int best = 0, at = 0;
        for (int i = 0; i + 1 < n; i++) {
            if (isVowel(word.charAt(i)) == isVowel(word.charAt(i + 1))) continue;
            int k = i + 2;
            while (k < n && word.charAt(k) == word.charAt(k - 2)) k++;
            if (k - i > best) {
                best = k - i;
                at = i;
            }
        }
        if (best >= LAUGH) {
            final char a = word.charAt(at), b = word.charAt(at + 1);
            final char consonant = isVowel(a) ? b : a;
            // ojoj and ойойой, jajaj in Spanish; but not pojoju
            final boolean j = (consonant == 'j' || consonant == 'й') && best == n && (isVowel(a) || best >= LAUGH_J);
            if (LAUGHS.indexOf(consonant) >= 0 || j || best >= IN_TURNS) {
                boolean rest = true;
                for (int i = 0; i < n && rest; i++) {
                    final char c = word.charAt(i);
                    rest = c == a || c == b || AROUND.indexOf(c) >= 0;
                }
                if (rest) return true;
            }
        }
        // blablabla, rsrsrs, хпхпхп
        for (int unit = 2; unit <= LONGEST_UNIT; unit++) {
            if (n >= 3 * unit && isMadeOf(word, unit)) return true;
        }
        return false;
    }

    /** blabla, тіктік: could also be two words that lost their space. */
    static boolean isTwice(final String word) {
        final int unit = word.length() / 2;
        return unit >= 3 && unit <= LONGEST_UNIT && word.length() % 2 == 0 && isMadeOf(word, unit);
    }

    private static boolean isMadeOf(final String word, final int unit) {
        for (int i = unit; i < word.length(); i++) {
            if (word.charAt(i) != word.charAt(i - unit)) return false;
        }
        return true;
    }

    /** ахах → ахахах: the same with one more, or null if it doesn't end like that, or is long enough. */
    static String longer(final String word) {
        final int n = word.length();
        if (n < 3 || word.charAt(n - 1) != word.charAt(n - 3) || word.charAt(n - 1) == word.charAt(n - 2)
                || n + 2 > LONGEST_ON_THE_BAR) return null;
        return word + word.substring(n - 2);
    }

    // ------------------------------------------------------------------ aaaah, sooooo

    interface Words {
        /** How common the word is, 0 if it isn't one. */
        int frequency(String word);
    }

    static final int NO = 0;
    /** Three in a row: may still be a slip, if there's a word that explains it better. */
    static final int PROBABLY = 1;
    static final int YES = 2;

    /** Is there a letter that somebody kept typing? */
    static int stretched(final String word, final Words words) {
        final int n = word.length();
        final String single = single(word);
        if (single.length() == n) return NO;
        // ohh, heyy, brr
        if (SOUNDS.contains(single)) return YES;
        int out = NO;
        for (int i = 0, run; i < n; i += run) {
            run = run(word, i);
            if (run > 3 || (run == 3 && (single.length() <= 2 || !hasVowel(word)))) return YES;
            if (run < 3) continue;
            final char c = word.charAt(i);
            final String start = word.substring(0, i + 1), end = word.substring(i + 3);
            final int two = words.frequency(start + c + end);
            // one more than belongs there is just a slip: helllo, willl, streeet; but not in ewww, tooo and goood
            final boolean isLong = start.length() + 1 + end.length() >= LONG;
            final boolean slip;
            if (isVowel(c)) {
                slip = isLong && two >= COMMON;
            } else {
                // and nobody stretches the p of proszę
                slip = isLong && !end.isEmpty() || two >= COMMON && two > words.frequency(start + end)
                        && "wм".indexOf(c) < 0 && !(end.isEmpty() && c == 'm');
            }
            if (!slip) out = PROBABLY;
        }
        if (out == NO) return NO;
        for (String w : shorter(word)) {
            if (words.frequency(w) > 0) return out;
        }
        return NO; // ooowiedz: whatever it is, it isn't stretched
    }

    /** Where the only letter is that's another one there; -1 if there's more to it. */
    static int onlyDifference(final String typed, final String word) {
        if (typed.length() != word.length()) return -1;
        int at = -1;
        for (int i = 0; i < typed.length(); i++) {
            if (typed.charAt(i) == word.charAt(i)) continue;
            if (at >= 0) return -1;
            at = i;
        }
        return at;
    }

    /** Is {@code word} the same as {@code typed}, but for one letter in a row of three? (робиии: робити) */
    static boolean isSlipInRow(final String typed, final String word) {
        final int at = onlyDifference(typed, word);
        if (at < 0) return false;
        int from = at;
        while (from > 0 && typed.charAt(from - 1) == typed.charAt(at)) from--;
        return run(typed, from) >= 3;
    }

    private static String single(final String word) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            if (i == 0 || word.charAt(i) != word.charAt(i - 1)) out.append(word.charAt(i));
        }
        return out.toString();
    }

    /** What it may be without the stretching, every row of letters cut to one or two: cooool → col, cool. */
    static List<String> shorter(final String word) {
        List<String> out = new ArrayList<>();
        out.add("");
        for (int i = 0, run; i < word.length(); i += run) {
            run = run(word, i);
            final List<String> next = new ArrayList<>();
            for (String s : out) {
                next.add(s + word.charAt(i));
                if (run > 1 && out.size() < 32) next.add(s + word.charAt(i) + word.charAt(i));
            }
            out = next;
        }
        out.remove(word);
        return out;
    }

    // ------------------------------------------------------------------ while it's being typed

    /** The letter that goes on with it: a after aaa, х after аха; 0 if it isn't one of these words yet. */
    static char next(final String prefix) {
        final int n = prefix.length();
        if (n > 0 && prefix.charAt(0) == 'x' && (n == 1 || (prefix.charAt(1) == 'd' && run(prefix, 1) == n - 1))) return 'd';
        if (n < 2) return 0;
        final char last = prefix.charAt(n - 1);
        int run = 1;
        while (run < n && prefix.charAt(n - 1 - run) == last) run++;
        if (run >= 3 || run == n) return last;
        if (n < 3 || last != prefix.charAt(n - 3) || last == prefix.charAt(n - 2)) return 0;
        return isRepeated(prefix) || (n == 3 && "hхjй".indexOf(prefix.charAt(1)) >= 0 && isVowel(last)) ? prefix.charAt(n - 2) : 0;
    }

    /** Is there the mouth of a face at {@code at}, like the bracket of :) or ;-), or the D of :D? Or an emoji? */
    static boolean isFace(final String text, final int at) {
        final int c = text.codePointAt(at);
        if (c >= 0x2600 && c <= 0x27BF || c >= 0x1F000 && c <= 0x1FAFF) return true;
        final boolean letter = c == 'D' || c == 'P' || c == 'p';
        if (at == 0 || !letter && "()[]".indexOf(c) < 0) return false;
        final int nose = text.charAt(at - 1) == '-' && at > 1 ? at - 2 : at - 1;
        if (":;=".indexOf(text.charAt(nose)) < 0) return false;
        // :D, but not the D of a:D or :Dutch
        return !letter || (nose == 0 || !Character.isLetterOrDigit(text.charAt(nose - 1)))
                && (at + 1 == text.length() || !Character.isLetterOrDigit(text.charAt(at + 1)));
    }
}
