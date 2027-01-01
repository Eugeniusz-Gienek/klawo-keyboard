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
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The commands of one system, with their subcommands and options, and what could come next on a command line. Made by
 * tools/commands.py from the tldr pages. It only ever suggests. Pure Java, unit tested.
 */
public final class Commands {
    public static final String LINUX = "linux";
    public static final String MACOS = "macos";
    public static final String WINDOWS = "windows";
    public static final String ANDROID = "android";

    // the command that follows is the real one
    private static final Set<String> WRAPPERS = new HashSet<>(Arrays.asList("sudo", "doas", "env", "nohup", "time",
            "watch", "xargs", "exec", "nice", "ionice", "strace", "command", "builtin", "timeout", "setsid", "then", "do",
            "else", "if", "while", "until", "!"));
    // these options of theirs have a value: sudo -u postgres psql
    private static final Set<String> WITH_VALUE = new HashSet<>(Arrays.asList("-u", "-g", "-n", "-c", "-p", "-U", "-C"));
    // these are about commands
    private static final Set<String> ABOUT = new HashSet<>(Arrays.asList("man", "which", "type", "whereis", "whatis",
            "tldr", "help", "apropos", "killall", "pkill", "pgrep"));
    // rc-service sshd restart: the subcommand comes after the name
    private static final Set<String> NAME_FIRST = new HashSet<>(Arrays.asList("rc-service", "service"));
    // what they ask for next may be a password
    private static final Set<String> ASK = new HashSet<>(Arrays.asList("su", "passwd", "doas", "ssh", "sftp", "scp", "mosh",
            "login", "ssh-copy-id", "ssh-add", "ssh-keygen", "gpg", "cryptsetup", "visudo", "chsh", "rsync", "smbclient", "htpasswd"));

    // commands, but even more often slips for was, am, no, by: only if you use them
    private static final Set<String> SLIPS = new HashSet<>(Arrays.asList("aws", "qm", "nl", "bg"));

    private static final int MIN_FIX = 3;
    // a command people type now and then; what's below is too rare to keep the spelling of ordinary words from being corrected
    private static final int COMMON = 30;
    // another name for something else, or hardly ever needed: uname26
    private static final int RARE = 10;

    private static final class Node {
        final String name;
        final int rank;
        String[] options = {};
        List<Node> children = Collections.emptyList();

        Node(final String name, final int rank) {
            this.name = name;
            this.rank = rank;
        }

        Node child(final String word) {
            for (Node c : children) if (c.name.equalsIgnoreCase(word)) return c;
            return null;
        }
    }

    /** What could stand here instead of the last {@link #typed} characters. */
    public static final class Result {
        public static final Result NOTHING = new Result(0, Collections.<String>emptyList());
        public final int typed;
        public final List<String> words;

        Result(final int typed, final List<String> words) {
            this.typed = typed;
            this.words = words;
        }
    }

    private final Map<String, Node> mCommands = new HashMap<>();
    private final List<Node> mByRank = new ArrayList<>();
    private volatile WordCounts mCounts;

    private Commands() {
    }

