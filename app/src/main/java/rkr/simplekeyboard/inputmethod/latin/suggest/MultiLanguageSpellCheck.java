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
import java.util.Collections;
import java.util.List;

/**
 * Spell checking for people who mix languages. Android usually asks the spell checker in the
 * system language only, so a word counts as correct if ANY of the languages knows it
 * (Ukrainian in a Polish-language phone, English words in Polish text...). Only when none do,
 * it's a typo, with suggestions from the first language whose alphabet can write the word.
 * Words no language can write (Greek, emoji...) are never flagged. Pure Java, unit tested.
 */
public final class MultiLanguageSpellCheck {

    public static final class Verdict {
        public final boolean known;
        public final List<String> suggestions;

        Verdict(final boolean known, final List<String> suggestions) {
            this.known = known;
            this.suggestions = suggestions;
        }
    }

    private static final Verdict KNOWN = new Verdict(true, Collections.<String>emptyList());

    private MultiLanguageSpellCheck() {
    }

    /** @param suggesters the session's language first, then the others */
    public static Verdict check(final String word, final List<Suggester> suggesters, final int limit) {
        Suggester speller = null;
        for (Suggester s : suggesters) {
            if (s == null) continue;
            if (s.isKnown(word) || s.isExpressive(word)) return KNOWN;
            if (speller == null && s.canSpell(word)) speller = s;
        }
        if (speller == null) return KNOWN;
        final Suggester.Result r = speller.suggest(word, Math.max(1, limit));
        final List<String> list = new ArrayList<>();
        if (r.autoCorrection != null) list.add(r.autoCorrection);
        for (String s : r.suggestions) {
            if (!list.contains(s)) list.add(s);
        }
        return new Verdict(false, list);
    }
}
