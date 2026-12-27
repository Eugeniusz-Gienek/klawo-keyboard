package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import rkr.simplekeyboard.inputmethod.keyboard.internal.SteadyTouch;

/** Touches on nervous screens, and what autocorrect makes of where they were. */
public class TouchTestTest {
    private static final String[] ROWS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] SENTENCES = {"the weather is nice today", "please send me the file later",
        "i will be home around seven", "what do you think about this", "we can meet near the station",
        "my phone is charging right now"};
    private static final int W = 100, H = 135; // a key at 2.5 pixels per dp

    private static int middleX(final char c) {
        for (int r = 0; r < 3; r++) {
            if (ROWS[r].indexOf(c) >= 0) return W * (2 * ROWS[r].indexOf(c) + 1) / 2 + W * (10 - ROWS[r].length()) / 2;
        }
        return 5 * W;
    }

    private static int row(final char c) {
        for (int r = 0; r < 3; r++) if (ROWS[r].indexOf(c) >= 0) return r;
        return 3;
    }

    private static String log(final int power, final long seed, final double aim, final double jitter, final double spikes,
            final double breaks, final double ghosts) {
        final StringBuilder out = new StringBuilder("run " + power + " en 2.5 100\n");
        final StringBuilder keys = new StringBuilder("keys 32,250,405,750,540");
        for (String row : ROWS) {
            for (char c : row.toCharArray()) {
                final int x = middleX(c) - W / 2, y = row(c) * H;
                keys.append(' ').append((int) c).append(',').append(x).append(',').append(y).append(',').append(x + W)
                        .append(',').append(y + H);
            }
        }
        for (int i = 0; i < SENTENCES.length; i++) {
            final NoisyScreen screen = new NoisyScreen(seed + i, 2.5, aim, jitter, spikes, breaks, ghosts);
            for (char c : SENTENCES[i].toCharArray()) {
                screen.tap(middleX(c), row(c) * H + H / 2., 10 * W, 4 * H, 3 * H);
            }
            out.append("say ").append(SENTENCES[i]).append('\n').append(keys).append('\n').append(screen);
        }
        return out.toString();
    }

    private static TouchTest.Result result(final String log, final TouchTest.Rules rules) {
        return TouchTest.result(TouchTest.read(log).get(0), rules, null, null);
    }

    /** On a good screen all rules do the same, and nothing gets lost. */
    @Test
    public void goodScreen() {
        final String log = log(0, 1, 4, 0.3, 0, 0, 0);
        for (TouchTest.Rules rules : TouchTest.Rules.values()) {
            final TouchTest.Result r = result(log, rules);
            assertEquals(rules.toString(), 0, r.mistakes());
            assertEquals(rules.toString(), 0, r.wrongWords);
            assertTrue(r.letters > 150);
        }
        final TouchTest.Noise noise = TouchTest.noise(TouchTest.read(log).get(0));
        assertTrue(noise.atWorst < 2f);
        assertEquals(0, noise.echoes + noise.ghosts + noise.cancelled);
    }

    /** On a nervous one the steadier rules save nearly everything. */
    @Test
    public void nervousScreen() {
        int before = 0, steady = 0;
        for (int seed = 0; seed < 10; seed++) {
            final String log = log(4, seed * 100, 4, 4, 0.05, 0.05, 0.05);
            before += result(log, TouchTest.Rules.BEFORE).mistakes();
            steady += result(log, TouchTest.Rules.STEADY).mistakes();
        }
        assertTrue(before + " → " + steady, before > 200);
        assertTrue(before + " → " + steady, steady < before / 8);
    }

    /** Types this with every tap right in the middle; < is delete. */
    private static String log(final String say, final String typed) {
        final StringBuilder out = new StringBuilder(log(4, 1, 0, 0, 0, 0, 0));
        final String keys = out.substring(out.indexOf("keys "), out.indexOf("\n", out.indexOf("keys "))) + " -5,900,270,1000,405\n";
        out.setLength(0);
        out.append("run 4 en 2.5 -1\nsay ").append(say).append('\n').append(keys);
        int t = 0;
        for (char c : typed.toCharArray()) {
            final int x = c == '<' ? 950 : middleX(c), y = (c == '<' ? 2 : row(c)) * H + H / 2;
            out.append("d ").append(t).append(" 0 ").append(x).append(' ').append(y).append(" 0\nu ").append(t + 60)
                    .append(" 0 ").append(x).append(' ').append(y).append(" 0\n");
            t += 200;
        }
        return out.toString();
    }

    /** People correct their mistakes, whatever you tell them. They count all the same, once each. */
    @Test
    public void correctedMistakesCount() {
        final String[][] tries = {{"the weather is nice", "the weather is nice", "0 0 0"},
            {"the weather is nice", "the weatger<<<her is nuce", "2 0 0"},
            {"we can meet", "we csn <<<sb<<an meet", "3 0 0"},
            {"we can meet", "we caan<<n meeet", "0 0 2"},
            {"we can meet", "we cn meet", "0 1 0"},
            // two tries to hit delete, but one of them could have been the n
            {"my home around seven", "my hone <<<me aroubd <<<mm<<<<nd seven", "3 0 1"}};
        for (String[] t : tries) {
            final TouchTest.Result r = result(log(t[0], t[1]), TouchTest.Rules.NOW);
            assertEquals(t[1], t[2], r.wrong + " " + r.missing + " " + r.extra);
        }
        assertEquals(2, result(log("we can meet", "we csn<<an mert"), TouchTest.Rules.NOW).wrongWords);
    }

    /** Taps that are pulled to the middle get back to their keys, learned from the other sentences. */
    @Test
    public void tapsBesideTheKeys() {
        int before = 0, now = 0, alone = 0;
        for (int seed = 0; seed < 10; seed++) {
            final StringBuilder pulled = new StringBuilder();
            final String straight = log(4, 50 + seed * 10, 7, 0.2, 0, 0, 0);
            for (String line : straight.split("\n")) {
                final String[] f = line.split(" ");
                if (f[0].length() == 1) {
                    f[3] = String.valueOf(500 + Math.round((Integer.parseInt(f[3]) - 500) * 0.92f));
                    line = String.join(" ", f);
                }
                pulled.append(line).append('\n');
            }
            before += result(pulled.toString(), TouchTest.Rules.NOW).mistakes();
            now += result(pulled.toString(), TouchTest.Rules.STEADY).mistakes();
            alone += result(straight, TouchTest.Rules.NOW).mistakes();
            final float[] shift = TouchTest.shift(TouchTest.read(pulled.toString()).get(0));
            assertTrue(shift[0] + " " + shift[1], shift[0] > 5 && shift[1] < -5);
        }
        assertTrue(before + " → " + now + ", " + alone, before > 40 && now < before / 2 && now < alone * 2);
    }

    private static String pulled(final String log) {
        final StringBuilder out = new StringBuilder();
        for (String line : log.split("\n")) {
            final String[] f = line.split(" ");
            if (f[0].length() == 1) f[3] = String.valueOf(500 + Math.round((Integer.parseInt(f[3]) - 500) * 0.93f));
            out.append(String.join(" ", f)).append('\n');
        }
        return out.toString();
    }

    /** The charger stopped, but the phone is still on it: the taps give that away. */
    @Test
    public void onTheStandWithoutCharging() {
        final Aim stand = new Aim();
        TouchTest.teach(stand, TouchTest.read(pulled(log(4, 500, 6, 0.2, 0, 0, 0))).get(0));
        assertTrue(stand.isSettled());
        int alone = 0, found = 0;
        for (int seed = 0; seed < 10; seed++) {
            final TouchTest.Run run = TouchTest.read(pulled(log(0, 600 + seed * 10, 6, 0.2, 0, 0, 0))).get(0);
            alone += TouchTest.result(run, TouchTest.Rules.NOW, null, null).mistakes();
            final TouchTest.Result r = TouchTest.result(run, TouchTest.Rules.NOW, null, null, stand);
            found += r.mistakes();
            assertTrue("run " + seed, r.onStand);
            // and in the hands nothing changes
            final TouchTest.Run hands = TouchTest.read(log(0, 700 + seed * 10, 6, 0.2, 0, 0, 0)).get(0);
            final TouchTest.Result h = TouchTest.result(hands, TouchTest.Rules.NOW, null, null, stand);
            assertFalse("hands " + seed, h.onStand);
            assertEquals(TouchTest.result(hands, TouchTest.Rules.NOW, null, null).mistakes(), h.mistakes());
        }
        assertTrue(alone + " → " + found, alone > 30 && found < alone * 0.6);
    }

    @Test
    public void nothingDoubled() {
        final String log = log(0, 7, 3, 0.3, 0, 0.3, 0);
        assertTrue(result(log, TouchTest.Rules.BEFORE).extra > 20);
        assertEquals(0, result(log, TouchTest.Rules.NOW).mistakes());
        assertEquals(0, result(log, TouchTest.Rules.STEADY).mistakes());
    }

    /** Sliding to another key on purpose still works. */
    @Test
    public void slidingStillWorks() {
        final StringBuilder log = new StringBuilder("run 4 en 2.5 100\nsay s\nkeys 97,0,0,100,135 115,100,0,200,135\nd 0 0 50 60 0\n");
        for (int t = 8; t < 160; t += 8) log.append("m ").append(t).append(" 0 ").append(Math.min(160, 50 + t)).append(" 60 0\n");
        for (int t = 160; t < 260; t += 8) log.append("m ").append(t).append(" 0 160 60 0\n");
        log.append("u 260 0 160 60 0\n");
        assertEquals("s", TouchTest.typed(log.toString(), true, null));
        assertEquals("s", TouchTest.typed(log.toString(), false, null));
    }

    @Test
    public void theMiddleOfWhatTheScreenSays() {
        final SteadyTouch t = new SteadyTouch();
        t.start(100, 50, 0);
        assertEquals(100, t.x());
        t.add(900, 400, 8); // a spike
        assertEquals(100, t.x());
        t.add(102, 51, 16);
        t.add(101, 49, 24);
        t.add(99, 50, 32);
        assertEquals(101, t.x());
        assertEquals(50, t.y());
        for (int i = 0; i < 200; i++) t.add(300, 80, 40 + i * 8); // then it moved
        assertEquals(300, t.x());
        assertEquals(80, t.y());
    }

    // ------------------------------------------------------------------ autocorrect

    private static Suggester load(final String lang) throws IOException {
        try (InputStream in = new GZIPInputStream(new FileInputStream("src/main/assets/dicts/" + lang + ".dict.gz"))) {
            return new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
        }
    }

    /** @param toLeft how far each touch was from the middle of its key, in key widths */
    private static Touch[] touches(final String typed, final float[] toRight) {
        final Touch[] out = new Touch[typed.length()];
        for (int i = 0; i < out.length; i++) {
            final char c = typed.charAt(i);
            final String row = ROWS[row(c)];
            final int at = row.indexOf(c);
            final float d = toRight[i];
            final char left = at > 0 ? row.charAt(at - 1) : '-', right = at + 1 < row.length() ? row.charAt(at + 1) : '-';
            out[i] = new Touch(c, new char[] {left, right}, new float[] {(1 + d) * (1 + d), (1 - d) * (1 - d)}, d * d);
        }
        return out;
    }

    /** What people have to type is spelled right, and every letter has its own key. */
    @Test
    public void sentences() throws IOException {
        for (String lang : TouchTest.SENTENCES.keySet()) {
            final Suggester s = load(lang);
            final String keys = String.join("", Languages.rowsOf(lang)) + " ";
            assertEquals(lang, 6, TouchTest.SENTENCES.get(lang).length);
            int letters = 0;
            for (String sentence : TouchTest.SENTENCES.get(lang)) {
                for (String word : sentence.split(" ")) {
                    assertTrue(lang + ": " + word, s.isKnown(word) || s.isKnown(word.substring(0, 1).toUpperCase(Locale.ROOT)
                            + word.substring(1)));
                }
                for (char c : sentence.toCharArray()) assertTrue(lang + ": " + c, keys.indexOf(c) >= 0);
                letters += sentence.length();
            }
            assertTrue(lang + " " + letters, letters > 110 && letters < 200);
        }
    }

    @Test
    public void autocorrectKnowsWhereYouTouched() throws IOException {
        final Suggester en = load("en");
        // "cst", with the s touched at the edge of the a
        assertEquals("cat", en.suggest("cst", 3, null, touches("cst", new float[] {0f, -0.49f, 0f})).suggestions.get(0));
        assertEquals("have", en.suggest("hsve", 3, null, touches("hsve", new float[] {0f, -0.4f, 0f, 0f})).autoCorrection);
        // right words stay, wherever you touched them
        for (String w : new String[] {"form", "of", "if", "than", "their", "quiet"}) {
            final float[] edge = new float[w.length()];
            Arrays.fill(edge, 0.49f);
            assertNull(w, en.suggest(w, 3, null, touches(w, edge)).autoCorrection);
        }
    }

    /** How far a touch near this key was to its right, in key widths. The key it hit and the ones beside it. */
    private static Touch near(final char c, final float toRight) {
        return touches(String.valueOf(c), new float[] {toRight})[0];
    }

    @Test
    public void theDictionaryDecidesBetweenTwoKeys() throws IOException {
        final Suggester en = load("en");
        final List<Suggester> none = Collections.emptyList();
        // far more words go on with "the" than with "thr"
        assertEquals('e', en.meant("th", near('r', -0.45f), none));
        assertEquals('r', en.meant("th", near('r', -0.1f), none)); // but that was hit properly
        assertEquals('r', en.meant("th", near('r', 0.45f), none)); // and that's the other side
        assertEquals('h', en.meant("weat", near('g', 0.45f), none));
        assertEquals('o', en.meant("als", near('i', 0.45f), none));
        // both make sense: what was hit counts
        assertEquals('t', en.meant("ca", near('t', -0.45f), none));
        assertEquals('r', en.meant("ca", near('r', 0.45f), none));
        // nothing starts like that: a name, a password, whatever it is
        assertEquals('r', en.meant("xqz", near('r', -0.49f), none));
        // your own words count as well, and what's normal in your other language stays
        final Suggester pl = load("pl");
        assertEquals('e', en.meant("prz", near('w', 0.45f), Collections.singletonList(pl)));
        assertEquals('s', en.meant("klaw", near('s', -0.3f), none));
        en.getUserDictionary().add("Klawo");
        assertEquals('o', en.meant("klaw", near('i', 0.45f), none));
    }

    /** The same with whole sentences: fewer wrong letters, and nothing gets worse on a good screen. */
    @Test
    public void fewerSlipsWithTheDictionary() throws IOException {
        final Suggester en = load("en");
        int alone = 0, helped = 0;
        for (int seed = 0; seed < 10; seed++) {
            final TouchTest.Run run = TouchTest.read(log(0, 900 + seed * 10, 9, 0.3, 0, 0, 0)).get(0);
            alone += TouchTest.result(run, TouchTest.Rules.NOW, null, null).wrong;
            helped += TouchTest.result(run, TouchTest.Rules.NOW, en, null).wrong;
        }
        assertTrue(alone + " → " + helped, alone > 30 && helped < alone * 0.6);
        final TouchTest.Run good = TouchTest.read(log(0, 1, 3, 0.3, 0, 0, 0)).get(0);
        assertEquals(0, TouchTest.result(good, TouchTest.Rules.NOW, en, null).mistakes());
    }

    /** The trace has to fit the word, whatever happened to the text in between. */
    @Test
    public void touchesFitTheWord() {
        final TouchTrace trace = new TouchTrace();
        final Touch h = new Touch('h', new char[0], new float[0], 0f), i = new Touch('i', new char[0], new float[0], 0f);
        assertNull(trace.of("hi"));
        trace.add('h', h);
        trace.add('i', i);
        assertArrayEquals(new Touch[] {h, i}, trace.of("hi"));
        assertArrayEquals(new Touch[] {null, null, h, i}, trace.of("xyhi")); // xy was there before
        assertNull(trace.of("ho"));
        trace.removeLast();
        assertArrayEquals(new Touch[] {h}, trace.of("h"));
        trace.add('ą', null); // from a long press
        assertArrayEquals(new Touch[] {h, null}, trace.of("hą"));
        trace.clear();
        assertNull(trace.of("h"));
        for (int k = 0; k < 200; k++) trace.add('h', h);
        assertNotNull(trace.of("h"));
    }
}
