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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A downloaded context model for one language. The keyboard has no internet access, so the browser
 * downloads it and you choose the file. It has to be exactly one of those on the keyboard's own list
 * (assets/languages.txt, written by tools/context/language_file.py): anything else is refused. Pure Java.
 */
public final class LanguageFile {
    /** Where the model starts, see tools/context/language_file.py. */
    static final int HEADER = 32;
    private static final long MAGIC = 0x4B4C41574F4C4E47L; // KLAWOLNG
    private static final int FORMAT = 1;

    /** Why a file can't be used. */
    public enum Problem {
        /** Something else entirely. */
        NOT_ONE,
        /** Cut off or changed on the way. */
        DAMAGED,
        /** Made for a newer keyboard. */
        NEWER
    }

    public static final class ProblemException extends IOException {
        public final Problem problem;

        ProblemException(final Problem problem) {
            super(problem.name());
            this.problem = problem;
        }
    }

    public final String lang;
    /** Better models for the same language have higher numbers. */
    public final int number;
    public final long size;
    /** What it's called on the download page. */
    final String name;
    private final String mSha256;

    LanguageFile(final String lang, final int number, final long size, final String sha256, final String name) {
        this.lang = lang;
        this.number = number;
        this.size = size;
        mSha256 = sha256;
        this.name = name;
    }

    /** What it's called in the keyboard's own folder. */
    String fileName() {
        return lang + "-" + number + ".lang";
    }

    /** Reads the list: language, number, size, SHA-256 and name in each line. */
    public static List<LanguageFile> readList(final InputStream in) throws IOException {
        final List<LanguageFile> all = new ArrayList<>();
        final BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String line = r.readLine(); line != null; line = r.readLine()) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            final String[] f = line.split(" ");
            all.add(new LanguageFile(f[0], Integer.parseInt(f[1]), Long.parseLong(f[2]), f[3], f[4]));
        }
        return Collections.unmodifiableList(all);
    }

    static Set<String> languages(final List<LanguageFile> list) {
        final Set<String> all = new LinkedHashSet<>();
        for (LanguageFile f : list) all.add(f.lang);
        return all;
    }

    /** The newest file for this language, or null if there's none. */
    static LanguageFile newest(final List<LanguageFile> list, final String lang) {
        LanguageFile best = null;
        for (LanguageFile f : list) {
            if (f.lang.equals(lang) && (best == null || f.number > best.number)) best = f;
        }
        return best;
    }

    /**
     * Copies the file to {@code to} and says which one it is. Throws a {@link ProblemException} if
     * it isn't on the list; then, as after any other failure, {@code to} is gone again. Looks at the
     * beginning first, so choosing a film by mistake doesn't fill up the phone.
     */
    static LanguageFile copy(final List<LanguageFile> list, final InputStream in, final File to) throws IOException {
        final byte[] head = new byte[HEADER];
        int n = 0;
        while (n < HEADER) {
            final int k = in.read(head, n, HEADER - n);
            if (k < 0) break;
            n += k;
        }
        final ByteBuffer h = ByteBuffer.wrap(head);
        if (n < 8 || h.getLong(0) != MAGIC) throw new ProblemException(Problem.NOT_ONE);
        if (n < HEADER) throw new ProblemException(Problem.DAMAGED);
        final String lang = new String(head, 9, 3, StandardCharsets.US_ASCII).replace("\0", "");
        final int number = h.getInt(12);
        LanguageFile known = null;
        for (LanguageFile f : list) {
            if (f.lang.equals(lang) && f.number == number) known = f;
        }
        if (known == null || head[8] != FORMAT) {
            final LanguageFile newest = newest(list, lang);
            throw new ProblemException(head[8] > FORMAT || newest == null || number > newest.number
                    ? Problem.NEWER : Problem.DAMAGED);
        }
        boolean ok = false;
        try (OutputStream out = new FileOutputStream(to)) {
            final MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long size = 0;
            final byte[] buf = new byte[1 << 16];
            System.arraycopy(head, 0, buf, 0, HEADER);
            for (n = HEADER; n > 0 && size <= known.size; n = in.read(buf)) {
                sha.update(buf, 0, n);
                out.write(buf, 0, n);
                size += n;
            }
            if (size != known.size || !hex(sha.digest()).equals(known.mSha256)) {
                throw new ProblemException(Problem.DAMAGED);
            }
            ok = true;
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e); // every Android has it
        } finally {
            if (!ok) to.delete();
        }
        return known;
    }

    private static String hex(final byte[] bytes) {
        final StringBuilder sb = new StringBuilder(2 * bytes.length);
        for (byte b : bytes) sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return sb.toString();
    }
}
