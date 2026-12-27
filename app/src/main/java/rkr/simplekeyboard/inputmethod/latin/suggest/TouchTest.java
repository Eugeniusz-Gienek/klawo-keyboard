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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import rkr.simplekeyboard.inputmethod.keyboard.internal.SteadyTouch;

/**
 * The touch test: takes what the screen reported while given sentences were typed, and types them again
 * with the rules of the keyboard before 1.4, and with the steadier ones. The same taps, so the
 * difference is only the rules. Mistakes count even if they were corrected right away. Pure Java: the saved file can be looked at off-device, too.
 *
 * A log is lines of
 *   run POWER LANGUAGE DENSITY SPACE_SWIPE_DELAY AIM   a new try; the delay is -1 if swiping is off, and the
 *                                                    aim is five numbers, see Aim, or nothing
 *   say SENTENCE                                     what was to be typed, before its touches
 *   keys CODE,LEFT,TOP,RIGHT,BOTTOM …
 *   d|m|u|c TIME POINTER X Y SIZE                    down, moved, up, cancelled
 */
public final class TouchTest {
    /** Which rules turn touches into letters. */
    enum Rules { BEFORE, NOW, STEADY }

    /** What to type, by language. Only letters with their own keys: no long press, no accents. */
    static final Map<String, String[]> SENTENCES = new HashMap<>();
    static {
        SENTENCES.put("en", new String[] {
            "the weather is nice today", "please send me the file later", "i will be home around seven",
            "what do you think about this", "we can meet near the station", "my phone is charging right now"});
        SENTENCES.put("pl", new String[] {
            "jutro jedziemy do babci na obiad", "dzisiaj jest bardzo zimno", "mama kupuje nowy telefon",
            "co robisz teraz w domu", "czekam na ciebie przy kinie", "pies biega po ogrodzie"});
        SENTENCES.put("uk", new String[] {
            "сьогодні гарна погода", "надішли мені файл пізніше", "я буду вдома трохи пізніше",
            "що ти про це думаєш", "зустрінемось біля вокзалу", "телефон зараз на зарядці"});
        SENTENCES.put("de", new String[] {
            "das wetter ist heute sehr gut", "bitte schick mir die datei morgen", "ich bin gegen sieben zu hause",
            "was denkst du denn davon", "wir treffen uns am bahnhof", "mein handy wird gerade geladen"});
        SENTENCES.put("fr", new String[] {
            "il fait beau et chaud ce matin", "tu peux envoyer le fichier demain", "je serai chez moi vers dix heures",
            "je veux savoir ce que tu en penses", "on peut se voir devant la gare", "mon portable est encore en charge"});
        SENTENCES.put("es", new String[] {
            "hoy hace muy buen tiempo", "puedes mandarme el archivo luego", "llego a casa sobre las siete",
            "dime si te gusta esta idea", "nos vemos cerca de la playa", "el cargador funciona muy bien"});
        // the same in Portugal and in Brazil
        SENTENCES.put("pt", new String[] {
            "hoje faz muito sol na praia", "vou mandar a foto mais tarde", "eu chego perto das sete horas",
            "quero saber se isso funciona", "vamos jantar perto do mercado", "o meu telefone carrega devagar"});
        SENTENCES.put("cs", new String[] {
            "dnes je venku docela teplo", "vlak do prahy jede za hodinu", "pes spal celou noc pod stolem",
            "zavolej mi hned po koncertu", "sejdeme se u kina v centru", "telefon nech doma na stole"});
    }

    private static final int SPACE = ' ';
    private static final int DELETE = -5;
    private static final int SHIFT = -1;
    private static final float AROUND = 1.6f;
    private static final int ECHO_TIME = 40;
    private static final int GHOST_TIME = 10;

    static final class Box {
        final int code;
        final int left;
        final int top;
        final int right;
        final int bottom;
        float middle; // from left to right; the ones at the edges reach further than they look

        Box(final int[] v) {
            code = v[0];
            left = v[1];
            top = v[2];
            right = v[3];
            bottom = v[4];
        }

        boolean has(final int x, final int y) {
            return x >= left && x < right && y >= top && y < bottom;
        }

        int fromEdge(final int x, final int y) {
            final int dx = x < left ? left - x : x >= right ? x - right + 1 : 0;
            final int dy = y < top ? top - y : y >= bottom ? y - bottom + 1 : 0;
            return dx * dx + dy * dy;
        }

