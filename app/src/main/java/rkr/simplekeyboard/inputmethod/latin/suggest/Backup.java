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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Everything personal in one file: your words, your favourite words and the settings. The file is
 * encrypted with your password and can't be read, or changed unnoticed, without it.
 *
 *     "KLAWO1\n"  int rounds  16 bytes salt  12 bytes nonce  AES-256-GCM(gzip(contents))
 *
 * The key is PBKDF2-HMAC-SHA256(password in UTF-8, salt, rounds), and everything before the
 * encrypted part is authenticated, too. Pure Java, unit tested.
 */
public final class Backup {
    private static final byte[] MAGIC = "KLAWO1\n".getBytes(StandardCharsets.US_ASCII);
    private static final int ROUNDS = 600_000;
    private static final int MAX_ROUNDS = 10_000_000;
    private static final int SALT = 16;
    private static final int NONCE = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_CONTENTS = 32 << 20;

    /** The password is wrong, or the file was damaged: there's no telling which. */
    public static final class WrongPasswordException extends Exception {
    }

    /** language → your own words */
    public final Map<String, List<String>> words = new TreeMap<>();
    /** language → word → how often you used it */
    public final Map<String, Map<String, Integer>> counts = new TreeMap<>();
    /** key → Boolean, Integer, Long, Float, String or Set of String */
    public final Map<String, Object> settings = new TreeMap<>();

    public int wordTotal() {
        int n = 0;
        for (List<String> w : words.values()) n += w.size();
        return n;
    }

    public int countTotal() {
        int n = 0;
        for (Map<String, Integer> c : counts.values()) n += c.size();
        return n;
    }

    // ------------------------------------------------------------------ the file

    public byte[] encrypt(final char[] password) throws IOException, GeneralSecurityException {
        return encrypt(password, ROUNDS);
    }

