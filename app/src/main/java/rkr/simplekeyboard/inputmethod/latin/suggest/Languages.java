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

    /**
     * Languages whose context model (for the context check, better autocorrect and language
     * detection) is in the app. The others need a {@link LanguageFile}.
     */
    public static final List<String> WITH_CONTEXT = Collections.unmodifiableList(Arrays.asList("en", "pl", "uk"));

    /** ...and words for {@link Science}. */
    public static final List<String> WITH_SCIENCE = WITH_CONTEXT;

    /** ...and which of them also have a {@link GrammarModel}, for their many endings. */
    static final List<String> WITH_GRAMMAR = Collections.unmodifiableList(Arrays.asList("pl", "uk"));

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
        // the layout with all the letters; the other one is the same without the last key of each row
        ROWS.put("uk", new String[] {"йцукенгшщзхї", "фівапролджє'", " ячсмитьбюґ"});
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

    private static final Map<String, String> ONE_LETTER = new HashMap<>();
    static {
        ONE_LETTER.put("en", "ai");
        ONE_LETTER.put("pl", "aiouwz");
        ONE_LETTER.put("uk", "абвєжзійоуя");
        ONE_LETTER.put("bg", "авеиосуя");
        ONE_LETTER.put("ca", "aioeuyàéò");
        ONE_LETTER.put("cs", "aikosuvz");
        ONE_LETTER.put("da", "iå");
        ONE_LETTER.put("el", "οηαω");
        ONE_LETTER.put("es", "aeouy");
        ONE_LETTER.put("fr", "aày");
        ONE_LETTER.put("gl", "aeoáéóu");
        ONE_LETTER.put("hr", "aikosu");
        ONE_LETTER.put("hu", "aős");
        ONE_LETTER.put("is", "áíó");
        ONE_LETTER.put("it", "aeèio");
        ONE_LETTER.put("lt", "oįų");
        ONE_LETTER.put("nb", "iå");
        ONE_LETTER.put("pt", "aeoàéó");
        ONE_LETTER.put("ro", "aeo");
        ONE_LETTER.put("sk", "aikosuvz");
        ONE_LETTER.put("sl", "aoszvkh");
        ONE_LETTER.put("sr", "aikosuаикосу");
        ONE_LETTER.put("sv", "iåö");
        ONE_LETTER.put("tr", "o");
    }

    /** Words that are just as often the beginning of a longer one: niedemokratyczny, понаднормовий, outcompete. */
    private static final Map<String, List<String>> PREFIXES = new HashMap<>();
    static {
        PREFIXES.put("en", Arrays.asList("out", "over", "under", "up", "down", "back", "self", "super", "trans", "inter",
                "non", "pre", "post", "anti", "air", "water", "well", "far", "re", "un"));
        PREFIXES.put("pl", Arrays.asList("nie", "przeciw", "ponad", "poza", "przed", "pod", "nad", "między", "samo", "super",
                "euro", "trans", "radio", "wideo", "foto", "auto", "średnio", "pół", "półtora", "około", "nowo", "jedno",
                "północno", "południowo", "wschodnio", "zachodnio", "do", "na", "po", "za", "od", "u", "w", "z"));
        PREFIXES.put("uk", Arrays.asList("не", "проти", "понад", "поза", "перед", "під", "над", "між", "само", "супер",
                "євро", "радіо", "відео", "фото", "авто", "кіно", "до", "на", "по", "за", "від", "у", "в", "з"));
    }

    private Languages() {
    }

    /**
     * A lone letter that's no word, but the key next to one: я is every 20th word in Ukrainian, and ч never stands
     * alone. Null for all others.
     */
    static String lonelyNeighbour(final String lang, final String letter) {
        if (!"uk".equals(lang)) return null;
        return "ч".equals(letter) ? "я" : "ф".equals(letter) ? "і" : "щ".equals(letter) ? "з" : null;
    }

    /** An abbreviation typed without its full stops (eg: e.g.), or null. Only those that aren't words. */
    static String withFullStops(final String lang, final String lower) {
        if (!"en".equals(lang)) return null;
        return "eg".equals(lower) ? "e.g." : "ie".equals(lower) ? "i.e." : null;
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

    /** The keys right above the space bar, easy to hit instead of it. */
    static String aboveSpace(final String lang) {
        if ("uk".equals(lang)) return "смитьб"; // с on one layout, б on the other
        final String[] rows = rowsOf(lang);
        final StringBuilder out = new StringBuilder();
        for (int i = 2; i < rows.length; i += 4) { // Serbian has two alphabets
            final String row = rows[i].trim();
            final int from = Math.round(row.length() / 4f);
            out.append(row, from, Math.min(row.length(), from + 5));
        }
        return out.toString();
    }

    /** Words of one letter. The dictionaries have more of them, but those are abbreviations and leftovers. */
    static String oneLetterWords(final String lang) {
        final String all = ONE_LETTER.get(lang);
        return all == null ? "" : all;
    }

    static boolean isPrefix(final String lang, final String word) {
        final List<String> all = PREFIXES.get(lang);
        return all != null && all.contains(word);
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

    private static final String LONG_PRESS = "ąćęłńóśżźїґ";
    private static final String PLAIN = "acelnoszzіг";

    /** What you get if you don't long-press the key long enough: ż → z, é → e. Letters with their own key stay. */
    static char withoutLongPress(final String lang, final char c) {
        if ("pl".equals(lang) || "uk".equals(lang) || "en".equals(lang)) {
            final int at = LONG_PRESS.indexOf(c);
            return at < 0 ? c : PLAIN.charAt(at);
        }
        for (String row : rowsOf(lang)) {
            if (row.indexOf(c) >= 0) return c;
        }
        return CostModel.plain(c);
    }

    /** Can a word have such a little one before it? l'homme, l'eau, but la mer. */
    static boolean canLean(final String word) {
        return "aeiouyhœæ".indexOf(CostModel.plain(word.charAt(0))) >= 0;
    }

    private static int scriptOf(final String lang) {
        return "uk".equals(lang) || "bg".equals(lang) ? 1 : "el".equals(lang) ? 2 : 0;
    }

    /** Those of these languages that can be mistaken for each other, so there's something to detect. */
    public static List<String> detectable(final List<String> withContext) {
        final List<String> all = new ArrayList<>();
        for (String a : withContext) {
            for (String b : withContext) {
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
