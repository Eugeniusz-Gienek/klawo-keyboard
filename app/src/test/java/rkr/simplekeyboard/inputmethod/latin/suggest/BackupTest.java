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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

public class BackupTest {
    private static final char[] PASSWORD = "Kawa z mlekiem, żółta łódź".toCharArray();

    private static Backup sample() {
        final Backup b = new Backup();
        b.words.put("pl", Arrays.asList("Klawo", "gęślą", "tab\there", "back\\slash"));
        b.words.put("uk", Arrays.asList("п'єц"));
        final Map<String, Integer> counts = new HashMap<>();
        counts.put("кава", 42);
        counts.put("файно", 7);
        b.counts.put("uk", counts);
        b.settings.put("pref_auto_correct", true);
        b.settings.put("pref_height", 1.25f);
        b.settings.put("pref_color", -16711936);
        b.settings.put("pref_time", 5_000_000_000L);
        b.settings.put("pref_enabled_subtypes", "pl:qwerty;uk:east_slavic\nen");
        b.settings.put("pref_set", new HashSet<>(Arrays.asList("a", "b\tc")));
        return b;
    }

    @Test
    public void comesBackAsItWas() throws Exception {
        final Backup in = sample();
        final Backup out = Backup.decrypt(in.encrypt(PASSWORD, 1000), PASSWORD);
        assertEquals(in.words, out.words);
        assertEquals(in.counts, out.counts);
        assertEquals(in.settings, out.settings);
        assertEquals(5, out.wordTotal());
        assertEquals(2, out.countTotal());
    }

    @Test
    public void saysNothingWithoutThePassword() throws Exception {
        final byte[] file = sample().encrypt(PASSWORD, 1000);
        final String raw = new String(file, StandardCharsets.ISO_8859_1);
        assertFalse(raw.contains("Klawo") || raw.contains("pref_"));
        try {
            Backup.decrypt(file, "Kawa z mlekiem".toCharArray());
            fail("wrong password accepted");
        } catch (Backup.WrongPasswordException expected) {
            // good
        }
        // two backups of the same things look completely different
        assertFalse(Arrays.equals(file, sample().encrypt(PASSWORD, 1000)));
    }

    @Test
    public void noticesEveryChange() throws Exception {
        final byte[] file = sample().encrypt(PASSWORD, 1000);
        for (int at : new int[] {12, 20, 30, 45, file.length / 2, file.length - 1}) {
            final byte[] bad = file.clone();
            bad[at] ^= 1;
            try {
                Backup.decrypt(bad, PASSWORD);
                fail("changed byte " + at + " accepted");
            } catch (Backup.WrongPasswordException expected) {
                // good
            }
        }
        for (byte[] bad : new byte[][] {{}, "hello world".getBytes(StandardCharsets.UTF_8), Arrays.copyOf(file, 20)}) {
            try {
                Backup.decrypt(bad, PASSWORD);
                fail("not a backup, but accepted");
            } catch (IOException expected) {
                // good
            }
        }
    }

    /** Against the published test vector (RFC 7914, section 11). */
    @Test
    public void keyIsStandardPbkdf2() throws Exception {
        final byte[] key = Backup.pbkdf2("passwd".getBytes(StandardCharsets.US_ASCII),
                "salt".getBytes(StandardCharsets.US_ASCII), 1);
        final byte[] expected = {0x55, (byte) 0xac, 0x04, 0x6e, 0x56, (byte) 0xe3, 0x08, (byte) 0x9f, (byte) 0xec, 0x16,
                (byte) 0x91, (byte) 0xc2, 0x25, 0x44, (byte) 0xb6, 0x05, (byte) 0xf9, 0x41, (byte) 0x85, 0x21, 0x6d,
                (byte) 0xde, 0x04, 0x65, (byte) 0xe6, (byte) 0x8b, (byte) 0x9d, 0x57, (byte) 0xc2, 0x0d, (byte) 0xac, (byte) 0xbc};
        assertArrayEquals(expected, key);
    }

    @Test
    public void mergesWithWhatIsThere() {
        final WordCounts counts = new WordCounts(null);
        for (int i = 0; i < 10; i++) counts.add("кава");
        final Map<String, Integer> more = new HashMap<>();
        more.put("кава", 3);
        more.put("файно", 7);
        counts.merge(more);
        assertEquals(10, counts.count("кава"));
        assertEquals(7, counts.count("файно"));
        final UserDictionary words = new UserDictionary(null, new Locale("pl"));
        words.add("Klawo");
        words.addAll(Arrays.asList("klawo", "gwara", " "));
        assertEquals(Arrays.asList("gwara", "klawo"), words.words());
        assertTrue(words.containsLower("gwara"));
    }
}