        float fromMiddle(final float x, final float y, final Sentence s) {
            final float dx = (x - middle) / s.keyWidth;
            final float dy = (y - (top + bottom) / 2f) / (bottom - top);
            return dx * dx + dy * dy;
        }
    }

    private static final class Sample {
        char action;
        long time;
        int pointer;
        int x;
        int y;
    }

    static final class Sentence {
        final String text;
        final List<Box> keys = new ArrayList<>();
        final List<Sample> samples = new ArrayList<>();
        int width;
        int keyWidth = 1;

        Sentence(final String text) {
            this.text = text;
        }

        void measureKeys() {
            final List<Integer> widths = new ArrayList<>();
            for (Box k : keys) {
                width = Math.max(width, k.right);
                if (Character.isLetter(k.code)) widths.add(k.right - k.left);
            }
            Collections.sort(widths);
            if (!widths.isEmpty()) keyWidth = Math.max(1, widths.get(widths.size() / 2));
            for (Box k : keys) {
                final boolean wide = Character.isLetter(k.code) && k.right - k.left > 1.2f * keyWidth;
                k.middle = wide && k.left == 0 ? k.right - keyWidth / 2f
                        : wide && k.right == width ? k.left + keyWidth / 2f : (k.left + k.right) / 2f;
            }
        }

        Box key(final int code) {
            for (Box k : keys) if (k.code == code) return k;
            return null;
        }

        int taps() {
            int n = 0;
            for (Sample e : samples) if (e.action == 'd') n++;
            return n;
        }

        /** 0 for the same key, 1 for one next to it, 2 for all others. */
        int apart(final int a, final int b) {
            if (a == b) return 0;
            final Box x = key(a), y = key(b);
            if (x == null || y == null) return 2;
            if (a == SPACE || b == SPACE) { // it's next to everything above it
                return Math.abs(x.top - y.top) < 1.5f * (x.bottom - x.top) && x.left < y.right && y.left < x.right ? 1 : 2;
            }
            return x.fromMiddle(y.middle, (y.top + y.bottom) / 2f, this) < AROUND * AROUND ? 1 : 2;
        }
    }

    /** One try, with or without a charger. */
    public static final class Run {
        /** BatteryManager.BATTERY_PLUGGED_…, 0 on battery. */
        public final int power;
        final String lang;
        final float density;
        final int swipeDelay;
        final Aim aim; // what the keyboard had learned by then
        final List<Sentence> sentences = new ArrayList<>();

        Run(final int power, final String lang, final float density, final int swipeDelay, final Aim aim) {
            this.power = power;
            this.lang = lang;
            this.density = density;
            this.swipeDelay = swipeDelay;
            this.aim = aim;
        }

        public String getLanguage() {
            return lang;
        }
    }

    /** What came out. */
    public static final class Result {
        public int letters;
        public int wrong;
        public int missing;
        public int extra;
        public int words;
        public int wrongWords;
        /** After autocorrect. */
        public int wrongWordsInTheEnd;
        /** On battery, but it looked like the stand. */
        public boolean onStand;

        public int mistakes() {
            return wrong + missing + extra;
        }
    }

    /** How nervous the screen was. */
    public static final class Noise {
        public int taps;
        /** How far a finger seemed to be from where it was, in dp: for most taps, and for the worst tenth. */
        public float usually;
        public float atWorst;
        /** Double touches, touches too short to be real, and those the screen took back. */
        public int echoes;
        public int ghosts;
        public int cancelled;
    }

    private TouchTest() {
    }

    // ------------------------------------------------------------------ reading

