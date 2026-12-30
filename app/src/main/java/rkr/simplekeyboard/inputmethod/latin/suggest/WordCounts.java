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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * How often you use which word, for one language, so your favourites come first.
 *
 * Only words the keyboard already knows are counted; what they stood next to, when and where is
 * not kept. The file lives in the app's private storage, in the folder Android never backs up or
 * moves to another phone, and can't be read before the phone is unlocked. Pure Java, unit tested.
 */
public final class WordCounts {
    // Old habits fade: when it gets too much, everything is halved and what's left with 0 is forgotten.
    private static final int MAX_WORDS = 5000;
    private static final int MAX_TOTAL = 50000;
    // How many typed words the general frequencies are worth against your own.
    private static final float GENERAL_WEIGHT = 2000f;
    // Boost in score points: 17 = 10 times likelier = half a wrong key. Grows slowly, stays small.
    private static final float MAX_BOOST = 17f;
    private static final float BOOST_PER_DOUBLING = 6f;
    private static final double LOG10_PER_POINT = 1 / 17.0;

    private final File mFile;
    private final Map<String, Integer> mCounts = new HashMap<>();
    private int mTotal;
    private boolean mChanged;

    /** @param file where to keep them, or null to only keep them in memory */
    public WordCounts(final File file) {
        mFile = file;
        load();
    }

    private void load() {
        if (mFile == null || !mFile.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(mFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                final int space = line.lastIndexOf(' ');
                if (space <= 0) continue;
                final int n = Integer.parseInt(line.substring(space + 1));
                if (n <= 0) continue;
                mCounts.put(line.substring(0, space), n);
                mTotal += n;
            }
        } catch (IOException | NumberFormatException e) {
            // damaged file: go on with what was readable, never crash the keyboard
        }
    }

    /** Writes them to the file if anything changed. Call it in the background. */
    public synchronized void save() {
        if (!mChanged || mFile == null) return;
        final File tmp = new File(mFile.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, Integer> e : mCounts.entrySet()) {
                w.write(e.getKey());
                w.write(' ');
                w.write(Integer.toString(e.getValue()));
                w.write('\n');
            }
        } catch (IOException e) {
            return;
        }
        if (tmp.renameTo(mFile)) mChanged = false;
    }

    public synchronized void add(final String lower) {
        final Integer n = mCounts.get(lower);
        mCounts.put(lower, n == null ? 1 : n + 1);
        mTotal++;
        mChanged = true;
        if (mTotal > MAX_TOTAL || mCounts.size() > MAX_WORDS) fade();
    }

    private void fade() {
        mTotal = 0;
        for (Iterator<Map.Entry<String, Integer>> i = mCounts.entrySet().iterator(); i.hasNext();) {
            final Map.Entry<String, Integer> e = i.next();
            final int half = e.getValue() / 2;
            if (half == 0) {
                i.remove();
            } else {
                e.setValue(half);
                mTotal += half;
            }
        }
    }

    /** Forgets everything, on the phone too. */
    public synchronized void clear() {
        mCounts.clear();
        mTotal = 0;
        mChanged = false;
        if (mFile == null) return;
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
        //noinspection ResultOfMethodCallIgnored
        new File(mFile.getPath() + ".tmp").delete();
    }

    /** All of them, for a backup. */
    synchronized Map<String, Integer> all() {
        return new HashMap<>(mCounts);
    }

    /** Takes over counts from a backup; where both know a word, the higher number stays. */
    synchronized void merge(final Map<String, Integer> counts) {
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            final int now = count(e.getKey());
            if (e.getValue() <= now) continue;
            mCounts.put(e.getKey(), e.getValue());
            mTotal += e.getValue() - now;
            mChanged = true;
        }
        while (mTotal > MAX_TOTAL || mCounts.size() > MAX_WORDS) fade();
    }

    /** How many words were counted; not what's counted about you, like the #he of я зробив. */
    public synchronized int size() {
        int n = 0;
        for (String w : mCounts.keySet()) if (!w.startsWith("#")) n++;
        return n;
    }

    public synchronized int count(final String lower) {
        final Integer n = mCounts.get(lower);
        return n == null ? 0 : n;
    }

    synchronized List<String> startingWith(final String prefix) {
        final List<String> out = new ArrayList<>();
        for (String w : mCounts.keySet()) {
            if (w.length() > prefix.length() && w.startsWith(prefix)) out.add(w);
        }
        return out;
    }

    /**
     * Score points for a word you use more than people do in general; never negative.
     *
     * @param frequency its bucket in the dictionary (1..127, 17 buckets = 10 times)
     */
    synchronized float boost(final String lower, final int frequency) {
        final Integer n = mCounts.get(lower);
        if (n == null) return 0f;
        // the most common word is about every 30th
        final double general = Math.pow(10, (frequency - 127) * LOG10_PER_POINT - 1.5);
        final double yours = (n + GENERAL_WEIGHT * general) / (mTotal + GENERAL_WEIGHT);
        final double points = Math.log10(yours / general) / LOG10_PER_POINT;
        final double most = Math.min(MAX_BOOST, BOOST_PER_DOUBLING * Math.log(n + 1) / Math.log(2));
        return (float) Math.max(0, Math.min(most, points));
    }
}
