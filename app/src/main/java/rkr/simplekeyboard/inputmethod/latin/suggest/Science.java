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

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Words from chemistry, physics, biology, medicine, maths, geology and astronomy, for people who write about that.
 * The list (assets/science, made by tools/science.py) also says which words hardly anybody else uses. Names of
 * compounds are endless, so those are taken apart: di|chloro|methane, tri|nitro|toluene.
 */
final class Science {
    /** Rarer than every word on the list. */
    private static final int PUT_TOGETHER = 1;
    private static final int MIN_BASE = 4;
    private static final int OFFERED = 10; // bases rarer than that aren't worth a try
    private static final int MAX_HEADS = 5;
    // how many words back one still tells what this text is about, and how many of them make it certain
    private static final int LOOK_BACK = 14;
    private static final int CERTAIN = 2;
    // points, see Suggester: 17 is 10 times as likely
    private static final float PER_WORD = 14f;

    /** What compounds begin with. A chemical word has to follow, or another one of these. */
    private static final Map<String, Set<String>> GROUPS = new HashMap<>();
    /** What makes a new word of any other one: nanoparticle, biocompatible. */
    private static final Map<String, Set<String>> PREFIXES = new HashMap<>();
    private static final Map<String, Pattern> COMPOUND_ENDINGS = new HashMap<>();

    static {
        GROUPS.put("en", set("mono di tri tetra penta hexa hepta octa nona deca bis tris tetrakis methyl ethyl propyl isopropyl "
                + "cyclopropyl butyl isobutyl pentyl hexyl cyclohexyl heptyl octyl nonyl decyl dodecyl phenyl benzyl vinyl allyl "
                + "acetyl benzoyl formyl acryloyl tosyl mesyl trityl silyl siloxy chloro bromo fluoro iodo nitro nitroso amino "
                + "imino hydroxy methoxy ethoxy propoxy butoxy phenoxy acetoxy epoxy oxo keto thio mercapto cyano azido azo diazo "
                + "carboxy carbonyl sulfo sulfonyl phospho phosphono boro cyclo bicyclo iso neo ortho meta para cis trans hydro "
                + "dihydro tetrahydro hexahydro dehydro deoxy per hypo poly oligo naphthyl pyridyl furyl thienyl aza oxa thia"));
        GROUPS.put("pl", set("mono di tri tetra penta heksa hepta okta nona deka bis tris tetrakis metylo etylo propylo izopropylo "
                + "cyklopropylo butylo izobutylo pentylo heksylo cykloheksylo heptylo oktylo nonylo decylo dodecylo fenylo benzylo "
                + "winylo allilo acetylo benzoilo formylo sililo chloro bromo fluoro jodo nitro nitrozo amino imino hydroksy "
                + "metoksy etoksy propoksy butoksy fenoksy acetoksy epoksy okso keto tio merkapto cyjano azydo azo diazo karboksy "
                + "karbonylo sulfo sulfonylo fosfo fosfono boro cyklo bicyklo izo neo orto meta para cis trans hydro dihydro "
                + "tetrahydro heksahydro dehydro deoksy nad pod poli oligo naftylo pirydylo aza oksa tia"));
        GROUPS.put("uk", set("моно ди три тетра пента гекса гепта окта нона дека біс трис тетракіс метил етил пропіл ізопропіл "
                + "циклопропіл бутил ізобутил пентил гексил циклогексил гептил октил ноніл децил додецил феніл бензил вініл аліл "
                + "ацетил бензоїл форміл силіл хлор хлоро бром бромо фтор фторо флуоро йод йодо нітро нітрозо аміно іміно гідрокси "
                + "метокси етокси пропокси бутокси фенокси ацетокси епокси оксо кето тіо меркапто ціано азидо азо діазо карбокси "
                + "карбоніл сульфо сульфоніл фосфо фосфоно боро цикло біцикло ізо нео орто мета пара цис транс гідро дигідро "
                + "тетрагідро гексагідро дегідро дезокси пер гіпо полі оліго нафтил піридил аза окса тіа"));
        PREFIXES.put("en", set("nano micro pico femto macro meso bio geo thermo electro photo magneto hydro aero astro cryo cyto "
                + "neuro cardio immuno radio spectro chrono ferro piezo opto bi multi poly super ultra infra hyper hypo iso homo "
                + "hetero auto pseudo quasi endo exo intra inter extra trans sub anti non re pre photoelectro physico electrochemo"));
        PREFIXES.put("pl", set("nano mikro piko femto makro mezo bio geo termo elektro foto magneto hydro aero astro krio cyto "
                + "neuro kardio immuno radio spektro chrono ferro piezo opto bi multi wielo poli super ultra infra hiper hipo izo "
                + "homo hetero auto pseudo kwazi endo egzo ekso intra inter ekstra trans sub anty nie nisko wysoko jedno dwu trój "
                + "cztero pół nad pod współ fizyko"));
        PREFIXES.put("uk", set("нано мікро піко фемто макро мезо біо гео термо електро фото магніто магнето гідро аеро астро кріо "
                + "цито нейро кардіо імуно радіо спектро хроно феро п'єзо опто бі мульти багато полі супер ультра інфра гіпер гіпо "
                + "ізо гомо гетеро авто псевдо квазі ендо екзо інтра інтер екстра транс суб анти не низько високо одно дво три "
                + "чотири напів над під між спів фізико"));
        // what names of compounds end with, in all their forms
        COMPOUND_ENDINGS.put("en", Pattern.compile("(an|en|yn|ane|ene|yne|ol|diol|one|al|ate|ide|ite|ine|in|ium|yl|ole|oic|ic|"
                + "ose|ether|ester|phenol|phenyl|acid|siloxane|form)s?"));
        COMPOUND_ENDINGS.put("pl", Pattern.compile("(an|en|yn|in|ol|on|al|yl|il|ian|ek|k|yd|id|it|yt|am|ow|az|oz|ium|eter|ester|form)"
                + "(u|em|ie|y|i|ów|a|ę|ą|o|e|owi|om|ami|ach|ych|ego|ej|emu|ym|im|ymi)?"));
        COMPOUND_ENDINGS.put("uk", Pattern.compile("(ан|ен|ин|ін|ол|он|ал|ил|іл|ид|ід|ит|іт|ат|ам|ов|аз|оз|ій|етер|ефір|естер|форм)"
                + "(у|ом|і|и|ів|а|ою|о|ові|ам|ами|ах|ий|ого|ої|ому|им|их|ими|ь|ю|ем|я|ям|ями|ях|ею|є)?"));
    }