    public static List<Run> read(final String log) {
        final List<Run> runs = new ArrayList<>();
        Sentence s = null;
        for (String line : log.split("\n")) {
            final String[] f = line.split(" ");
            if (f[0].equals("run") && f.length >= 5) {
                runs.add(new Run(Integer.parseInt(f[1]), f[2], Float.parseFloat(f[3]), Integer.parseInt(f[4]),
                        f.length < 10 ? null : Aim.read(String.join(" ", Arrays.copyOfRange(f, 5, 10)))));
                s = null;
            } else if (f[0].equals("say") && !runs.isEmpty()) {
                s = new Sentence(line.substring(4));
                runs.get(runs.size() - 1).sentences.add(s);
            } else if (f[0].equals("keys") && s != null) {
                s.keys.clear();
                for (int i = 1; i < f.length; i++) {
                    final String[] v = f[i].split(",");
                    final int[] n = new int[5];
                    for (int k = 0; k < 5; k++) n[k] = Integer.parseInt(v[k]);
                    s.keys.add(new Box(n));
                }
                s.measureKeys();
            } else if (f[0].length() == 1 && f.length >= 5 && s != null) {
                final Sample x = new Sample();
                x.action = f[0].charAt(0);
                x.time = Long.parseLong(f[1]);
                x.pointer = Integer.parseInt(f[2]);
                x.x = Integer.parseInt(f[3]);
                x.y = Integer.parseInt(f[4]);
                s.samples.add(x);
            }
        }
        return runs;
    }

    /** What the keyboard made, or would have made, of the first sentence in the log; for tests. */
    public static String typed(final String log, final boolean steady, final Aim aim) {
        final Run run = read(log).get(0);
        return type(run, run.sentences.get(0), steady ? Rules.STEADY : Rules.NOW, aim).text();
    }

    // ------------------------------------------------------------------ typing it again

    /** What PointerTracker does with one finger, as far as it matters for plain letters: no capitals. */
    private static final class Finger {
        final SteadyTouch steady = new SteadyTouch();
        int tap;
        boolean down;
        boolean echo;
        boolean disabled;
        boolean swiping;
        Box key;
        int startX;
        int downX;
        int downY;
        int x;
        int y;
        boolean slid;
        long downTime;
        long upTime = -100000;
        int upX;
        int upY;
    }

    /** What became of each tap. */
    static final class Typed {
        final int[] codes; // 0 if it did nothing
        final Touch[] touches;
        final List<Integer> order = new ArrayList<>();

        Typed(final int taps) {
            codes = new int[taps];
            touches = new Touch[taps];
        }

        String text() {
            final StringBuilder out = new StringBuilder();
            for (int tap : order) {
                if (codes[tap] >= SPACE) {
                    out.append((char) codes[tap]);
                } else if (codes[tap] == DELETE && out.length() > 0) {
                    out.setLength(out.length() - 1);
                }
            }
            return out.toString();
        }
    }

    static Typed type(final Run run, final Sentence s, final Rules rules, final Aim aim) {
        final boolean calm = rules == Rules.STEADY;
        final float dp = run.density;
        final int edge = (int) ((calm ? 8 : 5) * dp);
        final int edgeUp = (int) (3 * dp);
        final int echoTime = rules == Rules.BEFORE ? -1 : ECHO_TIME;
        final int echoDistance = (int) ((calm ? 20 : 12.6f) * dp);
        final Typed out = new Typed(s.taps());
        final Finger[] fingers = new Finger[16];
        for (int i = 0; i < fingers.length; i++) fingers[i] = new Finger();
        final List<Finger> queue = new ArrayList<>();
        int taps = 0;
        for (Sample e : s.samples) {
            final Finger f = fingers[e.pointer % fingers.length];
            int x = calm && aim != null ? aim.correct(e.x, s.width) : e.x, y = e.y;
            switch (e.action) {
                case 'd':
                    f.tap = taps++;
                    f.downTime = e.time;
                    f.steady.start(x, y, e.time);
                    f.echo = false;
                    for (Finger other : fingers) {
                        if (e.time - other.upTime < echoTime
                                && Math.hypot(x - other.upX, y - other.upY) < echoDistance) f.echo = true;
                    }
                    f.down = true;
                    f.disabled = f.echo;
                    f.swiping = false;
                    f.slid = false;
                    f.x = f.startX = f.downX = x;
                    f.y = f.downY = y;
                    f.key = f.echo ? null : hit(s, x, y);
                    if (!f.echo) queue.add(f);
                    break;
                case 'm':
                    f.steady.add(x, y, e.time);
                    if (!f.down || f.disabled) break;
                    move(run, s, f, calm ? f.steady.x() : x, calm ? f.steady.y() : y, e.time, edge, calm);
                    break;
                case 'u':
                    if (!f.down) break;
                    f.down = false;
                    if (f.echo) {
                        lifted(f, x, y, e.time);
                        break;
                    }
                    if (calm) {
                        f.steady.add(x, y, e.time);
                        x = f.steady.x();
                        y = f.steady.y();
                        if (e.time > f.downTime && e.time - f.downTime < GHOST_TIME && f.key != null
                                && f.key.code != SHIFT && !f.swiping) {
                            queue.remove(f);
                            break;
                        }
                        settle(s, f, x, y, edgeUp);
                    }
                    lifted(f, x, y, e.time);
                    for (Finger older : new ArrayList<>(queue)) {
                        if (older == f) break;
                        if (calm) settle(s, older, older.x, older.y, edgeUp);
                        send(s, older, older.x, older.y, calm, out);
                        older.disabled = true;
                        queue.remove(older);
                    }
                    queue.remove(f);
                    send(s, f, x, y, calm, out);
                    break;
                default: // cancelled: everything that's down is lost
                    for (Finger each : fingers) each.disabled = true;
                    queue.clear();
                    break;
            }
        }
        return out;
    }

