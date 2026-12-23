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
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Words you added yourself, for one language. Nothing is ever added automatically.
 * Stored as a plain UTF-8 text file (one word per line) in the app's private storage.
 */
public final class UserDictionary {
    private final File mFile;
    private final Locale mLocale;
    /** lowercase → word as you added it (keeps capitals of names like "Kubernetes"). */
    private final Map<String, String> mWords = new TreeMap<>();

    public UserDictionary(final File file, final Locale locale) {
        mFile = file;
        mLocale = locale;
        load();
    }

    private void load() {
        if (mFile == null || !mFile.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(mFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                final String w = line.trim();
                if (!w.isEmpty()) mWords.put(w.toLowerCase(mLocale), w);
            }
        } catch (IOException e) {
            // unreadable file: start empty, never crash the keyboard
        }
    }

    private void save() {
        if (mFile == null) return;
        final File tmp = new File(mFile.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            for (String word : mWords.values()) {
                w.write(word);
                w.write('\n');
            }
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(mFile);
    }

    public synchronized boolean add(final String word) {
        final String w = word.trim();
        if (w.isEmpty()) return false;
        mWords.put(w.toLowerCase(mLocale), w);
        save();
        return true;
    }

    /** Adds many at once, for a backup. */
    synchronized void addAll(final List<String> words) {
        for (String word : words) {
            final String w = word.trim();
            if (!w.isEmpty()) mWords.put(w.toLowerCase(mLocale), w);
        }
        save();
    }

    public synchronized void remove(final String word) {
        if (mWords.remove(word.toLowerCase(mLocale)) != null) save();
    }

    public synchronized boolean containsLower(final String lower) {
        return mWords.containsKey(lower);
    }

    /** The word as you added it, or null. */
    public synchronized String originalOf(final String lower) {
        return mWords.get(lower);
    }

    public synchronized List<String> words() {
        return Collections.unmodifiableList(new ArrayList<>(mWords.values()));
    }

    public synchronized List<String> lowercaseWords() {
        return new ArrayList<>(mWords.keySet());
    }
}