    /** In English these are only in the middle of a name: butan-2-ol. */
    private static final Pattern SHORT = Pattern.compile("(an|en|yn|in|ic)$");

    private static Set<String> set(final String words) {
        return new HashSet<>(Arrays.asList(words.split(" ")));
    }

    private final String mLang;
    private final TrieDictionary mWords;
    private final TrieDictionary mAll;

    /** @param all the language's ordinary dictionary */
    Science(final String lang, final TrieDictionary words, final TrieDictionary all) {
        mLang = lang;
        mWords = words;
        mAll = all;
    }

    TrieDictionary words() {
        return mWords;
    }

    /** How common it is, 0 if it's no science word. */
    int frequency(final String lower) {
        final int f = mWords.frequency(lower);
        return f > 0 ? f : isPutTogether(lower) ? PUT_TOGETHER : 0;
    }

    /** One that hardly anybody else uses: enthalpy, but not energy. */
    boolean isSpecial(final String lower) {
        // that's what the mark for capital letters is good for in this list
        return mWords.frequency(lower) > 0 ? mWords.isCapitalized(lower) : isPutTogether(lower);
    }

    /** The name of a compound, or nano- and the like with a word behind it. */
    boolean isPutTogether(final String lower) {
        return isCompound(lower, 0) || isDerived(lower);
    }

    private boolean isCompound(final String lower, final int heads) {
        final Set<String> groups = GROUPS.get(mLang);
        if (groups == null || heads >= MAX_HEADS) return false;
        for (int i = 2; i <= lower.length() - MIN_BASE; i++) {
            if (!groups.contains(lower.substring(0, i))) continue;
            final String rest = lower.substring(i);
            if (isBase(rest) || isCompound(rest, heads + 1)) return true;
        }
        return false;
    }