    private static void lifted(final Finger f, final int x, final int y, final long time) {
        f.upTime = time;
        f.upX = x;
        f.upY = y;
    }

    private static void move(final Run run, final Sentence s, final Finger f, final int x, final int y, final long time,
            final int edge, final boolean calm) {
        if (f.key != null && f.key.code == SPACE && run.swipeDelay >= 0) {
            if (calm && !f.swiping && Math.abs(x - f.startX) < (int) (25 * run.density)) return;
            final int step = (int) (10 * run.density);
            final int steps = (x - f.startX) / step;
            if (steps != 0 && f.downTime + run.swipeDelay < time) {
                f.swiping = true;
                f.startX += steps * step;
            }
            return;
        }
        f.x = x;
        f.y = y;
        final Box now = hit(s, x, y);
        if (now == f.key || (f.key != null && f.key.fromEdge(x, y) < edge * edge)) return;
        if (calm && f.key != null && f.key.code > SPACE && now != null && now.code < SPACE) return;
        f.key = now;
        f.slid = true;
        f.downX = x;
        f.downY = y;
    }

    private static void settle(final Sentence s, final Finger f, final int x, final int y, final int edgeUp) {
        final Box now = hit(s, x, y);
        if (f.disabled || f.key == null || now == null || now == f.key || f.key.code <= SPACE || now.code <= SPACE
                || f.key.fromEdge(x, y) < edgeUp * edgeUp) return;
        f.key = now;
    }

    private static void send(final Sentence s, final Finger f, final int x, final int y, final boolean calm,
            final Typed out) {
        if (f.disabled || f.swiping || f.key == null) return;
        final boolean byUp = calm || f.slid;
        out.codes[f.tap] = f.key.code;
        out.touches[f.tap] = touch(s, f.key, byUp ? x : f.downX, byUp ? y : f.downY);
        out.order.add(f.tap);
    }

    private static Box hit(final Sentence s, final int x, final int y) {
        for (Box k : s.keys) {
            if (k.has(x, y)) return k;
        }
        return null;
    }

    private static Touch touch(final Sentence s, final Box key, final int x, final int y) {
        if (!Character.isLetter(key.code)) return null;
        final StringBuilder near = new StringBuilder();
        final List<Float> distances = new ArrayList<>();
        for (Box k : s.keys) {
            final float d = k.fromMiddle(x, y, s);
            if (k == key || !Character.isLetter(k.code) || d > AROUND * AROUND) continue;
            near.append((char) k.code);
            distances.add(d);
        }
        final float[] d = new float[distances.size()];
        for (int i = 0; i < d.length; i++) d[i] = distances.get(i);
        return new Touch((char) key.code, near.toString().toCharArray(), d, key.fromMiddle(x, y, s));
    }

    // ------------------------------------------------------------------ what was meant

    /** Which letter of the sentence each tap was meant to be, also those that were corrected later. */
    static final class Meant {
        final Typed seen; // what was on the screen
        final int[] at; // -1 if nobody knows

        Meant(final Typed seen) {
            this.seen = seen;
            at = new int[seen.codes.length];
            Arrays.fill(at, -1);
        }
    }

