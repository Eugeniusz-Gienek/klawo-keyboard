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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** What the suggestions know about each language, apart from its words. Pure Java. */
public final class Languages {
    /** Languages with a bundled dictionary (assets/dicts), by ISO code. */
    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            "bg", "ca", "cs", "da", "de", "el", "en", "es", "et", "fi", "fr", "gl", "hr", "hu", "is", "it", "lt",
            "lv", "nb", "nl", "pl", "pt", "ro", "sk", "sl", "sr", "sv", "tr", "uk"));

    /** Languages with a context model (assets/context), for the context check and language detection. */
    public static final List<String> WITH_CONTEXT = Collections.unmodifiableList(Arrays.asList("en", "pl", "uk"));

    private static final String[] QWERTY = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] QWERTZ = {"qwertzuiop", "asdfghjkl", "yxcvbnm"};

    /** The rows of the usual layout, to know which keys are neighbours. */
    private static final Map<String, String[]> ROWS = new HashMap<>();
    static {
        for (String l : new String[] {"cs", "sk", "hu", "hr", "sl"}) ROWS.put(l, QWERTZ);
        ROWS.put("de", new String[] {"qwertzuiopü", "asdfghjklöä", "yxcvbnm"});
        ROWS.put("fr", new String[] {"azertyuiop", "qsdfghjklm", "wxcvbn"});
        ROWS.put("es", new String[] {"qwertyuiop", "asdfghjklñ", "zxcvbnm"});
        ROWS.put("sv", new String[] {"qwertyuiopå", "asdfghjklöä", "zxcvbnm"});
        ROWS.put("fi", new String[] {"qwertyuiopå", "asdfghjklöä", "zxcvbnm"});
        ROWS.put("nb", new String[] {"qwertyuiopå", "asdfghjkløæ", "zxcvbnm"});
        ROWS.put("da", new String[] {"qwertyuiopå", "asdfghjklæø", "zxcvbnm"});
        ROWS.put("tr", new String[] {"qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"});
        ROWS.put("el", new String[] {" ςερτυθιοπ", "ασδφγηξκλ", "ζχψωβνμ"});
        ROWS.put("bg", new String[] {"явертъуиопч", "асдфгхйклшщ", "зьцжбнмю"});
        // both of its alphabets, letter for letter on the same keys
        ROWS.put("sr", new String[] {"љњертзуиопшђ", "асдфгхјклчћ", "ѕџцвбнмж", "", "qwertzuiopšđ", "asdfghjklčć", "yxcvbnmž"});
    }

    /** Languages that write compounds as one word: Kindergartentasche, kjøleskapsdør. */
    private static final Map<String, String[]> LINKS = new HashMap<>();
    static {
        LINKS.put("de", new String[] {"", "s", "es", "n", "en"});
        LINKS.put("nl", new String[] {"", "s", "en"});
        LINKS.put("sv", new String[] {"", "s"});
        LINKS.put("da", new String[] {"", "s", "e"});
        LINKS.put("nb", new String[] {"", "s", "e"});
        LINKS.put("is", new String[] {""});
        LINKS.put("fi", new String[] {""});
        LINKS.put("et", new String[] {""});
        LINKS.put("hu", new String[] {""});
    }

    /** Little words that lose their vowel and lean on the next one: l'homme, dell'acqua. */
    private static final Map<String, List<String>> ELISIONS = new HashMap<>();
    static {
        ELISIONS.put("fr", Arrays.asList("l'", "d'", "j'", "m'", "t'", "s'", "n'", "c'", "ç'", "qu'", "jusqu'", "lorsqu'",
                "puisqu'", "quoiqu'"));
        ELISIONS.put("it", Arrays.asList("l'", "d'", "c'", "m'", "t'", "s'", "v'", "n'", "un'", "dell'", "all'", "dall'",
                "nell'", "sull'", "coll'", "quell'", "quest'", "bell'", "anch'", "com'", "cos'", "dov'", "quand'", "tutt'",
                "senz'", "mezz'", "sant'", "nessun'", "qualcun'", "gl'", "gliel'", "sott'", "buon'", "grand'"));
        ELISIONS.put("ca", Arrays.asList("l'", "d'", "m'", "t'", "s'", "n'"));
    }

    /** How people write these letters when their keyboard has none: fuer, smoerrebroed, foeraeldrar. */
    private static final Map<String, String[]> SPELLED_OUT = new HashMap<>();
    static {
        SPELLED_OUT.put("de", new String[] {"ae", "ä", "oe", "ö", "ue", "ü", "ss", "ß"});
        SPELLED_OUT.put("da", new String[] {"ae", "æ", "oe", "ø", "aa", "å"});
        SPELLED_OUT.put("nb", SPELLED_OUT.get("da"));
        SPELLED_OUT.put("sv", new String[] {"ae", "ä", "oe", "ö", "aa", "å"});
    }

    private Languages() {
    }

    /** The language of a layout or a locale ("pt_BR" → "pt"), or null if there are no words for it. */
    public static String of(final String locale) {
        if (locale == null) return null;
        int end = 0;
        while (end < locale.length() && Character.isLetter(locale.charAt(end))) end++;
        String lang = locale.substring(0, end).toLowerCase(Locale.ROOT);
        if ("no".equals(lang)) lang = "nb";
        return ALL.contains(lang) ? lang : null;
    }

    /** Each language in its own name: English, Polski, Українська. */
    public static String nameOf(final String lang) {
        final Locale locale = new Locale(lang);
        final String name = locale.getDisplayLanguage(locale);
        return name.isEmpty() ? lang : name.substring(0, 1).toUpperCase(locale) + name.substring(1);
    }

    static String[] rowsOf(final String lang) {
        final String[] rows = ROWS.get(lang);
        return rows == null ? QWERTY : rows;
    }

    /** What may stand between the parts of a compound, or null if the language doesn't glue words together. */
    static String[] linksOf(final String lang) {
        return LINKS.get(lang);
    }

    /** How many characters of the word are such a little word with its apostrophe; mostly 0. */
    static int elision(final String lang, final String lower) {
        final List<String> all = ELISIONS.get(lang);
        if (all == null) return 0;
        final int n = lower.indexOf('\'') + 1;
        return n > 0 && n < lower.length() && all.contains(lower.substring(0, n)) ? n : 0;
    }

    /** What the word may be if some of its letters are spelled out: fuer → für. Mostly nothing. */
    static Set<String> notSpelledOut(final String lang, final String lower) {
        final String[] pairs = SPELLED_OUT.get(lang);
        if (pairs == null) return Collections.emptySet();
        final Set<String> all = new LinkedHashSet<>();
        all.add(lower);
        for (int i = 1; i < lower.length(); i++) {
            for (int p = 0; p < pairs.length; p += 2) {
                if (!lower.startsWith(pairs[p], i - 1)) continue;
                // from the end, so that what's before it keeps its place
                final int end = lower.length() - i - 1;
                for (String w : new ArrayList<>(all)) {
                    final int at = w.length() - end - 2;
                    if (all.size() < 32 && at >= 0 && w.startsWith(pairs[p], at)) {
                        all.add(w.substring(0, at) + pairs[p + 1] + w.substring(at + 2));
                    }
                }
            }
        }
        all.remove(lower);
        return all;
    }

    /** Can a word have such a little one before it? l'homme, l'eau, but la mer. */
    static boolean canLean(final String word) {
        return "aeiouyhœæ".indexOf(CostModel.plain(word.charAt(0))) >= 0;
    }

    private static int scriptOf(final String lang) {
        return "uk".equals(lang) || "bg".equals(lang) ? 1 : "el".equals(lang) ? 2 : 0;
    }

    /** Those with a context model that can be mistaken for each other, so there's something to detect. */
    public static List<String> detectable() {
        final List<String> all = new ArrayList<>();
        for (String a : WITH_CONTEXT) {
            for (String b : WITH_CONTEXT) {
                if (!a.equals(b) && shareAlphabet(a, b) && !all.contains(a)) all.add(a);
            }
        }
        return all;
    }

    /** Can both be typed with (nearly) the same letters? */
    public static boolean shareAlphabet(final String a, final String b) {
        return scriptOf(a) == scriptOf(b);
    }
}