    private boolean isDerived(final String lower) {
        final Set<String> prefixes = PREFIXES.get(mLang);
        if (prefixes == null) return false;
        for (int i = 2; i <= lower.length() - MIN_BASE; i++) {
            if (!prefixes.contains(lower.substring(0, i))) continue;
            final String rest = lower.substring(i);
            if (mWords.frequency(rest) > 0 && mWords.isCapitalized(rest)) return true;
        }
        return false;
    }

    private boolean isBase(final String word) {
        return word.length() >= MIN_BASE && mWords.frequency(word) > 0 && endsLikeCompound(word)
                // English has the groups themselves on the list, too, and butan for butan-2-ol
                && (mLang.equals("en") || mWords.isCapitalized(word));
    }

    private boolean endsLikeCompound(final String base) {
        final Pattern p = COMPOUND_ENDINGS.get(mLang);
        for (int i = Math.max(0, base.length() - 9); i < base.length(); i++) {
            if (p.matcher(base).region(i, base.length()).matches()) return true;
        }
        return false;
    }

    /** dichlorome → dichloromethane. What's there already has to be the start of a compound for sure. */
    void completions(final String prefix, final int limit, final TrieDictionary.Collector out) {
        mWords.completions(prefix, limit, out);
        finish(prefix, 0, limit, out);
    }

    private void finish(final String prefix, final int from, final int limit, final TrieDictionary.Collector out) {
        final Set<String> groups = GROUPS.get(mLang);
        if (groups == null) return;
        for (int i = from + 2; i <= prefix.length() - 2; i++) {
            if (!groups.contains(prefix.substring(from, i))) continue;
            final String head = prefix.substring(0, i);
            // after just di or tri everything could follow
            if (i >= MIN_BASE) {
                mWords.completions(prefix.substring(i), limit, (w, f, cost) -> {
                    // dichloromethane, not dichloromedian
                    if (f >= OFFERED && isBase(w) && !(mLang.equals("en") && SHORT.matcher(w).find())) {
                        out.add(head + w, PUT_TOGETHER + f / 10, 0f);
                    }
                });
            }
            finish(prefix, i, limit, out);
        }
    }

    private static final Pattern LOCANT = Pattern.compile("\\d+[a-zа-яα-ω]?[′']*|\\p{L}|n[′']*");
    private static final Set<String> ISOMERS = set("cis trans tert sec sek iso izo ortho orto meta para alpha alfa beta gamma delta "
            + "omega syn anti endo exo egzo rac meso mezo цис транс трет втор ізо орто мета пара альфа бета гамма дельта омега "
            + "син анти ендо екзо рац мезо");

    /** What's before a dash in the name of a compound: 2,4,6-, N,N-, cis-, 1-chloro-2-. Without that last dash. */
    boolean isLocant(final String lower) {
        if (lower.isEmpty()) return false;
        for (String part : lower.split("[-,]", -1)) {
            if (!LOCANT.matcher(part).matches() && !ISOMERS.contains(part) && !isGroups(part)) return false;
        }
        return true;
    }

    /** chloro, dichloro, trifluoromethyl: nothing but groups. */
    private boolean isGroups(final String lower) {
        final Set<String> groups = GROUPS.get(mLang);
        if (groups == null) return false;
        if (groups.contains(lower)) return true;
        for (int i = 2; i < lower.length() - 1; i++) {
            if (groups.contains(lower.substring(0, i)) && isGroups(lower.substring(i))) return true;
        }
        return false;
    }

    /** How much more likely a science word is now, after these words: nothing, or 14 to 28 points. */
    float mood(final List<String> before) {
        int n = 0;
        for (int i = before.size() - 1; i >= 0 && i >= before.size() - LOOK_BACK && n < CERTAIN; i--) {
            if (isSpecial(before.get(i))) n++;
        }
        return n * PER_WORD;
    }
}