    static Meant meant(final Run run, final Sentence s) {
        // the log doesn't say which rules were on: those that explain best what was typed
        Typed seen = null;
        int least = Integer.MAX_VALUE;
        for (Rules rules : Rules.values()) {
            final Typed typed = type(run, s, rules, run.aim);
            final int cost = align(s, chars(typed.text()), null, s.text, null, 0);
            if (cost > least) continue;
            least = cost;
            seen = typed;
        }
        final Meant out = new Meant(seen);
        final List<Integer> text = new ArrayList<>();
        final List<Integer> deleted = new ArrayList<>();
        for (int tap : seen.order) {
            final int code = seen.codes[tap];
            if (code == DELETE) {
                if (!text.isEmpty()) deleted.add(0, text.remove(text.size() - 1));
            } else if (code >= SPACE) {
                explain(s, out, text, deleted);
                text.add(tap);
            }
        }
        explain(s, out, text, deleted);
        align(s, codes(out, text), text, s.text, out.at, 0);
        return out;
    }

    /** What was deleted came after what stayed, so it's compared to the rest of the sentence. */
    private static void explain(final Sentence s, final Meant out, final List<Integer> text, final List<Integer> deleted) {
        if (deleted.isEmpty()) return;
        final int from = prefix(s, codes(out, text), s.text);
        final String rest = s.text.substring(from);
        final int[] codes = codes(out, deleted);
        align(s, codes, deleted, rest.substring(0, prefix(s, codes, rest)), out.at, from);
        deleted.clear();
    }

    private static int[] codes(final Meant meant, final List<Integer> taps) {
        final int[] out = new int[taps.size()];
        for (int i = 0; i < out.length; i++) out[i] = meant.seen.codes[taps.get(i)];
        return out;
    }

    private static int[] chars(final String text) {
        final int[] out = new int[text.length()];
        for (int i = 0; i < out.length; i++) out[i] = text.charAt(i);
        return out;
    }

    /** How much of the meant text these letters are. */
    private static int prefix(final Sentence s, final int[] codes, final String meant) {
        final int[][] d = distances(s, codes, meant);
        int best = 0;
        for (int j = 1; j <= meant.length(); j++) {
            if (d[codes.length][j] < d[codes.length][best] || (d[codes.length][j] == d[codes.length][best]
                    && j <= codes.length)) best = j;
        }
        return best;
    }

    /** The cheapest way from what was meant to these letters; only a key next to it counts as the same tap. */
    private static int[][] distances(final Sentence s, final int[] codes, final String meant) {
        final int[][] d = new int[codes.length + 1][meant.length() + 1];
        for (int i = 0; i <= codes.length; i++) {
            for (int j = 0; j <= meant.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                d[i][j] = Math.min(d[i - 1][j - 1] + s.apart(codes[i - 1], meant.charAt(j - 1)),
                        Math.min(d[i - 1][j], d[i][j - 1]) + 1);
            }
        }
        return d;
    }

    /** @param at gets the letter's place in the sentence for each tap; @return the number of mistakes */
    private static int align(final Sentence s, final int[] codes, final List<Integer> taps, final String meant,
            final int[] at, final int from) {
        final int[][] d = distances(s, codes, meant);
        int i = codes.length, j = meant.length();
        while (at != null && i > 0 && j > 0) {
            final int apart = s.apart(codes[i - 1], meant.charAt(j - 1));
            if (apart < 2 && d[i][j] == d[i - 1][j - 1] + apart) {
                at[taps.get(--i)] = from + --j;
            } else if (d[i][j] == d[i - 1][j] + 1) {
                i--;
            } else {
                j--;
            }
        }
        return d[codes.length][meant.length()];
    }

    static void teach(final Aim aim, final Run run) {
        for (Sentence s : run.sentences) teach(aim, run, s);
    }

    /** What an {@link Aim} can learn from: where these letters were meant to be, and where the finger was. */
    static void teach(final Aim aim, final Run run, final Sentence s) {
        for (double[] word : taps(run, s)) {
            for (int i = 0; i < word.length; i += 2) aim.learn(word[i], word[i + 1]);
        }
    }

