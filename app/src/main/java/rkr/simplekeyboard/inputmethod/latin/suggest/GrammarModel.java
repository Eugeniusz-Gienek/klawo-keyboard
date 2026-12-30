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

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Knows which endings go together: нова машина, but нову машину; я зробив, вона зробила. The word model only knows
 * pairs of words it has seen, and Ukrainian has far too many forms for that. This one looks at the endings instead
 * (the last letters of each word), and at the little words that decide them (я, вона, на, у...), so it also knows
 * pairs nobody ever wrote.
 *
 * It's the same kind of file as {@link ContextModel}, built by tools/context/grammar.sh from the same text, with
 * every word but the most common ones replaced by "~" and its ending. Pure Java, unit tested.
 */
final class GrammarModel {
    // how many last letters of a word of six or more make its ending
    private static final int ENDING = 3;

    private final ContextModel mModel;
    private final boolean mCyrillic;

    /** @param lang the language of the model: which words are its own and get replaced by their endings */
    GrammarModel(final ByteBuffer data, final String lang) throws IOException {
        mModel = new ContextModel(data);
        mCyrillic = "uk".equals(lang);
    }

    /** How many of the words before it count. */
    int lookBack() {
        return mModel.order() - 1;
    }

    /**
     * What this model sees of a word, lowercase as in the dictionary: itself if it's common or not in this
     * language's letters, else its ending (two letters for words of four or five letters, one for shorter ones).
     */
    long token(final String lower) {
        final long itself = ContextModel.hash(lower);
        if (lower.isEmpty() || !isOwn(lower.charAt(0)) || mModel.has(itself)) return itself;
        final int n = lower.length();
        int k = n >= 6 ? ENDING : n >= 4 ? 2 : 1;
        if (n >= 6 && (lower.endsWith("ся") || lower.endsWith("сь"))) k++;
        return ContextModel.hash("~" + lower.substring(n - Math.min(k, n)));
    }

    /** Same as tools/context/grammar.cpp. */
    private boolean isOwn(final char c) {
        return mCyrillic ? c >= 0x400 && c <= 0x4FF : (c >= 'a' && c <= 'z') || (c >= 0xC0 && c <= 0x17F);
    }

    /** log10 of how likely this ending is after these ones ({@code before[from..to)}, the oldest first). */
    float probability(final long[] before, final int from, final int to, final long token) {
        return mModel.probability(before, from, to, token);
    }

    float unigram(final long token) {
        return mModel.unigram(token);
    }
}
