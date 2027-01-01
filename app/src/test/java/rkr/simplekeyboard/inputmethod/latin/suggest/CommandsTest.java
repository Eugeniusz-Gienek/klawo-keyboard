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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** With the real list of commands. */
public class CommandsTest {
    private final Commands mLinux = read(Commands.LINUX);

    private static Commands read(final String system) {
        try (InputStream in = new FileInputStream("src/main/assets/commands.txt")) {
            return Commands.read(in, system);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private List<String> after(final String line) {
        return mLinux.suggest(line, 3).words;
    }

    private String first(final String line) {
        final List<String> all = after(line);
        return all.isEmpty() ? null : all.get(0);
    }

    @Test
    public void commands() {
        assertEquals("systemctl", first("sys"));
        assertEquals("git", first("gi"));
        assertEquals("emerge", first("eme"));
        assertEquals("grep", first("ps aux | gr"));
        assertEquals("make", first("cd src && mak"));
        assertEquals("apt", first("sudo ap"));
        assertEquals("psql", first("sudo -u postgres ps"));
        assertEquals("python3", first("LANG=C timeout 5 python"));
        assertEquals("systemctl", first("man sys"));
        assertEquals(Collections.singletonList("uname"), after("unam")); // and no uname26
        // finished, and no cdecl or mcfly
        assertEquals(Collections.emptyList(), after("cd"));
        assertEquals(Collections.emptyList(), after("mc"));
        assertEquals("lsblk", first("ls"));
        // nothing typed, nothing to say
        assertEquals(Collections.emptyList(), after(""));
        assertEquals(Collections.emptyList(), after("sudo "));
    }

    @Test
    public void subcommandsAndOptions() {
        assertEquals(Arrays.asList("status", "restart", "start"), after("systemctl "));
        assertEquals("restart", first("sudo systemctl re"));
        assertEquals("restart", first("systemctl --user re"));
        assertEquals("compose", first("docker com"));
        assertEquals("up", first("docker compose "));
        assertEquals("--message", first("git commit --m"));
        assertEquals("@world", first("sudo emerge -avuDN "));
        assertEquals("restart", first("rc-service sshd re"));
        // file names and the like are none of our business
        assertEquals(Collections.emptyList(), after("systemctl restart ng"));
        assertEquals(Collections.emptyList(), after("nano /etc/fs"));
        assertEquals(Collections.emptyList(), after("git commit -m 'some"));
        assertEquals(Collections.emptyList(), after("echo hel"));
    }

    @Test
    public void slips() {
        final Commands.Result r = mLinux.suggest("sudo sytemctl", 3);
        assertEquals(Collections.singletonList("systemctl"), r.words);
        assertEquals("sytemctl".length(), r.typed);
        assertEquals("restart", first("systemctl restrat"));
        assertEquals("htop", first("hotp"));
        assertNull(first("./run"));
    }

    @Test
    public void inText() {
        assertEquals("restart", mLinux.suggestInText("then run systemctl re", 3).words.get(0));
        assertEquals("rsync", mLinux.suggestInText("Copy it with rs", 3).words.get(0));
        assertEquals("journalctl", mLinux.suggestInText("look there (jour", 3).words.get(0));
        assertEquals(4, mLinux.suggestInText("look there (jour", 3).typed);
        assertEquals(Collections.emptyList(), mLinux.suggestInText("and then ", 3).words);
    }

    @Test
    public void yoursComeFirst() {
        final WordCounts counts = new WordCounts(null);
        mLinux.setCounts(counts);
        assertEquals("status", first("git "));
        for (String line : new String[] {"git push", "sudo git push --tags", "cd x && git push"}) {
            for (String used : mLinux.usedIn(line)) counts.add(used);
        }
        assertEquals("push", first("git "));
        assertEquals(3, counts.count("git push"));
        assertEquals(1, counts.count("sudo"));
    }

    /** Only what's in the list: no names, no files, nothing in quotes, and no passwords. */
    @Test
    public void nothingElseIsCounted() {
        assertEquals(Arrays.asList("sudo", "systemctl", "systemctl restart"), mLinux.usedIn("sudo systemctl restart my-secret"));
        assertEquals(Arrays.asList("mysql"), mLinux.usedIn("mysql -u root -phunter2"));
        assertEquals(Collections.emptyList(), mLinux.usedIn("hunter2"));
        assertEquals(Collections.emptyList(), mLinux.usedIn(""));
        assertEquals(Arrays.asList("cat", "grep"), mLinux.usedIn("cat diary.txt | grep 'dear diary'"));
    }

    @Test
    public void meantInAText() {
        for (String w : new String[] {"cp", "wget", "rsync", "df", "htop", "sed", "Wget", "emerge"}) assertTrue(w, mLinux.isMeant(w));
        for (String w : new String[] {"teh", "aws", "qm", "fo", "adn"}) assertFalse(w, mLinux.isMeant(w));
        final WordCounts counts = new WordCounts(null);
        counts.add("qm");
        mLinux.setCounts(counts);
        assertTrue(mLinux.isMeant("qm"));
    }

    @Test
    public void otherSystems() {
        final Commands windows = read(Commands.WINDOWS), mac = read(Commands.MACOS), android = read(Commands.ANDROID);
        assertEquals("ipconfig", windows.suggest("ipc", 3).words.get(0));
        assertEquals("Get-ChildItem", windows.suggest("get-ch", 3).words.get(0));
        assertEquals(Collections.emptyList(), windows.suggest("systemc", 3).words);
        assertEquals("brew", mac.suggest("bre", 3).words.get(0));
        assertEquals("install", mac.suggest("brew in", 3).words.get(0));
        assertEquals("dumpsys", android.suggest("dump", 3).words.get(0));
        assertEquals("list", android.suggest("pm ", 3).words.get(0));
        assertEquals(Collections.emptyList(), android.suggest("systemc", 3).words);
    }

    @Test
    public void theLine() {
        final TypedLine line = new TypedLine();
        type(line, "sudo ls\n", 0);
        assertTrue(line.maybePassword());
        type(line, "hunter2", 1000);
        assertNull(line.get());
        assertNull(type(line, "\n", 2000)); // that's not for counting
        assertEquals("", line.get());
        type(line, "sudo ls\n", 60_000); // sudo knows you now
        assertFalse(line.maybePassword());
        type(line, "gti", 61_000);
        line.delete(2);
        type(line, "it", 62_000);
        assertEquals("git", line.get());
        line.cursorMoved();
        assertNull(line.get());
        assertNull(type(line, "\n", 63_000));
        assertEquals("ls -l", type(line, "ls -l\n", 64_000));
        type(line, "sudo ls\n", 3_600_000); // an hour later it asks again
        assertTrue(line.maybePassword());
        type(line, "\n", 3_600_001);
        type(line, "ssh server\n", 3_600_002);
        assertTrue(line.maybePassword());
        type(line, "\n", 3_600_003);
        type(line, "systemc\t", 3_600_004); // the shell goes on by itself
        assertNull(line.get());
    }

    private static String type(final TypedLine line, final String s, final long now) {
        String finished = null;
        for (char c : s.toCharArray()) finished = line.type(c, now);
        return finished;
    }
}