    /** For every word, which keys were meant and where the finger was; corrected ones, too. */
    static List<double[]> taps(final Run run, final Sentence s) {
        final List<double[]> out = new ArrayList<>();
        final Meant meant = meant(run, s);
        int tap = -1;
        int last = -1;
        for (Sample e : s.samples) {
            if (e.action != 'd' || meant.at[++tap] < 0) continue;
            final int at = meant.at[tap];
            final Box key = s.key(s.text.charAt(at));
            if (key == null || !Character.isLetter(key.code)) continue;
            final int word = s.text.lastIndexOf(' ', at);
            final double[] before = out.isEmpty() || word != last ? new double[0] : out.remove(out.size() - 1);
            final double[] now = Arrays.copyOf(before, before.length + 2);
            now[before.length] = key.middle / (s.width / 2.) - 1;
            now[before.length + 1] = e.x / (s.width / 2.) - 1;
            out.add(now);
            last = word;
        }
        return out;
    }

    // ------------------------------------------------------------------ counting

    /** @param suggester null if there's no dictionary; @param context null if there's no context model */
    static Result result(final Run run, final Rules rules, final Suggester suggester, final ContextChecker context) {
        return result(run, rules, suggester, context, null);
    }

    /** @param stand how taps land on the stand; null if nobody knows, or if it doesn't matter */
    static Result result(final Run run, final Rules rules, final Suggester suggester, final ContextChecker context,
            final Aim stand) {
        final Result r = new Result();
        final Stance stance = new Stance();
        for (Sentence s : run.sentences) {
            Aim aim = null;
            if (rules == Rules.STEADY) { // learned from the other sentences only, everything else would be cheating
                aim = new Aim();
                for (Sentence other : run.sentences) {
                    if (other != s) teach(aim, run, other);
                }
            }
            // the keyboard finds out after a few words, here it's after the sentence
            final boolean there = stand != null && stance.isThere();
            final Rules now = there ? Rules.STEADY : rules;
            count(s, meant(run, s), type(run, s, now, there ? stand : aim), rules != Rules.BEFORE, r, suggester, context);
            for (double[] word : stand == null ? Collections.<double[]>emptyList() : taps(run, s)) stance.typed(stand, word);
        }
        r.onStand = stand != null && stance.isThere();
        return r;
    }

    /** Between two keys the dictionary decides, looking at the letters before; what was corrected is right by then. */
    private static void choose(final Sentence s, final Meant meant, final Typed typed, final Suggester suggester) {
        final char[] before = s.text.toCharArray(); // as it was typed the last time
        for (int tap : typed.order) {
            final int at = meant.at[tap];
            if (at < 0 || typed.codes[tap] < SPACE) continue;
            final Touch touch = typed.touches[tap];
            if (touch != null) {
                final int start = s.text.lastIndexOf(' ', at - 1) + 1;
                final char best = suggester.meant(new String(before, start, at - start), touch,
                        Collections.<Suggester>emptyList());
                if (best != touch.typed) {
                    typed.codes[tap] = best;
                    typed.touches[tap] = touch.as(best);
                }
            }
            before[at] = (char) typed.codes[tap];
        }
    }