    /** @param system one of LINUX, MACOS, WINDOWS, ANDROID */
    public static Commands read(final InputStream in, final String system) throws IOException {
        final Commands all = new Commands();
        final char own = LINUX.equals(system) ? 'l' : MACOS.equals(system) ? 'm' : WINDOWS.equals(system) ? 'w' : 'a';
        final List<Node> path = new ArrayList<>();
        final BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 15);
        String line;
        int skip = Integer.MAX_VALUE; // deeper than this belongs to something another system has
        while ((line = r.readLine()) != null) {
            int depth = 0;
            while (depth < line.length() && line.charAt(depth) == ' ') depth++;
            if (depth > skip) continue;
            skip = Integer.MAX_VALUE;
            final String[] f = line.substring(depth).split("\t");
            if (f.length < 2 || depth > path.size()) continue;
            if (f[1].indexOf(own) < 0) {
                skip = depth;
                continue;
            }
            final int options = depth == 0 ? 3 : 2;
            final Node n = new Node(f[0], depth == 0 && f.length > 2 ? Integer.parseInt(f[2]) : 0);
            if (f.length > options) n.options = f[options].split(" ");
            while (path.size() > depth) path.remove(path.size() - 1);
            if (depth == 0) {
                all.mCommands.put(lower(n.name), n);
                all.mByRank.add(n);
            } else {
                final Node parent = path.get(depth - 1);
                if (parent.children.isEmpty()) parent.children = new ArrayList<>();
                parent.children.add(n);
            }
            path.add(n);
        }
        Collections.sort(all.mByRank, (a, b) -> a.rank != b.rank ? b.rank - a.rank
                : a.name.length() != b.name.length() ? a.name.length() - b.name.length() : a.name.compareTo(b.name));
        return all;
    }

    /** How often you used which of them, or null. */
    void setCounts(final WordCounts counts) {
        mCounts = counts;
    }

    private static String lower(final String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    public int size() {
        return mByRank.size();
    }

    /** One that people really use, or that you use. */
    private boolean isCommon(final String word) {
        final Node n = mCommands.get(lower(word));
        return n != null && (n.rank >= COMMON || used(lower(word)) > 0);
    }

    /** Is this word in an ordinary text meant to be a command, and no slip of another word? */
    public boolean isMeant(final String word) {
        final String w = lower(word);
        return isCommon(w) && (!SLIPS.contains(w) || used(w) > 0);
    }

    private int used(final String command) {
        final WordCounts c = mCounts;
        return c == null ? 0 : c.count(command);
    }

    // ------------------------------------------------------------------ reading the line

    /** The words of the last command on the line, the one being typed last ("" after a space); null inside quotes. */
    private static List<String> lastCommand(final String line) {
        final List<String> words = new ArrayList<>();
        final StringBuilder word = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            final char c = line.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
                word.append(c);
            } else if (c == '"' || c == '\'') {
                quote = c;
                word.append(c);
            } else if (c == '\\' && i + 1 < line.length()) {
                word.append(c).append(line.charAt(++i));
            } else if (c == '|' || c == ';' || c == '&' || c == '(' || c == '`' || c == '\n') {
                words.clear();
                word.setLength(0);
            } else if (Character.isWhitespace(c)) {
                if (word.length() > 0) words.add(word.toString());
                word.setLength(0);
            } else {
                word.append(c);
            }
        }
        if (quote != 0) return null;
        words.add(word.toString());
        return words;
    }

    /** Where the real command begins: LANG=C sudo -u postgres psql. At most the last word. */
    private static int start(final List<String> words) {
        int i = 0;
        final int last = words.size() - 1;
        boolean wrapped = false;
        while (i < last) {
            final String w = words.get(i);
            if (WRAPPERS.contains(w)) {
                wrapped = true;
            } else if (wrapped && w.startsWith("-")) {
                if (WITH_VALUE.contains(w) && i + 1 < last) i++;
            } else if (w.indexOf('=') <= 0 && !(wrapped && Character.isDigit(w.charAt(0)))) { // timeout 5
                break;
            }
            i++;
        }
        return i;
    }

    /**
     * What could come next on a command line in a terminal.
     *
     * @param line what's on the line so far
     */
    public Result suggest(final String line, final int max) {
        final List<String> words = lastCommand(line);
        if (words == null) return Result.NOTHING;
        final int last = words.size() - 1;
        final String word = words.get(last);
        final int start = start(words);
        if (start == last) {
            // sudo -i: still an option of sudo
            if (word.startsWith("-") && last > 0) return options(mCommands.get(lower(words.get(last - 1))), null, word, max);
            return word.isEmpty() ? Result.NOTHING : commands(word, max);
        }
        final String command = lower(words.get(start));
        Node node = mCommands.get(command);
        if (ABOUT.contains(command) && !word.startsWith("-")) return word.isEmpty() ? Result.NOTHING : commands(word, max);
        if (node == null) return Result.NOTHING;
        final Node top = node;
        final StringBuilder path = new StringBuilder(command);
        boolean named = !NAME_FIRST.contains(command);
        boolean other = false; // something that's no subcommand: a file, a name
        for (int i = start + 1; i < last; i++) {
            final String w = words.get(i);
            if (w.startsWith("-") || w.isEmpty()) continue;
            if (!named) {
                named = true;
                continue;
            }
            final Node next = other ? null : node.child(w);
            if (next == null) {
                other = true;
            } else {
                node = next;
                path.append(' ').append(lower(next.name));
            }
        }
        if (word.startsWith("-")) return options(node, top, word, max);
        if (other || !named) return Result.NOTHING;
        return children(node, path.toString(), word, max);
    }

    /**
     * The same in an ordinary text, where a command can stand anywhere: "then run systemctl re".
     */
    public Result suggestInText(final String line, final int max) {
        int from = line.length();
        while (from > 0 && !Character.isWhitespace(line.charAt(from - 1))) from--;
        // (ls, "ls
        while (from < line.length() && "(\"'`„“”«".indexOf(line.charAt(from)) >= 0) from++;
        final String word = line.substring(from);
        final String[] before = line.substring(0, from).trim().split("\\s+");
        for (int i = Math.max(0, before.length - 4); i < before.length; i++) {
            Node node = mCommands.get(lower(before[i]));
            if (node == null || node.rank < COMMON) continue;
            final Node top = node;
            final StringBuilder path = new StringBuilder(lower(node.name));
            boolean all = true;
            for (int k = i + 1; k < before.length && all; k++) {
                if (before[k].startsWith("-")) continue;
                node = node.child(before[k]);
                all = node != null;
                if (all) path.append(' ').append(lower(node.name));
            }
            if (!all) continue;
            final Result r = word.startsWith("-") ? options(node, top, word, max) : children(node, path.toString(), word, max);
            if (!r.words.isEmpty()) return r;
        }
        return word.isEmpty() || !Character.isLetterOrDigit(word.charAt(0)) ? Result.NOTHING : commands(word, max);
    }

    // ------------------------------------------------------------------ finding them

    private static boolean startsWith(final String name, final String word) {
        return name.length() > word.length() && name.regionMatches(true, 0, word, 0, word.length());
    }

    private Result commands(final String word, final int max) {
        final List<Node> found = new ArrayList<>();
        // ls may become lsblk, but cd is finished: no cdecl then
        final boolean finished = isCommon(word);
        for (Node n : mByRank) {
            if (startsWith(n.name, word) && (!finished || n.rank >= COMMON || used(lower(n.name)) > 0)) found.add(n);
        }
        if (found.isEmpty() && !mCommands.containsKey(lower(word))) {
            final List<String> names = new ArrayList<>();
            for (Node n : closest(word, mByRank)) if (names.size() < max) names.add(n.name);
            return new Result(word.length(), names);
        }
        // mByRank: if the first one is common, so is probably what you mean
        if (!found.isEmpty() && found.get(0).rank >= COMMON) {
            for (int i = found.size() - 1; i >= 0; i--) {
                if (found.get(i).rank <= RARE && used(lower(found.get(i).name)) == 0) found.remove(i);
            }
        }
        return new Result(word.length(), best(found, "", max));
    }

    private Result children(final Node node, final String path, final String word, final int max) {
        final List<Node> found = new ArrayList<>();
        for (Node n : node.children) if (word.isEmpty() || startsWith(n.name, word)) found.add(n);
        if (found.isEmpty() && node.child(word) == null) found.addAll(closest(word, node.children));
        return new Result(word.length(), best(found, path + ' ', max));
    }

    /** They come in the order people need them; yours go first. */
    private List<String> best(final List<Node> found, final String path, final int max) {
        final Map<Node, Double> points = new HashMap<>();
        for (int i = 0; i < found.size(); i++) {
            final Node n = found.get(i);
            points.put(n, (path.isEmpty() ? n.rank : -2. * i) + 15 * Math.log(1 + used(path + lower(n.name))));
        }
        Collections.sort(found, (a, b) -> Double.compare(points.get(b), points.get(a)));
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(max, found.size()); i++) names.add(found.get(i).name);
        return names;
    }

    private static Result options(final Node node, final Node top, final String word, final int max) {
        final List<String> names = new ArrayList<>();
        for (Node n : new Node[] {node, top}) {
            if (n == null) continue;
            for (String o : n.options) {
                if (names.size() < max && o.length() > word.length() && o.startsWith(word) && !names.contains(o)) names.add(o);
            }
        }
        return new Result(word.length(), names);
    }

    /** sytemctl: nothing starts like that, so it's probably one of these. */
    private static List<Node> closest(final String typed, final List<Node> all) {
        final List<Node> one = new ArrayList<>(), two = new ArrayList<>();
        final String word = lower(typed);
        if (word.length() < MIN_FIX) return one;
        for (Node n : all) {
            final String name = lower(n.name);
            if (Math.abs(name.length() - word.length()) > 2) continue;
            final int d = distance(word, name);
            // the longer the word, the less it happens by chance
            if (d == 1) one.add(n);
            else if (d == 2 && word.length() >= 6) two.add(n);
        }
        return one.isEmpty() ? two : one;
    }

    /** Wrong, missing, additional and swapped letters. */
    private static int distance(final String a, final String b) {
        int[] before = null, last = new int[b.length() + 1];
        for (int k = 0; k <= b.length(); k++) last[k] = k;
        for (int i = 1; i <= a.length(); i++) {
            final int[] now = new int[b.length() + 1];
            now[0] = i;
            for (int k = 1; k <= b.length(); k++) {
                final int same = a.charAt(i - 1) == b.charAt(k - 1) ? 0 : 1;
                now[k] = Math.min(Math.min(last[k] + 1, now[k - 1] + 1), last[k - 1] + same);
                if (before != null && k > 1 && a.charAt(i - 1) == b.charAt(k - 2) && a.charAt(i - 2) == b.charAt(k - 1)) {
                    now[k] = Math.min(now[k], before[k - 2] + 1);
                }
            }
            before = last;
            last = now;
        }
        return last[b.length()];
    }

    // ------------------------------------------------------------------ after Enter

    /** The commands on a finished line, as far as they are in the list: "git", "git commit". Nothing else of it. */
    List<String> usedIn(final String line) {
        final List<String> used = new ArrayList<>();
        int from = 0;
        for (int i = 0; i <= line.length(); i++) {
            if (i < line.length() && "|;&(`".indexOf(line.charAt(i)) < 0) continue;
            final List<String> words = lastCommand(line.substring(from, i) + ' ');
            from = i + 1;
            if (words == null) continue;
            int start = start(words);
            for (int k = 0; k < start; k++) if (mCommands.containsKey(words.get(k)) && WRAPPERS.contains(words.get(k))) used.add(words.get(k));
            Node node = mCommands.get(lower(words.get(start)));
            if (node == null) continue;
            final StringBuilder path = new StringBuilder(lower(node.name));
            used.add(path.toString());
            while (++start < words.size()) {
                if (words.get(start).startsWith("-")) continue;
                node = node.child(words.get(start));
                if (node == null) break;
                used.add(path.append(' ').append(lower(node.name)).toString());
            }
        }
        return used;
    }

    /** sudo asks for a password once in a while; these ask for one too. */
    static boolean asksForPassword(final String line, final boolean sudoKnowsYou) {
        for (String part : line.split("[|;&(`]")) {
            final String[] words = part.trim().split("\\s+");
            for (String w : words) {
                if (ASK.contains(w) || (w.equals("sudo") && !sudoKnowsYou)) return true;
                if (!WRAPPERS.contains(w) && !w.startsWith("-") && w.indexOf('=') <= 0) break;
            }
        }
        return false;
    }
}