    byte[] encrypt(final char[] password, final int rounds) throws IOException, GeneralSecurityException {
        final SecureRandom random = new SecureRandom();
        final byte[] salt = new byte[SALT];
        final byte[] nonce = new byte[NONCE];
        random.nextBytes(salt);
        random.nextBytes(nonce);
        final ByteArrayOutputStream file = new ByteArrayOutputStream();
        final DataOutputStream out = new DataOutputStream(file);
        out.write(MAGIC);
        out.writeInt(rounds);
        out.write(salt);
        out.write(nonce);
        final Cipher aes = cipher(Cipher.ENCRYPT_MODE, password, salt, rounds, nonce, file.toByteArray());
        final ByteArrayOutputStream zipped = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(zipped)) {
            zip.write(write().getBytes(StandardCharsets.UTF_8));
        }
        out.write(aes.doFinal(zipped.toByteArray()));
        return file.toByteArray();
    }

    public static boolean looksLikeOne(final byte[] file) {
        return file.length > MAGIC.length && Arrays.equals(Arrays.copyOf(file, MAGIC.length), MAGIC);
    }

    /** @throws IOException if the file isn't a backup at all */
    public static Backup decrypt(final byte[] file, final char[] password)
            throws IOException, GeneralSecurityException, WrongPasswordException {
        if (!looksLikeOne(file)) throw new IOException("Not a backup");
        final DataInputStream in = new DataInputStream(new ByteArrayInputStream(file));
        in.readFully(new byte[MAGIC.length]);
        final int rounds = in.readInt();
        if (rounds < 1 || rounds > MAX_ROUNDS) throw new IOException("Damaged backup");
        final byte[] salt = new byte[SALT];
        final byte[] nonce = new byte[NONCE];
        in.readFully(salt);
        in.readFully(nonce);
        final int header = MAGIC.length + 4 + SALT + NONCE;
        final Cipher aes = cipher(Cipher.DECRYPT_MODE, password, salt, rounds, nonce, Arrays.copyOf(file, header));
        final byte[] zipped;
        try {
            zipped = aes.doFinal(file, header, file.length - header);
        } catch (AEADBadTagException e) {
            throw new WrongPasswordException();
        }
        final ByteArrayOutputStream contents = new ByteArrayOutputStream();
        try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(zipped))) {
            final byte[] buf = new byte[1 << 14];
            int n;
            while ((n = zip.read(buf)) > 0) {
                contents.write(buf, 0, n);
                if (contents.size() > MAX_CONTENTS) throw new IOException("Too big");
            }
        }
        return read(new String(contents.toByteArray(), StandardCharsets.UTF_8));
    }

    private static Cipher cipher(final int mode, final char[] password, final byte[] salt, final int rounds,
            final byte[] nonce, final byte[] header) throws GeneralSecurityException {
        final Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(mode, new SecretKeySpec(pbkdf2(new String(password).getBytes(StandardCharsets.UTF_8), salt, rounds), "AES"),
                new GCMParameterSpec(TAG_BITS, nonce));
        aes.updateAAD(header);
        return aes;
    }

    /** The first (and only needed) 32 bytes. Android has it built in only since version 8. */
    static byte[] pbkdf2(final byte[] password, final byte[] salt, final int rounds) throws GeneralSecurityException {
        final Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password.length == 0 ? new byte[1] : password, "HmacSHA256"));
        mac.update(salt);
        byte[] u = mac.doFinal(new byte[] {0, 0, 0, 1});
        final byte[] key = u.clone();
        for (int i = 1; i < rounds; i++) {
            u = mac.doFinal(u);
            for (int k = 0; k < key.length; k++) key[k] ^= u[k];
        }
        return key;
    }

    // ------------------------------------------------------------------ the contents: lines of text

    private String write() {
        final StringBuilder sb = new StringBuilder("klawo-backup\t1\n");
        for (Map.Entry<String, List<String>> e : words.entrySet()) {
            for (String w : e.getValue()) line(sb, "word", e.getKey(), w);
        }
        for (Map.Entry<String, Map<String, Integer>> e : counts.entrySet()) {
            for (Map.Entry<String, Integer> c : e.getValue().entrySet()) {
                line(sb, "count", e.getKey(), c.getKey(), c.getValue().toString());
            }
        }
        for (Map.Entry<String, Object> e : settings.entrySet()) {
            final Object v = e.getValue();
            if (v instanceof Set) {
                final List<String> parts = new ArrayList<>(Arrays.asList("set", e.getKey()));
                for (Object o : (Set<?>) v) parts.add(o.toString());
                line(sb, parts.toArray(new String[0]));
            } else {
                line(sb, "setting", e.getKey(), v.getClass().getSimpleName(), v.toString());
            }
        }
        return sb.toString();
    }

    private static void line(final StringBuilder sb, final String... parts) {
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('\t');
            sb.append(parts[i].replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r"));
        }
        sb.append('\n');
    }

    private static String unescape(final String s) {
        if (s.indexOf('\\') < 0) return s;
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c != '\\' || i + 1 == s.length()) {
                sb.append(c);
                continue;
            }
            final char n = s.charAt(++i);
            sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n);
        }
        return sb.toString();
    }

    private static Backup read(final String text) throws IOException {
        final String[] lines = text.split("\n");
        if (!lines[0].startsWith("klawo-backup\t")) throw new IOException("Unknown contents");
        final Backup b = new Backup();
        for (int i = 1; i < lines.length; i++) {
            final String[] p = lines[i].split("\t", -1);
            for (int k = 0; k < p.length; k++) p[k] = unescape(p[k]);
            try {
                if ("word".equals(p[0]) && p.length == 3) {
                    if (!b.words.containsKey(p[1])) b.words.put(p[1], new ArrayList<>());
                    b.words.get(p[1]).add(p[2]);
                } else if ("count".equals(p[0]) && p.length == 4) {
                    if (!b.counts.containsKey(p[1])) b.counts.put(p[1], new HashMap<>());
                    final int n = Integer.parseInt(p[3]);
                    if (n > 0) b.counts.get(p[1]).put(p[2], n);
                } else if ("set".equals(p[0]) && p.length >= 2) {
                    b.settings.put(p[1], new HashSet<>(Arrays.asList(p).subList(2, p.length)));
                } else if ("setting".equals(p[0]) && p.length == 4) {
                    b.settings.put(p[1], value(p[2], p[3]));
                }
                // anything else comes from a newer version: skip it
            } catch (IllegalArgumentException e) {
                // one damaged line isn't worth losing the rest
            }
        }
        return b;
    }

    private static Object value(final String type, final String v) {
        switch (type) {
            case "Boolean": return Boolean.valueOf(v);
            case "Integer": return Integer.valueOf(v);
            case "Long": return Long.valueOf(v);
            case "Float": return Float.valueOf(v);
            case "String": return v;
            default: throw new IllegalArgumentException(type);
        }
    }
}