    private static void count(final Sentence s, final Meant meant, final Typed typed, final boolean touches,
            final Result r, final Suggester suggester, final ContextChecker context) {
        final int n = s.text.length();
        if (touches && suggester != null) choose(s, meant, typed, suggester);
        final int[] first = new int[n]; // the first tap for each letter
        Arrays.fill(first, -1);
        // every word as it came out at the first attempt, before anything was corrected
        final int[] wordOf = new int[n];
        for (int i = 0, w = 0; i < n; i++) wordOf[i] = s.text.charAt(i) == ' ' ? w++ : w;
        final String[] words = s.text.split(" ");
        final StringBuilder[] tried = new StringBuilder[words.length];
        final List<List<Touch>> where = new ArrayList<>();
        for (int w = 0; w < words.length; w++) {
            tried[w] = new StringBuilder();
            where.add(new ArrayList<>());
        }
        int last = -1;
        int place = 0;
        for (int tap = 0; tap < typed.codes.length; tap++) {
            final int code = typed.codes[tap], at = meant.at[tap];
            final boolean letter = code >= SPACE;
            // delete was meant, but what was seen was a letter next to it
            if (at >= 0 && code == DELETE && meant.seen.codes[tap] != s.text.charAt(at)) continue;
            if (at >= 0) {
                r.letters++;
                if (!letter) {
                    r.missing++;
                } else if (code != s.text.charAt(at)) {
                    r.wrong++;
                }
                if (first[at] >= 0) continue;
                first[at] = last = tap;
                place = at;
            } else if (letter) {
                r.extra++; // also a letter instead of delete
                // part of the word, if it isn't one of several tries to hit delete
                if (last != tap - 1 || meant.seen.codes[tap] == DELETE) continue;
                last = tap;
            }
            if (!letter || (at >= 0 && s.text.charAt(at) == ' ' && code == ' ')) continue;
            final int w = wordOf[at >= 0 ? at : place];
            tried[w].append((char) code);
            where.get(w).add(typed.touches[tap]);
        }
        for (int i = 0; i < n; i++) {
            if (first[i] >= 0) continue;
            r.letters++;
            r.missing++;
        }
        final StringBuilder before = new StringBuilder();
        for (int w = 0; w < words.length; w++) {
            r.words++;
            final String word = tried[w].toString();
            if (!word.equals(words[w])) r.wrongWords++;
            String fix = null;
            if (suggester != null && !word.isEmpty() && word.indexOf(' ') < 0) {
                fix = suggester.suggest(word, 3, context == null ? null : context.contextAfter(before.toString()),
                        touches ? where.get(w).toArray(new Touch[0]) : null).autoCorrection;
            }
            if (!words[w].equalsIgnoreCase(fix == null ? word : fix)) r.wrongWordsInTheEnd++;
            before.append(words[w]).append(' ');
        }
    }

    /** How far off the taps are, in dp: on the left, and on the right side of the keyboard. */
    static float[] shift(final Run run) {
        final double[] sum = new double[2];
        final int[] n = new int[2];
        for (Sentence s : run.sentences) {
            final Meant meant = meant(run, s);
            int tap = -1;
            for (Sample e : s.samples) {
                if (e.action != 'd' || meant.at[++tap] < 0) continue;
                final Box key = s.key(s.text.charAt(meant.at[tap]));
                if (key == null || !Character.isLetter(key.code)) continue;
                final int third = (int) (key.middle * 3 / s.width);
                if (third == 1) continue;
                sum[third / 2] += e.x - key.middle;
                n[third / 2]++;
            }
        }
        return new float[] {n[0] == 0 ? 0f : (float) (sum[0] / n[0] / run.density),
                n[1] == 0 ? 0f : (float) (sum[1] / n[1] / run.density)};
    }

    static Noise noise(final Run run) {
        final Noise out = new Noise();
        final List<Float> wobbles = new ArrayList<>();
        for (Sentence s : run.sentences) {
            for (int p = 0; p < 16; p++) {
                final List<Sample> tap = new ArrayList<>();
                for (Sample e : s.samples) {
                    if (e.pointer != p) continue;
                    if (e.action == 'd') tap.clear();
                    tap.add(e);
                    if (e.action != 'u') continue;
                    out.taps++;
                    if (e.time - tap.get(0).time < GHOST_TIME) {
                        out.ghosts++;
                    } else {
                        wobbles.add(wobble(tap) / run.density);
                    }
                }
            }
            for (Sample e : s.samples) {
                if (e.action == 'c') out.cancelled++;
                if (e.action != 'd') continue;
                for (Sample before : s.samples) {
                    if (before.action == 'u' && e.time >= before.time && e.time - before.time < ECHO_TIME
                            && Math.hypot(e.x - before.x, e.y - before.y) < 20 * run.density) {
                        out.echoes++;
                        break;
                    }
                }
            }
        }
        if (wobbles.isEmpty()) return out;
        Collections.sort(wobbles);
        out.usually = wobbles.get(wobbles.size() / 2);
        out.atWorst = wobbles.get(wobbles.size() * 9 / 10);
        return out;
    }

    /** The furthest this finger seemed to get from the middle of its positions. */
    private static float wobble(final List<Sample> tap) {
        final int[] x = new int[tap.size()], y = new int[tap.size()];
        for (int i = 0; i < x.length; i++) {
            x[i] = tap.get(i).x;
            y[i] = tap.get(i).y;
        }
        Arrays.sort(x);
        Arrays.sort(y);
        float most = 0f;
        for (Sample e : tap) most = Math.max(most, (float) Math.hypot(e.x - x[x.length / 2], e.y - y[y.length / 2]));
        return most;
    }
}
